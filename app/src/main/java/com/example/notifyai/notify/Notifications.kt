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
import com.example.notifyai.LongReplyActivity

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
        .getString("latest_response", null) ?: "Start"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "conversation", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Latest notes"
            })
        }
    }

    fun build(context: Context, latest: String, sending: Boolean = false, error: Boolean = false) =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (sending) "Notes · Thinking…" else "Notes")
            .setContentText(latest.ifBlank { "Reply to start your conversation" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(latest.ifBlank { "Reply to start your conversation" }))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(replyAction(context))
            .addAction(longReplyAction(context))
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

    private fun longReplyAction(context: Context): NotificationCompat.Action {
        val intent = Intent(context, LongReplyActivity::class.java)
        val pending = PendingIntent.getActivity(
            context,
            3,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, "Long reply", pending).build()
    }
}
