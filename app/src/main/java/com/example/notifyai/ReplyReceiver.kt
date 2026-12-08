package com.example.notifyai

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.notifyai.notify.Notifications

class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val resultKey = if (intent.action == Notifications.ACTION_ADD_LONG_REPLY_PART) {
            Notifications.LONG_REPLY_INPUT_KEY
        } else {
            Notifications.REMOTE_INPUT_KEY
        }
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(resultKey)?.toString()?.trim()
        if (text.isNullOrBlank()) return
        if (intent.action == Notifications.ACTION_ADD_LONG_REPLY_PART) {
            Notifications.appendLongReplyPart(context, text)
            NotificationManagerCompat.from(context).notify(
                Notifications.NOTIFICATION_ID,
                Notifications.build(context, Notifications.latestResponse(context))
            )
            return
        }
        val service = Intent(context, ConversationService::class.java).setAction(ConversationService.ACTION_REPLY).putExtra(ConversationService.EXTRA_TEXT, text)
        androidx.core.content.ContextCompat.startForegroundService(context, service)
    }
}

class RetryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = if (intent.action == Notifications.ACTION_SEND_LONG_REPLY) {
            ConversationService.ACTION_SEND_LONG_REPLY
        } else {
            ConversationService.ACTION_RETRY
        }
        val service = Intent(context, ConversationService::class.java).setAction(action)
        androidx.core.content.ContextCompat.startForegroundService(context, service)
    }
}
