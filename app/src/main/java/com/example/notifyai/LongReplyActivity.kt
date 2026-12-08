package com.example.notifyai

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/** A larger editor for devices whose notification shade truncates long RemoteInput replies. */
class LongReplyActivity : Activity() {
    private lateinit var messageInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val padding = (20 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }

        root.addView(TextView(this).apply {
            text = "Long reply"
            textSize = 24f
        })
        root.addView(TextView(this).apply {
            text = "Use this editor for longer messages. Your reply will continue in the notification conversation."
            textSize = 15f
            setPadding(0, padding / 2, 0, padding / 2)
        })

        messageInput = EditText(this).apply {
            hint = "Write your message"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setSingleLine(false)
            minLines = 8
            gravity = Gravity.TOP or Gravity.START
            setPadding(padding / 2, padding / 2, padding / 2, padding / 2)
        }
        root.addView(messageInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, padding / 2, 0, 0)
        }
        buttons.addView(Button(this).apply {
            text = "Cancel"
            setOnClickListener { finish() }
        })
        buttons.addView(Button(this).apply {
            text = "Send"
            setOnClickListener { sendReply() }
        })
        root.addView(buttons)
        setContentView(root)
        messageInput.requestFocus()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun sendReply() {
        val text = messageInput.text.toString().trim()
        if (text.isBlank()) {
            messageInput.error = "Enter a message first"
            return
        }
        val service = android.content.Intent(this, ConversationService::class.java)
            .setAction(ConversationService.ACTION_REPLY)
            .putExtra(ConversationService.EXTRA_TEXT, text)
        ContextCompat.startForegroundService(this, service)
        finish()
    }
}
