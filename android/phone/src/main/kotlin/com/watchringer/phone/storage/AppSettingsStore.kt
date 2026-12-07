package com.watchringer.phone.storage

import android.content.Context
import com.watchringer.core.OperationMode

data class AppSettings(
    val mode: OperationMode = OperationMode.OFF,
    val boundNodeId: String? = null,
    val boundNodeName: String? = null,
    val boundHfpAddress: String? = null,
    val boundHfpName: String? = null,
    val ohealthConfirmed: Boolean = false,
    val testCallConfirmed: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val pauseOnMultiHfp: Boolean = true,
    val themeMode: String = "SYSTEM",
    val amoledDark: Boolean = false,
    val dynamicColor: Boolean = true
)

class AppSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("watchringer_settings", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): AppSettings {
        val modeName = prefs.getString(KEY_MODE, OperationMode.OFF.name)
        val mode = runCatching { OperationMode.valueOf(modeName ?: OperationMode.OFF.name) }
            .getOrDefault(OperationMode.OFF)
        return AppSettings(
            mode = mode,
            boundNodeId = prefs.getString(KEY_BOUND_NODE_ID, null)?.takeIf { it.isNotBlank() },
            boundNodeName = prefs.getString(KEY_BOUND_NODE_NAME, null)?.takeIf { it.isNotBlank() },
            boundHfpAddress = prefs.getString(KEY_BOUND_HFP_ADDR, null)?.takeIf { it.isNotBlank() },
            boundHfpName = prefs.getString(KEY_BOUND_HFP_NAME, null)?.takeIf { it.isNotBlank() },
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
        prefs.edit()
            .putString(KEY_MODE, settings.mode.name)
            .putString(KEY_BOUND_NODE_ID, settings.boundNodeId)
            .putString(KEY_BOUND_NODE_NAME, settings.boundNodeName)
            .putString(KEY_BOUND_HFP_ADDR, settings.boundHfpAddress)
            .putString(KEY_BOUND_HFP_NAME, settings.boundHfpName)
            .putBoolean(KEY_OHEALTH_CONFIRMED, settings.ohealthConfirmed)
            .putBoolean(KEY_TEST_CALL_CONFIRMED, settings.testCallConfirmed)
            .putBoolean(KEY_ONBOARDING_COMPLETED, settings.onboardingCompleted)
            .putBoolean(KEY_PAUSE_MULTI_HFP, settings.pauseOnMultiHfp)
            .putString(KEY_THEME_MODE, settings.themeMode)
            .putBoolean(KEY_AMOLED_DARK, settings.amoledDark)
            .putBoolean(KEY_DYNAMIC_COLOR, settings.dynamicColor)
            .apply()
    }

    companion object {
        private const val KEY_MODE = "mode"
        private const val KEY_BOUND_NODE_ID = "bound_node_id"
        private const val KEY_BOUND_NODE_NAME = "bound_node_name"
        private const val KEY_BOUND_HFP_ADDR = "bound_hfp_addr"
        private const val KEY_BOUND_HFP_NAME = "bound_hfp_name"
        private const val KEY_OHEALTH_CONFIRMED = "ohealth_confirmed"
        private const val KEY_TEST_CALL_CONFIRMED = "test_call_confirmed"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_PAUSE_MULTI_HFP = "pause_multi_hfp"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AMOLED_DARK = "amoled_dark"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
    }
}
