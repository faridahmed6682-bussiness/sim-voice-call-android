package com.farid.simvoicecall

import android.app.Activity
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.VideoProfile
import android.view.Gravity
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView

/** চলমান/ইনকামিং কলের স্ক্রিন: নম্বর, অবস্থা, ধরুন/কাটুন/স্পিকার। */
class InCallActivity : Activity() {
    private lateinit var numberText: TextView
    private lateinit var stateText: TextView
    private lateinit var answerBtn: Button
    private lateinit var speakerBtn: Button
    private val handler = Handler(Looper.getMainLooper())
    private var speakerOn = true
    private val listener: () -> Unit = { handler.post { refresh() } }
    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 96, 48, 48)
            setBackgroundColor(Color.parseColor("#14532D"))
        }
        numberText = TextView(this).apply {
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        stateText = TextView(this).apply {
            textSize = 18f
            setTextColor(Color.parseColor("#BBF7D0"))
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 48)
        }
        answerBtn = bigButton("কল ধরুন", "#22C55E") {
            CallEngine.currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
        }
        val endBtn = bigButton("কল কাটুন", "#DC2626") {
            val call = CallEngine.currentCall
            when {
                call != null && call.state == Call.STATE_RINGING ->
                    try { call.reject(false, null) } catch (e: Exception) { call.disconnect() }
                CallEngine.isSessionCall(call) -> CallEngine.hangupByUser(this)
                else -> call?.disconnect()
            }
        }
        speakerBtn = bigButton("স্পিকার: চালু", "#334155") {
            speakerOn = !speakerOn
            CallEngine.setSpeaker(this, speakerOn)
            refresh()
        }
        root.addView(numberText)
        root.addView(stateText)
        root.addView(answerBtn)
        root.addView(endBtn)
        root.addView(speakerBtn)
        // DTMF কীপ্যাড (IVR-এ 1/2 চাপতে, জরুরি/ব্যাংক কলেও লাগে)
        val pad = GridLayout(this).apply { columnCount = 3 }
        for (key in listOf("1","2","3","4","5","6","7","8","9","*","0","#")) {
            val b = Button(this).apply {
                text = key
                textSize = 20f
                setOnClickListener {
                    val call = CallEngine.currentCall
                    if (call != null && call.state == Call.STATE_ACTIVE) {
                        try {
                            call.playDtmfTone(key[0])
                            handler.postDelayed({ try { call.stopDtmfTone() } catch (e: Exception) {} }, 200)
                        } catch (e: Exception) {}
                        stateText.text = "চাপা হয়েছে: $key"
                    }
                }
            }
            pad.addView(b, GridLayout.LayoutParams().apply {
                width = 0
                height = 130
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(8, 8, 8, 8)
            })
        }
        root.addView(pad)
        setContentView(root)
    }

    private fun bigButton(text: String, color: String, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 20f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor(color))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 160
            )
            lp.setMargins(0, 16, 0, 16)
            layoutParams = lp
            setOnClickListener { onClick() }
        }

    override fun onResume() {
        super.onResume()
        CallEngine.addListener(listener)
        handler.post(ticker)
        refresh()
    }

    override fun onPause() {
        super.onPause()
        CallEngine.removeListener(listener)
        handler.removeCallbacks(ticker)
    }

    private fun refresh() {
        val call = CallEngine.currentCall
        if (call == null) {
            numberText.text = "কল শেষ"
            stateText.text = ""
            answerBtn.visibility = android.view.View.GONE
            handler.postDelayed({ if (!isFinishing) finish() }, 800)
            return
        }
        numberText.text = call.details?.handle?.schemeSpecificPart ?: "অজানা নম্বর"
        val stateBn = when (call.state) {
            Call.STATE_RINGING -> "কল আসছে…"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "কল যাচ্ছে…"
            Call.STATE_ACTIVE -> "কথা চলছে" +
                if (CallEngine.busy) " — ${CallEngine.statusText}" else ""
            Call.STATE_HOLDING -> "হোল্ডে আছে"
            Call.STATE_DISCONNECTED -> "কল শেষ"
            else -> "অবস্থা: ${call.state}"
        }
        stateText.text = stateBn
        answerBtn.visibility =
            if (call.state == Call.STATE_RINGING) android.view.View.VISIBLE
            else android.view.View.GONE
        val am = getSystemService(AudioManager::class.java)
        @Suppress("DEPRECATION")
        val spk = speakerOn || (am?.isSpeakerphoneOn == true)
        speakerBtn.text = if (spk) "স্পিকার: চালু" else "স্পিকার: বন্ধ"
        if (call.state == Call.STATE_DISCONNECTED) {
            handler.postDelayed({ if (!isFinishing) finish() }, 800)
        }
    }
}
