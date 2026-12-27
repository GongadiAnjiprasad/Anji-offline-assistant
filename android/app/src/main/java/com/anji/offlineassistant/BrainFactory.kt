package com.anji.offlineassistant

import android.content.Context
import java.io.File

/**
 * Creates the local brain in offline builds and the opt-in hybrid brain only in
 * the dedicated online build. No network client is created for offline APKs.
 */
internal fun createAssistantBrain(context: Context, cacheDirectory: () -> File): LocalBrain {
    val local = LiteRtLocalBrain(cacheDirectory)
    if (!BuildConfig.ONLINE_ENABLED) return local
    val settings = OnlineSettingsStore(context)
    return HybridBrain(local, OnlineChatClient(settings))
}
