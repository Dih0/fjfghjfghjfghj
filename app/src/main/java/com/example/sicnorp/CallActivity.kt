package com.example.sicnorp

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class CallActivity : Activity() {

    private lateinit var call: Call
    private lateinit var root: LinearLayout
    private var contactName: String? = null

    private val callback = object : Call.Callback() {
        override fun onStateChanged(c: Call, state: Int) = render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        call = CallHolder.call ?: run { finish(); return }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#262626"))
        }
        setContentView(root)
        contactName = call.details.handle?.schemeSpecificPart?.let { lookupName(this, it) }
        call.registerCallback(callback)
        CallHolder.audioListener = { runOnUiThread { render() } }
        render()
    }

    override fun onDestroy() {
        CallHolder.audioListener = null
        if (::call.isInitialized) call.unregisterCallback(callback)
        super.onDestroy()
    }

    private fun render() {
        if (call.state == Call.STATE_DISCONNECTED) { finish(); return }
        root.removeAllViews()

        val number = call.details.handle?.schemeSpecificPart
        root.addView(label(contactName ?: number ?: "Скрытый номер", 28f, 0, 0, 0, 4))
        if (contactName != null && number != null) root.addView(label(number, 16f, 0, 0, 0, 4))

        val ringing = call.state == Call.STATE_RINGING
        val status = when (call.state) {
            Call.STATE_RINGING -> "Входящий звонок"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Вызов…"
            Call.STATE_ACTIVE -> "Разговор"
            Call.STATE_HOLDING -> "На удержании"
            else -> ""
        }
        root.addView(label(status, 16f, 0, 0, 0, 56))

        if (ringing) {
            root.addView(row(
                circleButton("✖", "Decline", "#E5501A") { call.reject(false, null) },
                circleButton("✔", "Accept", "#1FDB54") { call.answer(VideoProfile.STATE_AUDIO_ONLY) },
                circleButton("↻", "Sicnorp", "#4A1FE0") { sicnorp() }
            ))
        } else {
            val st = CallHolder.service?.callAudioState
            val muted = st?.isMuted == true
            val speaker = st?.route == CallAudioState.ROUTE_SPEAKER
            root.addView(row(
                circleButton(if (muted) "🔇" else "🎤", if (muted) "Без звука" else "Микрофон",
                    if (muted) "#4A1FE0" else "#555555") { CallHolder.service?.setMuted(!muted) },
                circleButton("🔊", "Громкая", if (speaker) "#4A1FE0" else "#555555") {
                    CallHolder.service?.setAudioRoute(
                        if (speaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER
                    )
                }
            ))
            root.addView(label("", 16f, 0, 0, 0, 32))
            root.addView(row(circleButton("✖", "Завершить", "#E5501A") { call.disconnect() }))
        }
    }

    /** Сбросить входящий и сразу перезвонить на тот же номер. */
    private fun sicnorp() {
        val number = call.details.handle?.schemeSpecificPart
        call.reject(false, null)
        if (number.isNullOrBlank()) {
            Toast.makeText(this, "Номер скрыт, перезвонить нельзя", Toast.LENGTH_LONG).show()
            return
        }
        val app = applicationContext
        Handler(Looper.getMainLooper()).postDelayed({ placeCall(app, number) }, 400)
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        views.forEach { addView(it) }
    }

    private fun circleButton(icon: String, text: String, color: String, onClick: () -> Unit): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(10), 0)
        }
        val circle = TextView(this).apply {
            this.text = icon
            textSize = 28f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(color))
            }
            layoutParams = LinearLayout.LayoutParams(dp(80), dp(80))
            setOnClickListener { onClick() }
        }
        col.addView(circle)
        col.addView(label(text, 15f, 0, 8, 0, 0))
        return col
    }

    private fun label(t: String, size: Float, l: Int, tp: Int, r: Int, b: Int) =
        TextView(this).apply {
            text = t
            textSize = size
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(l), dp(tp), dp(r), dp(b))
        }
}
