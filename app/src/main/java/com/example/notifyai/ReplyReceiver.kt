package com.example.notifyai

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput

class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(com.example.notifyai.notify.Notifications.REMOTE_INPUT_KEY)?.toString()?.trim()
        if (text.isNullOrBlank()) return
        val service = Intent(context, ConversationService::class.java).setAction(ConversationService.ACTION_REPLY).putExtra(ConversationService.EXTRA_TEXT, text)
        androidx.core.content.ContextCompat.startForegroundService(context, service)
    }
}

class RetryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val service = Intent(context, ConversationService::class.java).setAction(ConversationService.ACTION_RETRY)
        androidx.core.content.ContextCompat.startForegroundService(context, service)
    }
}
