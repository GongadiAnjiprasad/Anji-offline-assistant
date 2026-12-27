package com.anji.offlineassistant

import android.content.Context
import android.content.SharedPreferences

/** Persistent opt-in settings. API keys are kept only in [OnlineCredentialStore]. */
internal class OnlineSettingsStore(context: Context) {
    private val preferences: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    internal val credentials: OnlineCredentialStore by lazy { OnlineCredentialStore(context) }

    val enabled: Boolean
        get() = preferences.getBoolean(KEY_ENABLED, false)

    val endpoint: String
        get() = preferences.getString(KEY_ENDPOINT, OnlineAiConfig.DEFAULT_ENDPOINT)
            ?: OnlineAiConfig.DEFAULT_ENDPOINT

    val model: String
        get() = preferences.getString(KEY_MODEL, OnlineAiConfig.DEFAULT_MODEL)
            ?: OnlineAiConfig.DEFAULT_MODEL

    fun config(): OnlineAiConfig = OnlineAiConfig.validate(endpoint, model)

    fun hasSavedKey(): Boolean = credentials.load()?.isNotBlank() == true

    /** Saves a new key when supplied, otherwise retains the existing encrypted key. */
    fun save(endpointRaw: String, modelRaw: String, apiKey: String?): OnlineAiConfig {
        val config = OnlineAiConfig.validate(endpointRaw, modelRaw)
        // Validate before trimming so a trailing newline or other control character
        // cannot be silently converted into a different, apparently valid header value.
        val suppliedKey = apiKey?.let { raw ->
            if (raw.isBlank()) null else {
                OnlineCredentialStore.validateApiKey(raw)
                raw.trim()
            }
        }
        val key = suppliedKey ?: credentials.load()
        require(!key.isNullOrBlank()) { "Enter an API key or save a new one before enabling online AI." }
        if (suppliedKey != null) credentials.save(suppliedKey)
        preferences.edit()
            .putString(KEY_ENDPOINT, config.endpoint)
            .putString(KEY_MODEL, config.model)
            .putBoolean(KEY_ENABLED, true)
            .apply()
        return config
    }

    fun disable() {
        preferences.edit().putBoolean(KEY_ENABLED, false).apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
        credentials.clear()
    }

    companion object {
        private const val PREFERENCES_NAME = "mitra_online_ai"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_ENDPOINT = "endpoint"
        private const val KEY_MODEL = "model"
    }
}
