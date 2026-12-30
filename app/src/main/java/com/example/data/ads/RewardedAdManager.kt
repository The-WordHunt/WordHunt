package com.example.data.ads

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AdUnavailableReason {
    PRIVATE_DNS_OR_BLOCKER,
    OFFLINE,
    NO_FILL,
    LOADING,
    COOLDOWN,
    OTHER
}

data class AdIssueInfo(
    val reason: AdUnavailableReason,
    val title: String,
    val message: String,
    val privateDnsHost: String? = null,
    val errorCode: Int? = null
)

sealed interface RewardedAdState {
    data object Idle : RewardedAdState
    data object Loading : RewardedAdState
    data object Ready : RewardedAdState
    data object Showing : RewardedAdState
    data class Unavailable(val issue: AdIssueInfo) : RewardedAdState {
        val reason: String get() = issue.message
    }
}

data class PrivateDnsSnapshot(
    val isActive: Boolean = false,
    val serverName: String? = null
)

object AdBlockDiagnostics {
    private val KNOWN_ADBLOCK_DNS_KEYWORDS = listOf(
        "adguard",
        "nextdns",
        "controld",
        "rethinkdns",
        "blokada",
        "dnsforge",
        "adblock",
        "pihole",
        "ahadns",
        "libredns",
        "oisd",
        "hagezi",
        "mullvad"
    )

    fun isLikelyAdBlockingDns(serverName: String?): Boolean {
        val clean = serverName?.trim()?.lowercase().orEmpty()
        if (clean.isEmpty()) return false
        return KNOWN_ADBLOCK_DNS_KEYWORDS.any { clean.contains(it) }
    }

    fun inspectPrivateDns(context: Context): PrivateDnsSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return PrivateDnsSnapshot()
        return runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java)
                ?: return@runCatching PrivateDnsSnapshot()
            val network = cm.activeNetwork ?: return@runCatching PrivateDnsSnapshot()
            val linkProps = cm.getLinkProperties(network) ?: return@runCatching PrivateDnsSnapshot()
            PrivateDnsSnapshot(
                isActive = linkProps.isPrivateDnsActive,
                serverName = linkProps.privateDnsServerName?.takeIf { it.isNotBlank() }
            )
        }.getOrDefault(PrivateDnsSnapshot())
    }

    fun classifyLoadFailure(
        isOnline: Boolean,
        privateDns: PrivateDnsSnapshot,
        errorCode: Int?,
        errorMessage: String? = null
    ): AdIssueInfo {
        if (!isOnline) {
            return AdIssueInfo(
                reason = AdUnavailableReason.OFFLINE,
                title = "No Internet Connection",
                message = "Please connect to the internet to load a rewarded test ad and try again.",
                errorCode = errorCode
            )
        }

        val normalizedMessage = errorMessage?.lowercase().orEmpty()
        val hasKnownBlockerDns = isLikelyAdBlockingDns(privateDns.serverName)
        val hasNetworkStyleMessage = normalizedMessage.contains("network") ||
            normalizedMessage.contains("resolve") ||
            normalizedMessage.contains("unknown host") ||
            normalizedMessage.contains("connection") ||
            normalizedMessage.contains("javascript engine") ||
            normalizedMessage.contains("blocked")

        if (hasKnownBlockerDns && errorCode != AdRequest.ERROR_CODE_NO_FILL) {
            val hostLabel = privateDns.serverName?.let { " ($it)" }.orEmpty()
            return AdIssueInfo(
                reason = AdUnavailableReason.PRIVATE_DNS_OR_BLOCKER,
                title = "Ad Blocker Detected",
                message = "Your Private DNS$hostLabel appears to be blocking rewarded ads. Please turn it off temporarily in Settings → Network → Private DNS, then tap Retry.",
                privateDnsHost = privateDns.serverName,
                errorCode = errorCode
            )
        }

        if (errorCode == AdRequest.ERROR_CODE_NETWORK_ERROR ||
            (privateDns.isActive && (errorCode == AdRequest.ERROR_CODE_INTERNAL_ERROR || hasNetworkStyleMessage)) ||
            hasNetworkStyleMessage
        ) {
            return AdIssueInfo(
                reason = AdUnavailableReason.PRIVATE_DNS_OR_BLOCKER,
                title = "Ad Couldn't Load",
                message = "A Private DNS, VPN, or Ad Blocker (like AdGuard) may be blocking rewarded ads. Please turn it off temporarily and tap Retry.",
                privateDnsHost = privateDns.serverName,
                errorCode = errorCode
            )
        }

        if (errorCode == AdRequest.ERROR_CODE_NO_FILL) {
            return AdIssueInfo(
                reason = AdUnavailableReason.NO_FILL,
                title = "Ad Not Available",
                message = "No rewarded ad is available right now. Please wait a moment and tap Retry.",
                errorCode = errorCode
            )
        }

        return AdIssueInfo(
            reason = AdUnavailableReason.OTHER,
            title = "Ad Couldn't Open",
            message = if (errorCode != null) {
                "Rewarded ad couldn't load (code $errorCode). Please try again."
            } else {
                "Rewarded ad couldn't load right now. Please try again."
            },
            errorCode = errorCode
        )
    }

    fun loadingIssue(): AdIssueInfo = AdIssueInfo(
        reason = AdUnavailableReason.LOADING,
        title = "Loading Test Ad",
        message = "The rewarded test ad is still loading. Please tap Retry in a moment."
    )

    fun offlineIssue(): AdIssueInfo = AdIssueInfo(
        reason = AdUnavailableReason.OFFLINE,
        title = "No Internet Connection",
        message = "Please connect to the internet to watch a rewarded test ad."
    )

    fun cooldownIssue(remainingSeconds: Int): AdIssueInfo = AdIssueInfo(
        reason = AdUnavailableReason.COOLDOWN,
        title = "Please Wait a Moment",
        message = "You just claimed a reward. Please wait ${remainingSeconds.coerceAtLeast(1)}s before opening another ad."
    )
}

internal enum class RewardCycleOutcome {
    EARNED,
    CLOSED_WITHOUT_REWARD,
    ALREADY_HANDLED
}

/**
 * Guarantees each ad-show cycle delivers at most one terminal outcome (reward, close, or failure),
 * protecting against duplicate SDK callbacks or lifecycle replay races.
 */
internal class RewardShowCycleGuard {
    private val rewardEarned = AtomicBoolean(false)
    private val terminalConsumed = AtomicBoolean(false)

    fun markRewardEarned() {
        rewardEarned.set(true)
    }

    fun markFailedAndConsumeTerminal(): Boolean = terminalConsumed.compareAndSet(false, true)

    fun consumeDismissOutcome(): RewardCycleOutcome {
        if (!terminalConsumed.compareAndSet(false, true)) {
            return RewardCycleOutcome.ALREADY_HANDLED
        }
        return if (rewardEarned.get()) {
            RewardCycleOutcome.EARNED
        } else {
            RewardCycleOutcome.CLOSED_WITHOUT_REWARD
        }
    }
}

/**
 * Enforces a short client-side cooldown between consecutive rewarded claims to curb rapid-tap spam.
 */
internal class RewardCooldownTracker(
    private val cooldownMs: Long = RewardedAdManager.CLAIM_COOLDOWN_MS
) {
    @Volatile
    private var lastClaimedAtMs: Long = 0L

    fun recordClaim(nowMs: Long) {
        lastClaimedAtMs = nowMs
    }

    fun remainingMs(nowMs: Long): Long {
        val last = lastClaimedAtMs
        if (last <= 0L) return 0L
        val elapsed = nowMs - last
        return if (elapsed < 0L || elapsed >= cooldownMs) 0L else cooldownMs - elapsed
    }

    fun remainingSecondsCeil(nowMs: Long): Int {
        val rem = remainingMs(nowMs)
        if (rem <= 0L) return 0
        return ((rem + 999L) / 1000L).toInt()
    }
}

/**
 * Manages preloading and showing Google AdMob Rewarded Ads using the configured ad unit ID.
 * During development/testing, BuildConfig.ADMOB_REWARDED_AD_UNIT_ID strictly points to
 * Google's official Rewarded test unit (`ca-app-pub-3940256099942544/5224354917`).
 */
class RewardedAdManager(
    context: Context,
    private val isOnline: () -> Boolean,
    private val adUnitId: String = BuildConfig.ADMOB_REWARDED_AD_UNIT_ID,
    private val nowMs: () -> Long = System::currentTimeMillis
) {
    companion object {
        const val CLAIM_COOLDOWN_MS: Long = 3_000L
    }

    private val appContext = context.applicationContext
    private val cooldownTracker = RewardCooldownTracker(CLAIM_COOLDOWN_MS)

    private val _adState = MutableStateFlow<RewardedAdState>(RewardedAdState.Idle)
    val adState: StateFlow<RewardedAdState> = _adState.asStateFlow()

    @Volatile
    private var sdkInitialized = false

    @Volatile
    private var isInitializing = false

    @Volatile
    private var isLoading = false

    @Volatile
    private var isShowing = false

    @Volatile
    private var rewardedAd: RewardedAd? = null

    @Volatile
    private var lastIssue: AdIssueInfo? = null

    fun initializeAndPreload() {
        if (sdkInitialized) {
            preload()
            return
        }
        if (isInitializing) return
        isInitializing = true
        runCatching {
            MobileAds.initialize(appContext) {
                sdkInitialized = true
                isInitializing = false
                preload()
            }
        }.onFailure { err ->
            isInitializing = false
            val issue = AdBlockDiagnostics.classifyLoadFailure(
                isOnline = isOnline(),
                privateDns = AdBlockDiagnostics.inspectPrivateDns(appContext),
                errorCode = null,
                errorMessage = err.message
            )
            lastIssue = issue
            _adState.value = RewardedAdState.Unavailable(issue)
        }
    }

    fun preload(force: Boolean = false) {
        if (isShowing || isLoading) return
        if (!force && rewardedAd != null) {
            lastIssue = null
            _adState.value = RewardedAdState.Ready
            return
        }
        if (!isOnline()) {
            val issue = AdBlockDiagnostics.offlineIssue()
            lastIssue = issue
            _adState.value = RewardedAdState.Unavailable(issue)
            return
        }
        if (!sdkInitialized) {
            initializeAndPreload()
            return
        }

        isLoading = true
        lastIssue = null
        _adState.value = RewardedAdState.Loading

        runCatching {
            val request = AdRequest.Builder().build()
            RewardedAd.load(
                appContext,
                adUnitId,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                        isLoading = false
                        lastIssue = null
                        _adState.value = RewardedAdState.Ready
                    }

                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        rewardedAd = null
                        isLoading = false
                        val issue = AdBlockDiagnostics.classifyLoadFailure(
                            isOnline = isOnline(),
                            privateDns = AdBlockDiagnostics.inspectPrivateDns(appContext),
                            errorCode = adError.code,
                            errorMessage = adError.message
                        )
                        lastIssue = issue
                        _adState.value = RewardedAdState.Unavailable(issue)
                    }
                }
            )
        }.onFailure { err ->
            rewardedAd = null
            isLoading = false
            val issue = AdBlockDiagnostics.classifyLoadFailure(
                isOnline = isOnline(),
                privateDns = AdBlockDiagnostics.inspectPrivateDns(appContext),
                errorCode = null,
                errorMessage = err.message
            )
            lastIssue = issue
            _adState.value = RewardedAdState.Unavailable(issue)
        }
    }

    fun show(
        activity: Activity?,
        onRewardEarned: () -> Unit,
        onClosedWithoutReward: () -> Unit,
        onUnavailable: (AdIssueInfo) -> Unit
    ) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onUnavailable(
                AdIssueInfo(
                    reason = AdUnavailableReason.OTHER,
                    title = "Ad Couldn't Open",
                    message = "Unable to open the rewarded test ad right now. Please try again."
                )
            )
            return
        }
        if (isShowing) {
            onUnavailable(
                AdIssueInfo(
                    reason = AdUnavailableReason.LOADING,
                    title = "Ad Already Open",
                    message = "A rewarded test ad is already open."
                )
            )
            return
        }
        if (!isOnline()) {
            val issue = AdBlockDiagnostics.offlineIssue()
            lastIssue = issue
            _adState.value = RewardedAdState.Unavailable(issue)
            onUnavailable(issue)
            return
        }
        val cooldownSec = cooldownTracker.remainingSecondsCeil(nowMs())
        if (cooldownSec > 0) {
            onUnavailable(AdBlockDiagnostics.cooldownIssue(cooldownSec))
            return
        }

        val ad = rewardedAd
        if (ad == null) {
            val issue = when {
                isLoading || isInitializing -> AdBlockDiagnostics.loadingIssue()
                lastIssue != null -> {
                    val existing = lastIssue!!
                    // Re-check Private DNS live in case the user just toggled it off.
                    val dnsNow = AdBlockDiagnostics.inspectPrivateDns(appContext)
                    preload(force = true)
                    if (existing.reason == AdUnavailableReason.PRIVATE_DNS_OR_BLOCKER &&
                        !AdBlockDiagnostics.isLikelyAdBlockingDns(dnsNow.serverName)
                    ) {
                        AdBlockDiagnostics.loadingIssue()
                    } else {
                        existing
                    }
                }
                else -> {
                    preload(force = true)
                    AdBlockDiagnostics.loadingIssue()
                }
            }
            onUnavailable(issue)
            return
        }

        val cycleGuard = RewardShowCycleGuard()
        isShowing = true
        rewardedAd = null
        lastIssue = null
        _adState.value = RewardedAdState.Showing

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                _adState.value = RewardedAdState.Showing
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                if (!cycleGuard.markFailedAndConsumeTerminal()) return
                isShowing = false
                val issue = AdBlockDiagnostics.classifyLoadFailure(
                    isOnline = isOnline(),
                    privateDns = AdBlockDiagnostics.inspectPrivateDns(appContext),
                    errorCode = adError.code,
                    errorMessage = adError.message
                )
                lastIssue = issue
                _adState.value = RewardedAdState.Unavailable(issue)
                onUnavailable(issue)
                preload(force = true)
            }

            override fun onAdDismissedFullScreenContent() {
                val outcome = cycleGuard.consumeDismissOutcome()
                isShowing = false
                _adState.value = RewardedAdState.Idle
                when (outcome) {
                    RewardCycleOutcome.EARNED -> {
                        cooldownTracker.recordClaim(nowMs())
                        onRewardEarned()
                    }
                    RewardCycleOutcome.CLOSED_WITHOUT_REWARD -> onClosedWithoutReward()
                    RewardCycleOutcome.ALREADY_HANDLED -> Unit
                }
                preload(force = true)
            }
        }

        runCatching {
            ad.show(activity) { _ ->
                cycleGuard.markRewardEarned()
            }
        }.onFailure { err ->
            if (!cycleGuard.markFailedAndConsumeTerminal()) return@onFailure
            isShowing = false
            val issue = AdBlockDiagnostics.classifyLoadFailure(
                isOnline = isOnline(),
                privateDns = AdBlockDiagnostics.inspectPrivateDns(appContext),
                errorCode = null,
                errorMessage = err.message
            )
            lastIssue = issue
            _adState.value = RewardedAdState.Unavailable(issue)
            onUnavailable(issue)
            preload(force = true)
        }
    }

    fun release() {
        rewardedAd = null
        isLoading = false
        isShowing = false
        lastIssue = null
        _adState.value = RewardedAdState.Idle
    }
}
