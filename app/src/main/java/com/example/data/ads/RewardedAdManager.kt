package com.example.data.ads

import android.app.Activity
import android.content.Context
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface RewardedAdState {
    data object Idle : RewardedAdState
    data object Loading : RewardedAdState
    data object Ready : RewardedAdState
    data object Showing : RewardedAdState
    data class Unavailable(val reason: String) : RewardedAdState
}

/**
 * Manages preloading and showing Google AdMob Rewarded Ads using the configured ad unit ID.
 * During development/testing, BuildConfig.ADMOB_REWARDED_AD_UNIT_ID strictly points to
 * Google's official Rewarded test unit (`ca-app-pub-3940256099942544/5224354917`).
 */
class RewardedAdManager(
    context: Context,
    private val isOnline: () -> Boolean,
    private val adUnitId: String = BuildConfig.ADMOB_REWARDED_AD_UNIT_ID
) {
    private val appContext = context.applicationContext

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
            _adState.value = RewardedAdState.Unavailable(
                err.message?.takeIf { it.isNotBlank() } ?: "Ad SDK unavailable on this device."
            )
        }
    }

    fun preload(force: Boolean = false) {
        if (isShowing || isLoading) return
        if (!force && rewardedAd != null) {
            _adState.value = RewardedAdState.Ready
            return
        }
        if (!isOnline()) {
            _adState.value = RewardedAdState.Unavailable("Connect to internet to load a test ad.")
            return
        }
        if (!sdkInitialized) {
            initializeAndPreload()
            return
        }

        isLoading = true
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
                        _adState.value = RewardedAdState.Ready
                    }

                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        rewardedAd = null
                        isLoading = false
                        _adState.value = RewardedAdState.Unavailable(
                            "Test ad could not load (${adError.code}). Tap again to retry."
                        )
                    }
                }
            )
        }.onFailure { err ->
            rewardedAd = null
            isLoading = false
            _adState.value = RewardedAdState.Unavailable(
                err.message?.takeIf { it.isNotBlank() } ?: "Test ad failed to start loading."
            )
        }
    }

    fun show(
        activity: Activity?,
        onRewardEarned: () -> Unit,
        onClosedWithoutReward: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onUnavailable("Unable to open test ad right now.")
            return
        }
        if (isShowing) {
            onUnavailable("A test ad is already open.")
            return
        }
        if (!isOnline()) {
            _adState.value = RewardedAdState.Unavailable("Connect to internet to watch a test ad.")
            onUnavailable("Connect to internet to watch a test ad.")
            return
        }

        val ad = rewardedAd
        if (ad == null) {
            val msg = if (isLoading || isInitializing) {
                "Test ad is still loading — please tap again in a moment."
            } else {
                preload(force = true)
                "Loading test ad — please tap again in a moment."
            }
            onUnavailable(msg)
            return
        }

        var rewardEarned = false
        var showFailed = false
        isShowing = true
        rewardedAd = null
        _adState.value = RewardedAdState.Showing

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                _adState.value = RewardedAdState.Showing
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                showFailed = true
                isShowing = false
                _adState.value = RewardedAdState.Unavailable(
                    "Test ad failed to display (${adError.code})."
                )
                onUnavailable("Test ad failed to display. Please try again.")
                preload(force = true)
            }

            override fun onAdDismissedFullScreenContent() {
                isShowing = false
                _adState.value = RewardedAdState.Idle
                if (!showFailed) {
                    if (rewardEarned) {
                        onRewardEarned()
                    } else {
                        onClosedWithoutReward()
                    }
                }
                preload(force = true)
            }
        }

        runCatching {
            ad.show(activity) { _ ->
                rewardEarned = true
            }
        }.onFailure {
            showFailed = true
            isShowing = false
            _adState.value = RewardedAdState.Unavailable("Test ad could not be displayed.")
            onUnavailable("Test ad could not be displayed. Please try again.")
            preload(force = true)
        }
    }

    fun release() {
        rewardedAd = null
        isLoading = false
        isShowing = false
        _adState.value = RewardedAdState.Idle
    }
}
