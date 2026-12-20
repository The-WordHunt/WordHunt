package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.cdnPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wordhunt_cdn_prefs"
)

data class CdnSyncMetadata(
    val manifestJsonCached: String? = null,
    val manifestEtag: String? = null,
    val manifestLastCheckedMs: Long = 0L,
    val overrideBaseUrl: String? = null
)

class CdnStateStore(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.cdnPrefsDataStore)

    private object Keys {
        val MANIFEST_JSON_CACHED = stringPreferencesKey("manifest_json_cached")
        val MANIFEST_ETAG = stringPreferencesKey("manifest_etag")
        val MANIFEST_LAST_CHECKED_MS = longPreferencesKey("manifest_last_checked_ms")
        val OVERRIDE_BASE_URL = stringPreferencesKey("override_base_url")
        val LAST_NEWS_SYNC_DATE = stringPreferencesKey("last_news_sync_date")

        fun packShaKey(packId: String): Preferences.Key<String> =
            stringPreferencesKey("pack_sha_$packId")
    }

    val metadataFlow: Flow<CdnSyncMetadata> = dataStore.data.map { prefs ->
        CdnSyncMetadata(
            manifestJsonCached = prefs[Keys.MANIFEST_JSON_CACHED],
            manifestEtag = prefs[Keys.MANIFEST_ETAG],
            manifestLastCheckedMs = (prefs[Keys.MANIFEST_LAST_CHECKED_MS] ?: 0L).coerceAtLeast(0L),
            overrideBaseUrl = prefs[Keys.OVERRIDE_BASE_URL]?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    suspend fun getCachedManifestJson(): String? =
        dataStore.data.first()[Keys.MANIFEST_JSON_CACHED]?.takeIf { it.isNotBlank() }

    suspend fun getManifestEtag(): String? =
        dataStore.data.first()[Keys.MANIFEST_ETAG]?.takeIf { it.isNotBlank() }

    suspend fun getManifestLastCheckedMs(): Long =
        (dataStore.data.first()[Keys.MANIFEST_LAST_CHECKED_MS] ?: 0L).coerceAtLeast(0L)

    suspend fun saveManifest(
        manifestJson: String,
        etag: String?,
        checkedAtMs: Long
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.MANIFEST_JSON_CACHED] = manifestJson
            val cleanEtag = etag?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanEtag != null) {
                prefs[Keys.MANIFEST_ETAG] = cleanEtag
            } else {
                prefs.remove(Keys.MANIFEST_ETAG)
            }
            prefs[Keys.MANIFEST_LAST_CHECKED_MS] = checkedAtMs.coerceAtLeast(0L)
        }
    }

    suspend fun updateManifestLastChecked(checkedAtMs: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.MANIFEST_LAST_CHECKED_MS] = checkedAtMs.coerceAtLeast(0L)
        }
    }

    suspend fun getInstalledPackSha(packId: String): String? {
        if (packId.isBlank()) return null
        return dataStore.data.first()[Keys.packShaKey(packId)]?.takeIf { it.isNotBlank() }
    }

    suspend fun setInstalledPackSha(packId: String, sha256: String) {
        if (packId.isBlank()) return
        dataStore.edit { prefs ->
            prefs[Keys.packShaKey(packId)] = sha256.trim()
        }
    }

    suspend fun clearInstalledPackSha(packId: String) {
        if (packId.isBlank()) return
        dataStore.edit { prefs ->
            prefs.remove(Keys.packShaKey(packId))
        }
    }

    suspend fun getOverrideBaseUrl(): String? =
        dataStore.data.first()[Keys.OVERRIDE_BASE_URL]?.trim()?.takeIf { it.isNotEmpty() }

    suspend fun setOverrideBaseUrl(url: String?) {
        dataStore.edit { prefs ->
            val cleaned = url?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }
            if (cleaned != null) {
                prefs[Keys.OVERRIDE_BASE_URL] = cleaned
            } else {
                prefs.remove(Keys.OVERRIDE_BASE_URL)
            }
        }
    }

    suspend fun getLastNewsSyncDate(): String? =
        dataStore.data.first()[Keys.LAST_NEWS_SYNC_DATE]?.trim()?.takeIf { it.isNotEmpty() }

    suspend fun setLastNewsSyncDate(dateKey: String) {
        val clean = dateKey.trim()
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            prefs[Keys.LAST_NEWS_SYNC_DATE] = clean
        }
    }

    suspend fun clearAll() {
        dataStore.edit { it.clear() }
    }
}
