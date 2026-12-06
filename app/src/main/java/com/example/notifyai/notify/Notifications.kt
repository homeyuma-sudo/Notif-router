package com.example.notifyai.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.example.notifyai.R
import com.example.notifyai.ReplyReceiver
import com.example.notifyai.RetryReceiver

object Notifications {
    const val CHANNEL_ID = "conversation"
    const val NOTIFICATION_ID = 42
    const val REMOTE_INPUT_KEY = "reply_text"

    fun rememberLatestResponse(context: Context, text: String) {
        context.getSharedPreferences("notification", Context.MODE_PRIVATE).edit().putString("latest_response", text).apply()
    }

    fun forgetLatestResponse(context: Context) {
        context.getSharedPreferences("notification", Context.MODE_PRIVATE).edit().remove("latest_response").apply()
    }

    fun latestResponse(context: Context): String = context.getSharedPreferences("notification", Context.MODE_PRIVATE)
        .getString("latest_response", null) ?: "Reply to start your conversation"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "AI conversation", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Latest AI response and inline reply"
            })
        }
    }

    fun build(context: Context, latest: String, sending: Boolean = false, error: Boolean = false) =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (sending) "Notify AI · Thinking…" else "Notify AI")
            .setContentText(latest.ifBlank { "Reply to start your conversation" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(latest.ifBlank { "Reply to start your conversation" }))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(replyAction(context))
            .apply {
                if (error) {
                    val retry = PendingIntent.getBroadcast(context, 2, Intent(context, RetryReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    addAction(android.R.drawable.ic_popup_sync, "Retry", retry)
                }
            }
            .build()

    private fun replyAction(context: Context): NotificationCompat.Action {
        val input = RemoteInput.Builder(REMOTE_INPUT_KEY).setLabel("Message").build()
        val intent = Intent(context, ReplyReceiver::class.java)
        val pending = PendingIntent.getBroadcast(context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        return NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "Reply", pending)
            .addRemoteInput(input).setAllowGeneratedReplies(true).setShowsUserInterface(false).build()
    }
}
