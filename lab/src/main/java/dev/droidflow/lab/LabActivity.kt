package dev.droidflow.lab

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.*
import android.widget.*

class LabActivity : Activity() {
    private fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()
    private lateinit var column: LinearLayout
    private fun title(label: String, size: Float = 18f) = TextView(this).apply {
        text = label
        textSize = size
        setTextColor(Color.BLACK)
        setPadding(0,dp(10),0,dp(14))
        column.addView(this)
    }
    private fun button(label: String, run: () -> Unit) {
        column.addView(Button(this).apply {
            text = label
            isAllCaps = false
            minHeight = dp(60)
            setOnClickListener { run() }
        })
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24),dp(20),dp(24),dp(80))
        }
        val scroll = ScrollView(this)
        scroll.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }
        scroll.addView(column)
        setContentView(scroll)
        home()
    }
    private fun home() {
        column.removeAllViews()
        title("Flow Lab",36f)
        title("Device control practice")
        val status = title("Waiting to start")
        button("Start") { status.setText(R.string.started) }
        column.addView(EditText(this).apply {
            hint = "Name"
            contentDescription = "Name"
            isSingleLine = true
            minHeight = dp(56)
        }.also { field -> field.id = android.R.id.edit })
        button("Preview") {
            val name = findViewById<EditText>(android.R.id.edit).text
            status.text = if (name.isBlank()) "Name required" else "Hello, $name"
        }
        button("Dialog") {
            AlertDialog.Builder(this).setTitle("Practice dialog")
                .setPositiveButton("Continue") { _,_ -> status.setText(R.string.closed) }.show()
        }
        button("Delete") { status.setText(R.string.confirmed) }
        button("Next page") {
            column.removeAllViews()
            title("Second page",32f)
            button("Return") { home() }
        }
        repeat(40) { title("List item ${it+1}") }
    }
}
