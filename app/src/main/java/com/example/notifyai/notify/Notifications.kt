package com.example.notifyai.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.example.notifyai.ReplyReceiver
import com.example.notifyai.RetryReceiver

object Notifications {
    const val CHANNEL_ID = "conversation"
    const val NOTIFICATION_ID = 42
    const val REMOTE_INPUT_KEY = "reply_text"
    const val LONG_REPLY_INPUT_KEY = "long_reply_part"
    const val ACTION_ADD_LONG_REPLY_PART = "com.example.notifyai.ADD_LONG_REPLY_PART"
    const val ACTION_SEND_LONG_REPLY = "com.example.notifyai.SEND_LONG_REPLY"
    private const val LONG_REPLY_DRAFT_KEY = "long_reply_draft"

    fun rememberLatestResponse(context: Context, text: String) {
        context.getSharedPreferences("notification", Context.MODE_PRIVATE).edit().putString("latest_response", text).apply()
    }

    fun forgetLatestResponse(context: Context) {
        context.getSharedPreferences("notification", Context.MODE_PRIVATE).edit().remove("latest_response").apply()
    }

    fun longReplyDraft(context: Context): String = context.getSharedPreferences("notification", Context.MODE_PRIVATE)
        .getString(LONG_REPLY_DRAFT_KEY, "").orEmpty()

    @Synchronized
    fun appendLongReplyPart(context: Context, part: String) {
        val previous = longReplyDraft(context)
        val next = if (previous.isBlank()) part.trim() else previous + System.lineSeparator() + part.trim()
        context.getSharedPreferences("notification", Context.MODE_PRIVATE).edit()
            .putString(LONG_REPLY_DRAFT_KEY, next).apply()
    }

    fun clearLongReplyDraft(context: Context) {
        context.getSharedPreferences("notification", Context.MODE_PRIVATE).edit().remove(LONG_REPLY_DRAFT_KEY).apply()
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

    fun build(context: Context, latest: String, sending: Boolean = false, error: Boolean = false): android.app.Notification {
        val hasLongReplyDraft = longReplyDraft(context).isNotBlank()
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (sending) "Notes AI · Thinking…" else "Notes AI")
            .setContentText(latest.ifBlank { "Reply to start your conversation" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(latest.ifBlank { "Reply to start your conversation" }))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(replyAction(context))
            .apply {
                if (!sending && error) {
                    val retry = PendingIntent.getBroadcast(context, 2, Intent(context, RetryReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    addAction(android.R.drawable.ic_popup_sync, "Retry", retry)
                }
                if (!sending) {
                    if (!error || !hasLongReplyDraft) addAction(addLongReplyPartAction(context))
                    if (hasLongReplyDraft) addAction(sendLongReplyAction(context))
                }
            }
            .build()
    }

    private fun replyAction(context: Context): NotificationCompat.Action {
        val input = RemoteInput.Builder(REMOTE_INPUT_KEY).setLabel("Message").build()
        val intent = Intent(context, ReplyReceiver::class.java)
        val pending = PendingIntent.getBroadcast(context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        return NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "Reply", pending)
            .addRemoteInput(input).setAllowGeneratedReplies(true).setShowsUserInterface(false).build()
    }

    private fun addLongReplyPartAction(context: Context): NotificationCompat.Action {
        val input = RemoteInput.Builder(LONG_REPLY_INPUT_KEY).setLabel("Add a message part").build()
        val intent = Intent(context, ReplyReceiver::class.java).setAction(ACTION_ADD_LONG_REPLY_PART)
        val pending = PendingIntent.getBroadcast(context, 4, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        return NotificationCompat.Action.Builder(android.R.drawable.ic_menu_add, "Add part", pending)
            .addRemoteInput(input).setAllowGeneratedReplies(false).setShowsUserInterface(false).build()
    }

    private fun sendLongReplyAction(context: Context): NotificationCompat.Action {
        val intent = Intent(context, RetryReceiver::class.java).setAction(ACTION_SEND_LONG_REPLY)
        val pending = PendingIntent.getBroadcast(context, 5, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "Send long reply", pending).build()
    }
}
