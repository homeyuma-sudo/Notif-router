package com.example.notifyai

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.example.notifyai.data.AppDatabase
import com.example.notifyai.data.Message
import com.example.notifyai.notify.Notifications
import com.example.notifyai.provider.ProviderRegistry
import com.example.notifyai.security.SecretStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ConversationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requestMutex = Mutex()
    // onStartCommand is called on the main thread, so this counter is too.
    private var pendingRequests = 0
    private val dao by lazy { AppDatabase.get(this).conversationDao() }

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action != ACTION_REPLY && action != ACTION_RETRY && action != ACTION_SEND_LONG_REPLY) return START_NOT_STICKY
        val startNotice = Notifications.build(this, Notifications.latestResponse(this), sending = true)
        if (Build.VERSION.SDK_INT >= 29) ServiceCompat.startForeground(this, Notifications.NOTIFICATION_ID, startNotice, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(Notifications.NOTIFICATION_ID, startNotice)
        pendingRequests += 1

        scope.launch {
            requestMutex.withLock {
                try {
                    if (action == ACTION_REPLY) {
                        val text = intent?.getStringExtra(EXTRA_TEXT)?.trim().orEmpty()
                        if (text.isNotEmpty()) dao.addMessage(Message(role = "user", content = text))
                    }
                    else if (action == ACTION_SEND_LONG_REPLY) {
                        val draft = Notifications.longReplyDraft(this@ConversationService)
                        if (draft.isBlank()) throw IllegalStateException("Add a reply part first.")
                        dao.addMessage(Message(role = "user", content = draft))
                        Notifications.clearLongReplyDraft(this@ConversationService)
                    }
                    val settings = dao.settings() ?: com.example.notifyai.data.AppSettings().also { dao.saveSettings(it) }
                    val key = SecretStore(this@ConversationService).getApiKey()
                        ?: throw IllegalStateException("Add your API key in Notes AI settings, then try again.")
                    val history = dao.allMessages().takeLast(MAX_CONTEXT_MESSAGES)
                    val response = withContext(Dispatchers.IO) {
                        ProviderRegistry.forId(settings.provider).complete(settings, key, history)
                    }
                    dao.addMessage(Message(role = "assistant", content = response))
                    Notifications.rememberLatestResponse(this@ConversationService, response)
                    updateNotice(response, false)
                } catch (e: Exception) {
                    val latest = runCatching { dao.allMessages().lastOrNull { it.role == "assistant" }?.content }.getOrNull().orEmpty()
                    val errorText = "${latest.takeIf { it.isNotBlank() }?.plus("\n\n") ?: ""}Couldn't get a response: ${e.message ?: "Network error"}"
                    updateNotice(errorText, true)
                } finally {
                    withContext(Dispatchers.Main) {
                        pendingRequests -= 1
                        if (pendingRequests == 0) {
                            // Keep the user-visible reply notification after the FGS ends.
                            stopForeground(Service.STOP_FOREGROUND_DETACH)
                            stopSelf()
                        }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun updateNotice(text: String, error: Boolean) {
        NotificationManagerCompat.from(this).notify(Notifications.NOTIFICATION_ID, Notifications.build(this, text, error = error))
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_REPLY = "com.example.notifyai.REPLY"
        const val ACTION_RETRY = "com.example.notifyai.RETRY"
        const val ACTION_SEND_LONG_REPLY = "com.example.notifyai.SEND_LONG_REPLY"
        const val EXTRA_TEXT = "text"
        private const val MAX_CONTEXT_MESSAGES = 20
    }
}
