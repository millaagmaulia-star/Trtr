package com.example.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.example.AudioEngine
import com.example.MainActivity

class FloatingMixerService : Service() {
    private var windowManager: WindowManager? = null
    private var floatingView: View? = null
    private var isMicMuted = false
    private var isAutoDucking = true

    companion object {
        fun startService(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                return
            }
            val intent = Intent(context, FloatingMixerService::class.java)
            context.startService(intent)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, FloatingMixerService::class.java)
            context.stopService(intent)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        setupFloatingView()
    }

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    private fun setupFloatingView() {
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 30
            y = 150
        }

        // Programmatic Dark Studio UI for lightweight floating overlay
        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xF0121418.toInt()) // Obsidian matte
            setPadding(28, 24, 28, 24)
            elevation = 16f
        }

        // Header with Drag Handle & Expand Button
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(this).apply {
            text = "⚡ rsDAWroid FLOAT"
            setTextColor(0xFF00E5FF.toInt()) // Cyan accent
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val expandBtn = Button(this).apply {
            text = "⤢ FULL"
            textSize = 11f
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF222630.toInt())
            setOnClickListener {
                val intent = Intent(this@FloatingMixerService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                startActivity(intent)
                stopSelf()
            }
        }

        val closeBtn = Button(this).apply {
            text = "✕"
            textSize = 12f
            setTextColor(0xFFFF3B30.toInt())
            setBackgroundColor(0xFF1E2026.toInt())
            setOnClickListener { stopSelf() }
        }

        header.addView(title)
        header.addView(expandBtn)
        header.addView(closeBtn)
        rootLayout.addView(header)

        // Mic Mute Quick Toggle & Auto Ducking Toggle
        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 16, 0, 16)
        }

        val muteBtn = Button(this).apply {
            text = "🎤 MIC ON"
            textSize = 11f
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF2A5030.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                isMicMuted = !isMicMuted
                AudioEngine.setVocalMute(isMicMuted)
                if (isMicMuted) {
                    text = "🎤 MUTED"
                    setBackgroundColor(0xFF6B2020.toInt())
                } else {
                    text = "🎤 MIC ON"
                    setBackgroundColor(0xFF2A5030.toInt())
                }
            }
        }

        val duckBtn = Button(this).apply {
            text = "🦆 DUCK: ON"
            textSize = 11f
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF006B78.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                isAutoDucking = !isAutoDucking
                AudioEngine.configureAutoDucking(isAutoDucking, -32f, -6f)
                text = if (isAutoDucking) "🦆 DUCK: ON" else "🦆 DUCK: OFF"
                setBackgroundColor(if (isAutoDucking) 0xFF006B78.toInt() else 0xFF353942.toInt())
            }
        }

        buttonRow.addView(muteBtn)
        buttonRow.addView(duckBtn)
        rootLayout.addView(buttonRow)

        // 4 Instant Vocal Presets
        val presetsLabel = TextView(this).apply {
            text = "VOCAL PRESETS"
            textSize = 10f
            setTextColor(0xFFF5A623.toInt()) // Gold accent
        }
        rootLayout.addView(presetsLabel)

        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 16)
        }

        val presets = listOf(
            "Studio" to { applyPresetStudio() },
            "Concert" to { applyPresetConcert() },
            "Radio" to { applyPresetRadio() },
            "Warm" to { applyPresetWarm() }
        )

        for ((name, action) in presets) {
            val btn = Button(this).apply {
                text = name
                textSize = 10f
                setTextColor(0xFFF5A623.toInt())
                setBackgroundColor(0xFF222630.toInt())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { action() }
            }
            presetRow.addView(btn)
        }
        rootLayout.addView(presetRow)

        // Vocal Volume Slider
        val vocalLabel = TextView(this).apply {
            text = "Vocal Bus Fader"
            textSize = 11f
            setTextColor(0xFFF5A623.toInt())
        }
        val vocalBar = SeekBar(this).apply {
            max = 100
            progress = 85
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(b: SeekBar?, p: Int, fromUser: Boolean) {
                    AudioEngine.setVocalGain(p / 100f * 1.2f)
                }
                override fun onStartTrackingTouch(b: SeekBar?) {}
                override fun onStopTrackingTouch(b: SeekBar?) {}
            })
        }
        rootLayout.addView(vocalLabel)
        rootLayout.addView(vocalBar)

        // Music Volume Slider
        val musicLabel = TextView(this).apply {
            text = "Music Bus Fader"
            textSize = 11f
            setTextColor(0xFF00E5FF.toInt())
        }
        val musicBar = SeekBar(this).apply {
            max = 100
            progress = 80
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(b: SeekBar?, p: Int, fromUser: Boolean) {
                    AudioEngine.setMusicGain(p / 100f * 1.2f)
                }
                override fun onStartTrackingTouch(b: SeekBar?) {}
                override fun onStopTrackingTouch(b: SeekBar?) {}
            })
        }
        rootLayout.addView(musicLabel)
        rootLayout.addView(musicBar)

        // Touch Dragging Logic
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        rootLayout.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager?.updateViewLayout(rootLayout, params)
                    true
                }
                else -> false
            }
        }

        floatingView = rootLayout
        windowManager?.addView(floatingView, params)
    }

    private fun applyPresetStudio() {
        AudioEngine.configureNoiseGate(true, -45f)
        AudioEngine.configureVocalEq(1.0f, 1.5f, 2.0f)
        AudioEngine.configureVocalCompressor(true, -20f, 3.0f, 2.0f)
        AudioEngine.configureVocalReverb(true, 0.65f, 0.30f, 0.30f, 1.0f, 1.2f, true)
    }

    private fun applyPresetConcert() {
        AudioEngine.configureNoiseGate(true, -40f)
        AudioEngine.configureVocalEq(0.5f, 2.0f, 3.0f)
        AudioEngine.configureVocalCompressor(true, -18f, 2.5f, 2.5f)
        AudioEngine.configureVocalReverb(true, 0.88f, 0.20f, 0.60f, 0.9f, 1.8f, true)
    }

    private fun applyPresetRadio() {
        AudioEngine.configureNoiseGate(true, -38f)
        AudioEngine.configureVocalEq(2.5f, 1.0f, 4.0f)
        AudioEngine.configureVocalCompressor(true, -16f, 4.0f, 4.0f)
        AudioEngine.configureVocalReverb(true, 0.40f, 0.50f, 0.15f, 1.0f, 0.8f, true)
    }

    private fun applyPresetWarm() {
        AudioEngine.configureNoiseGate(true, -48f)
        AudioEngine.configureVocalEq(3.0f, -0.5f, 1.0f)
        AudioEngine.configureVocalCompressor(true, -22f, 2.0f, 1.5f)
        AudioEngine.configureVocalReverb(true, 0.70f, 0.40f, 0.35f, 1.0f, 1.3f, true)
    }

    override fun onDestroy() {
        floatingView?.let { windowManager?.removeView(it) }
        floatingView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
