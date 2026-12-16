package com.anji.offlineassistant

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private fun respond(input: String): String {
        val text = input.trim().lowercase()
        if (text.isEmpty()) return "Type a command to begin."
        if (text == "help" || text.contains("sahayam") || text.contains("commands"))
            return "Offline command core is active. Try: help, remember <text>."
        if (text.startsWith("remember ") || text.startsWith("gurthupettuko "))
            return "Memory command recognized. Persistent encrypted memory is not enabled yet."
        return "I don't know that offline command yet. Type help."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 48, 28, 28); gravity = Gravity.CENTER_HORIZONTAL }
        val title = TextView(this).apply { text = "Anji Offline Assistant"; textSize = 24f }
        val status = TextView(this).apply { text = "Local prototype • no network permission"; textSize = 14f }
        val input = EditText(this).apply { hint = "Type in English or Telugu transliteration" }
        val output = TextView(this).apply { text = "Ready. Type help."; textSize = 18f; setPadding(0, 24, 0, 24) }
        val send = Button(this).apply { text = "Run offline command"; setOnClickListener { output.text = respond(input.text.toString()) } }
        layout.addView(title); layout.addView(status); layout.addView(input); layout.addView(send); layout.addView(output)
        setContentView(layout)
    }
}
