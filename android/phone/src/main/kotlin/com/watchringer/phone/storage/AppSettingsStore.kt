package com.watchringer.phone.storage

import android.content.Context
import com.watchringer.core.BoundWatchProfile
import com.watchringer.core.OperationMode
import org.json.JSONArray
import org.json.JSONObject

data class AppSettings(
    val mode: OperationMode = OperationMode.OFF,
    val boundWatches: List<BoundWatchProfile> = emptyList(),
    val ohealthConfirmed: Boolean = false,
    val testCallConfirmed: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val pauseOnMultiHfp: Boolean = true,
    val themeMode: String = "SYSTEM",
    val amoledDark: Boolean = false,
    val dynamicColor: Boolean = true
) {
    val hasAnyOnePlusWatch: Boolean
        get() = boundWatches.any { it.isOnePlusOHealth }
}

fun detectOnePlusOHealth(vararg names: String): Boolean = names.any { name ->
    name.contains("oneplus", ignoreCase = true) || name.contains("opwwe", ignoreCase = true)
}

class AppSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("watchringer_settings", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): AppSettings {
        val modeName = prefs.getString(KEY_MODE, OperationMode.OFF.name)
        val mode = runCatching { OperationMode.valueOf(modeName ?: OperationMode.OFF.name) }
            .getOrDefault(OperationMode.OFF)
        val watches = loadBoundWatches()
        return AppSettings(
            mode = mode,
            boundWatches = watches,
            ohealthConfirmed = prefs.getBoolean(KEY_OHEALTH_CONFIRMED, false),
            testCallConfirmed = prefs.getBoolean(KEY_TEST_CALL_CONFIRMED, false),
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false),
            pauseOnMultiHfp = prefs.getBoolean(KEY_PAUSE_MULTI_HFP, true),
            themeMode = prefs.getString(KEY_THEME_MODE, "SYSTEM") ?: "SYSTEM",
            amoledDark = prefs.getBoolean(KEY_AMOLED_DARK, false),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)
        )
    }

    @Synchronized
    fun save(settings: AppSettings) {
        val array = JSONArray()
        settings.boundWatches.forEach { watch ->
            array.put(
                JSONObject().apply {
                    put("nodeId", watch.nodeId)
                    put("displayName", watch.displayName)
                    put("hfpKey", watch.hfpKey)
                    put("hfpDisplayName", watch.hfpDisplayName)
                    put("isOnePlusOHealth", watch.isOnePlusOHealth)
                }
            )
        }
        prefs.edit()
            .putString(KEY_MODE, settings.mode.name)
            .putString(KEY_BOUND_WATCHES_JSON, array.toString())
            .remove(KEY_LEGACY_NODE_ID)
            .remove(KEY_LEGACY_NODE_NAME)
            .remove(KEY_LEGACY_HFP_ADDR)
            .remove(KEY_LEGACY_HFP_NAME)
            .putBoolean(KEY_OHEALTH_CONFIRMED, settings.ohealthConfirmed)
            .putBoolean(KEY_TEST_CALL_CONFIRMED, settings.testCallConfirmed)
            .putBoolean(KEY_ONBOARDING_COMPLETED, settings.onboardingCompleted)
            .putBoolean(KEY_PAUSE_MULTI_HFP, settings.pauseOnMultiHfp)
            .putString(KEY_THEME_MODE, settings.themeMode)
            .putBoolean(KEY_AMOLED_DARK, settings.amoledDark)
            .putBoolean(KEY_DYNAMIC_COLOR, settings.dynamicColor)
            .apply()
    }

    private fun loadBoundWatches(): List<BoundWatchProfile> {
        val raw = prefs.getString(KEY_BOUND_WATCHES_JSON, null)
        if (!raw.isNullOrBlank()) {
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val nodeId = obj.optString("nodeId", "").trim()
                        if (nodeId.isNotEmpty()) {
                            val displayName = obj.optString("displayName", "Wear OS часы")
                            val hfpKey = obj.optString("hfpKey", "")
                            val hfpDisplayName = obj.optString("hfpDisplayName", "")
                            val isOnePlus = if (obj.has("isOnePlusOHealth")) {
                                obj.optBoolean("isOnePlusOHealth", false)
                            } else {
                                detectOnePlusOHealth(displayName, hfpDisplayName)
                            }
                            add(
                                BoundWatchProfile(
                                    nodeId = nodeId,
                                    displayName = displayName,
                                    hfpKey = hfpKey,
                                    hfpDisplayName = hfpDisplayName,
                                    isOnePlusOHealth = isOnePlus
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }

        // One-time migration from legacy single-watch keys
        val legacyNodeId = prefs.getString(KEY_LEGACY_NODE_ID, null)?.takeIf { it.isNotBlank() }
        if (legacyNodeId != null) {
            val nodeName = prefs.getString(KEY_LEGACY_NODE_NAME, null) ?: "Wear OS часы"
            val hfpAddr = prefs.getString(KEY_LEGACY_HFP_ADDR, null) ?: ""
            val hfpName = prefs.getString(KEY_LEGACY_HFP_NAME, null) ?: ""
            return listOf(
                BoundWatchProfile(
                    nodeId = legacyNodeId,
                    displayName = nodeName,
                    hfpKey = hfpAddr,
                    hfpDisplayName = hfpName,
                    isOnePlusOHealth = detectOnePlusOHealth(nodeName, hfpName)
                )
            )
        }
        return emptyList()
    }

    companion object {
        private const val KEY_MODE = "mode"
        private const val KEY_BOUND_WATCHES_JSON = "bound_watches_json"
        private const val KEY_LEGACY_NODE_ID = "bound_node_id"
        private const val KEY_LEGACY_NODE_NAME = "bound_node_name"
        private const val KEY_LEGACY_HFP_ADDR = "bound_hfp_addr"
        private const val KEY_LEGACY_HFP_NAME = "bound_hfp_name"
        private const val KEY_OHEALTH_CONFIRMED = "ohealth_confirmed"
        private const val KEY_TEST_CALL_CONFIRMED = "test_call_confirmed"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_PAUSE_MULTI_HFP = "pause_multi_hfp"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AMOLED_DARK = "amoled_dark"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
    }
}
