package com.example.notifyai

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.notifyai.data.AppDatabase
import com.example.notifyai.data.AppSettings
import com.example.notifyai.notify.Notifications
import com.example.notifyai.security.SecretStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : Activity() {
    private val scope = CoroutineScope(Dispatchers.Main)
    private lateinit var provider: Spinner
    private lateinit var model: EditText
    private lateinit var endpoint: EditText
    private lateinit var apiKey: EditText
    private lateinit var systemPrompt: EditText
    private lateinit var status: TextView
    private val providerIds = listOf("openrouter", "openai", "gemini", "custom")
    private var selectedProviderId = "openrouter"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifications.ensureChannel(this)
        buildScreen()
        loadSettings()
        requestNotificationPermissionIfNeeded()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
        val scroll = ScrollView(this).apply { addView(root) }
        val title = TextView(this).apply { text = "Notify AI"; textSize = 28f; setPadding(0, 0, 0, 6) }
        root.addView(title)
        root.addView(label("Set up once. Continue the same conversation from the notification Reply action."))
        status = label("Notifications are used for the persistent conversation.")
        root.addView(status)
        root.addView(label("Provider"))
        provider = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("OpenRouter", "OpenAI", "Gemini", "OpenAI-compatible"))
        }
        root.addView(provider, match())
        provider.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                val nextProviderId = providerIds[position]
                if (nextProviderId != selectedProviderId) {
                    if (::endpoint.isInitialized && (endpoint.text.isNullOrBlank() || endpoint.text.toString() == defaultEndpoint(selectedProviderId))) {
                        endpoint.setText(defaultEndpoint(nextProviderId))
                    }
                    if (::model.isInitialized && (model.text.isNullOrBlank() || model.text.toString() == defaultModel(selectedProviderId))) {
                        model.setText(defaultModel(nextProviderId))
                    }
                    selectedProviderId = nextProviderId
                }
            }
        }
        root.addView(label("Model")); model = field("openai/gpt-4o-mini")
        root.addView(model, match())
        root.addView(label("API endpoint")); endpoint = field("https://openrouter.ai/api/v1/chat/completions")
        root.addView(endpoint, match())
        root.addView(label("API key (stored encrypted on this device)"))
        apiKey = field("API key").apply { inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        root.addView(apiKey, match())
        root.addView(label("System instruction")); systemPrompt = field("You are a helpful assistant. Keep responses concise enough to read in a notification.").apply { minLines = 3; gravity = Gravity.TOP }
        root.addView(systemPrompt, match())
        root.addView(button("Save settings and show conversation notification") { saveSettings() })
        root.addView(button("Allow notifications") { requestNotificationPermissionIfNeeded(force = true) })
        root.addView(button("Allow background replies on HyperOS / Android") { openBatterySettings() })
        root.addView(button("Reset conversation") { resetConversation() })
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        setContentView(scroll)
    }

    private fun loadSettings() {
        scope.launch {
            val settings = withContext(Dispatchers.IO) { AppDatabase.get(this@MainActivity).conversationDao().settings() ?: AppSettings() }
            provider.setSelection(providerIds.indexOf(settings.provider).coerceAtLeast(0))
            model.setText(settings.model); endpoint.setText(settings.apiBaseUrl); systemPrompt.setText(settings.systemPrompt)
            refreshStatus()
        }
    }

    private fun saveSettings() {
        val selected = providerIds[provider.selectedItemPosition]
        val settings = AppSettings(provider = selected, model = model.text.toString().trim(),
            apiBaseUrl = endpoint.text.toString().trim().ifBlank { defaultEndpoint(selected) },
            systemPrompt = systemPrompt.text.toString().trim().ifBlank { "You are a helpful assistant." })
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    AppDatabase.get(this@MainActivity).conversationDao().saveSettings(settings)
                    if (apiKey.text.isNotBlank()) SecretStore(this@MainActivity).saveApiKey(apiKey.text.toString().trim())
                }
                status.text = if (SecretStore(this@MainActivity).getApiKey() == null) "Saved. Add a valid provider API key to start replying." else "Saved. Reply from the notification to continue this conversation."
                apiKey.text.clear()
                showCurrentNotification()
            } catch (e: Exception) { status.text = "Couldn't save settings: ${e.message}" }
        }
    }

    private fun showCurrentNotification() {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            status.text = "Settings saved. Enable notifications to use inline replies."
            return
        }
        scope.launch {
            val latest = withContext(Dispatchers.IO) {
                AppDatabase.get(this@MainActivity).conversationDao().allMessages().lastOrNull { it.role == "assistant" }?.content
            }
            if (!latest.isNullOrBlank()) Notifications.rememberLatestResponse(this@MainActivity, latest)
            NotificationManagerCompat.from(this@MainActivity).notify(Notifications.NOTIFICATION_ID,
                Notifications.build(this@MainActivity, latest ?: "Reply here to start your conversation"))
        }
    }

    private fun resetConversation() {
        scope.launch {
            withContext(Dispatchers.IO) { AppDatabase.get(this@MainActivity).conversationDao().clearMessages() }
            Notifications.forgetLatestResponse(this@MainActivity)
            showCurrentNotification()
            status.text = "Conversation reset. Your provider and API key are unchanged."
        }
    }

    private fun requestNotificationPermissionIfNeeded(force: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 && (force || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
    }

    private fun openBatterySettings() {
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (Build.VERSION.SDK_INT >= 23 && !pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")))
            } else startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }

    private fun refreshStatus() {
        val notice = if (NotificationManagerCompat.from(this).areNotificationsEnabled()) "Notifications enabled" else "Notifications are disabled — inline reply cannot work until enabled."
        val key = SecretStore(this).getApiKey()
        status.text = "$notice\nAPI key ${if (key == null) "not set" else "saved securely"}. For HyperOS, set Notify AI battery use to No restrictions and allow autostart if available."
    }

    private fun defaultEndpoint(id: String) = when (id) {
        "openai" -> "https://api.openai.com/v1/chat/completions"
        "gemini" -> "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
        "custom" -> ""
        else -> "https://openrouter.ai/api/v1/chat/completions"
    }
    private fun defaultModel(id: String) = when (id) {
        "openai" -> "gpt-4o-mini"
        "gemini" -> "gemini-3.7-flash"
        "custom" -> "model-name"
        else -> "openai/gpt-4o-mini"
    }
    private fun label(text: String) = TextView(this).apply { this.text = text; textSize = 15f; setPadding(0, 14, 0, 4) }
    private fun field(hintText: String) = EditText(this).apply { hint = hintText; setSingleLine(false) }
    private fun match() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun button(text: String, action: () -> Unit) = Button(this).apply { this.text = text; setOnClickListener { action() } }
}
