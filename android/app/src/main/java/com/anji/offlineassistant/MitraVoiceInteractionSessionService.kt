package com.anji.offlineassistant

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/** Creates the lightweight assistant session used by Android's assistant affordances. */
class MitraVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        MitraVoiceInteractionSession(this)
}

private class MitraVoiceInteractionSession(
    private val hostContext: android.content.Context
) : VoiceInteractionSession(hostContext) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        startAssistantActivity(
            Intent(hostContext, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        )
        hide()
    }
}
