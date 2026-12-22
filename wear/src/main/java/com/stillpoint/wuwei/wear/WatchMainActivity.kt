package com.stillpoint.wuwei.wear

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class WatchMainActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var promptView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val bg = Color.parseColor("#141413")
        val ink = Color.parseColor("#F0EAE0")
        val muted = Color.parseColor("#A69E92")
        val bronze = Color.parseColor("#CFA063")
        val cardBg = Color.parseColor("#282622")

        val scroll = ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(36, 48, 36, 48)
        }

        val title = TextView(this).apply {
            text = "Oasis 無為"
            setTextColor(ink)
            textSize = 19f
            typeface = Typeface.SERIF
            gravity = Gravity.CENTER
        }

        statusView = TextView(this).apply {
            text = "Watch Haptics Ready"
            setTextColor(bronze)
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 14)
        }

        promptView = TextView(this).apply {
            text = "Listening for phone chimes"
            setTextColor(muted)
            textSize = 12f
            typeface = Typeface.SERIF
            gravity = Gravity.CENTER
            setPadding(12, 0, 12, 20)
        }

        val buttonBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 48f
            setColor(cardBg)
            setStroke(2, bronze)
        }

        val testBtn = Button(this).apply {
            text = "Test Gong"
            isAllCaps = false
            setTextColor(ink)
            textSize = 13f
            background = buttonBg
            setPadding(36, 16, 36, 16)
            setOnClickListener {
                WearHapticService.playWaveform(
                    this@WatchMainActivity,
                    WearHapticService.DEFAULT_TIMINGS,
                    WearHapticService.DEFAULT_AMPLITUDES
                )
            }
        }

        container.addView(title)
        container.addView(statusView)
        container.addView(promptView)
        container.addView(testBtn)
        scroll.addView(container)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        val sp = getSharedPreferences(WearHapticService.PREFS_NAME, Context.MODE_PRIVATE)
        val lastTitle = sp.getString("last_title", null)
        val lastPrompt = sp.getString("last_prompt", null)
        if (!lastTitle.isNullOrBlank()) {
            statusView.text = lastTitle
        }
        if (!lastPrompt.isNullOrBlank()) {
            promptView.text = lastPrompt
        }
    }
}
