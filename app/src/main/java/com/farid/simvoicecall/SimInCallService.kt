package com.farid.simvoicecall

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.telecom.Call
import android.telecom.InCallService

/**
 * ডিফল্ট ডায়ালারের কল সার্ভিস। ইনকামিং + চলমান — দুই ধরনের কলেরই UI ও নোটিফিকেশন পরিচালনা করে।
 * ব্যাকগ্রাউন্ড কল মোড চালু থাকলে ফোন আনলক অবস্থায় স্ক্রিন দখল না করে নোটিফিকেশন বার থেকেই কল নিয়ন্ত্রণ করা যায়।
 */
class SimInCallService : InCallService() {

    /** API 34+ অডিও এন্ডপয়েন্টের তালিকা (স্পিকার বাছতে লাগে)। */
    @Volatile var availableEndpoints: List<android.telecom.CallEndpoint> = emptyList()
        private set
    @Volatile var currentEndpoint: android.telecom.CallEndpoint? = null
        private set
    @Suppress("DEPRECATION")
    @Volatile var currentAudioRoute: Int = 0
        private set
    @Volatile var callMuted: Boolean = false
        private set

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val call = CallEngine.currentCall ?: return
            when (intent?.action) {
                ACTION_ANSWER -> {
                    try {
                        call.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY)
                    } catch (_: Exception) {}
                }
                ACTION_HANGUP -> {
                    try {
                        if (call.state == Call.STATE_RINGING) {
                            call.reject(false, null)
                        } else {
                            call.disconnect()
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(ACTION_ANSWER)
            addAction(ACTION_HANGUP)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(actionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(actionReceiver, filter)
        }
    }

    override fun onDestroy() {
        try { unregisterReceiver(actionReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onAvailableCallEndpointsChanged(
        availableEndpoints: MutableList<android.telecom.CallEndpoint>
    ) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        this.availableEndpoints = availableEndpoints.toList()
        CallEngine.onAudioRoutingUpdated(this)
    }

    override fun onCallEndpointChanged(callEndpoint: android.telecom.CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        this.currentEndpoint = callEndpoint
        CallEngine.onAudioRoutingUpdated(this)
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        this.callMuted = isMuted
        if (isMuted && CallEngine.wantsSpeaker()) {
            try { setMuted(false) } catch (_: Exception) {}
        }
        CallEngine.onAudioRoutingUpdated(this)
    }

    @Suppress("DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: android.telecom.CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        if (audioState != null) {
            this.currentAudioRoute = audioState.route
            this.callMuted = audioState.isMuted
            if (audioState.isMuted && CallEngine.wantsSpeaker()) {
                try { setMuted(false) } catch (_: Exception) {}
            }
        }
        CallEngine.onAudioRoutingUpdated(this)
    }

    fun isSpeakerActive(): Boolean {
        if (Build.VERSION.SDK_INT >= 34) {
            val ep = currentEndpoint
            if (ep != null) return ep.endpointType == android.telecom.CallEndpoint.TYPE_SPEAKER
        }
        @Suppress("DEPRECATION")
        return (currentAudioRoute and android.telecom.CallAudioState.ROUTE_SPEAKER) != 0
    }

    fun isWiredRouteActive(): Boolean {
        if (Build.VERSION.SDK_INT >= 34) {
            val ep = currentEndpoint
            if (ep != null) return ep.endpointType == android.telecom.CallEndpoint.TYPE_WIRED_HEADSET
        }
        @Suppress("DEPRECATION")
        return (currentAudioRoute and android.telecom.CallAudioState.ROUTE_WIRED_HEADSET) != 0
    }

    @Suppress("DEPRECATION")
    fun hasWiredEndpoint(): Boolean {
        if (Build.VERSION.SDK_INT >= 34) {
            if (availableEndpoints.any { it.endpointType == android.telecom.CallEndpoint.TYPE_WIRED_HEADSET }) {
                return true
            }
        }
        val mask = callAudioState?.supportedRouteMask ?: 0
        return (mask and android.telecom.CallAudioState.ROUTE_WIRED_HEADSET) != 0
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallEngine.inCallService = this
        CallEngine.attachCall(call)
        showInCallUi(call)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallEngine.detachCall(call)
        getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
        if (CallEngine.currentCall == null) CallEngine.inCallService = null
    }

    private fun actionPendingIntent(action: String, reqCode: Int): PendingIntent {
        val i = Intent(action).setPackage(packageName)
        return PendingIntent.getBroadcast(
            this, reqCode, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showInCallUi(call: Call) {
        val number = call.details?.handle?.schemeSpecificPart ?: "অজানা নম্বর"
        val ringing = call.state == Call.STATE_RINGING
        val intent = Intent(this, InCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val bgMode = Prefs.getBool(this, Prefs.BACKGROUND_CALL_MODE, false)
        val screenOffAuto = Prefs.getBool(this, Prefs.SCREEN_OFF_AUTO_CALL, false)
        val isAutoOutgoing = !ringing && CallEngine.isSessionCall(call)
        val pm = getSystemService(PowerManager::class.java)
        val km = getSystemService(KeyguardManager::class.java)
        val isUnlocked = (pm?.isInteractive == true) && (km?.isKeyguardLocked == false)
        val isVipIncoming = ringing && VipBypassLogic.isVip(number, VipStore.load(this))
        val isEmergency = CallEngine.isEmergency(number)
        val launchFullScreen = BackgroundCallLogic.shouldLaunchFullScreen(
            bgModeEnabled = bgMode,
            isUnlocked = isUnlocked,
            isVipIncoming = isVipIncoming,
            isEmergency = isEmergency,
            screenOffAutoCallEnabled = screenOffAuto,
            isAutoOutgoing = isAutoOutgoing
        )

        if (launchFullScreen) {
            try { startActivity(intent) } catch (_: Exception) {}
        }

        val title = when {
            ringing && !launchFullScreen -> "ইনকামিং কল (ব্যাকগ্রাউন্ড)"
            ringing -> "ইনকামিং কল"
            call.state == Call.STATE_ACTIVE && isAutoOutgoing -> "উত্তর পেয়েছে — সালাম ও ভয়েস চলছে"
            call.state == Call.STATE_ACTIVE -> "কথা চলছে"
            isAutoOutgoing && !isUnlocked && !launchFullScreen -> "অটো কল চলছে (স্ক্রিন বন্ধ)"
            isAutoOutgoing && !launchFullScreen -> "অটো কল চলছে (ব্যাকগ্রাউন্ড)"
            !launchFullScreen -> "কল চলছে (ব্যাকগ্রাউন্ড)"
            else -> "কল চলছে"
        }
        postCallNotification(
            number = number,
            title = title,
            ringing = ringing,
            allowFullScreen = ringing && launchFullScreen,
            onlyAlertOnce = false
        )
    }

    /** কল ধরা (STATE_ACTIVE) বা কল কাটার (STATE_DISCONNECTED) সাথে সাথেই নোটিফিকেশন আপডেট করে। */
    fun onCallStateUpdated(call: Call, state: Int) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (state == Call.STATE_DISCONNECTED) {
            nm.cancel(NOTIF_ID)
            return
        }
        if (state == Call.STATE_ACTIVE) {
            if (IncomingAiAgent.active) return
            val number = call.details?.handle?.schemeSpecificPart ?: "অজানা নম্বর"
            val isAutoOutgoing = CallEngine.isSessionCall(call)
            val title = if (isAutoOutgoing) {
                "উত্তর পেয়েছে — সালাম ও ভয়েস চলছে"
            } else {
                "উত্তর পেয়েছে — কথা চলছে"
            }
            postCallNotification(
                number = number,
                title = title,
                ringing = false,
                allowFullScreen = false,
                onlyAlertOnce = true
            )
        }
    }

    private fun postCallNotification(
        number: String,
        title: String,
        ringing: Boolean,
        allowFullScreen: Boolean,
        onlyAlertOnce: Boolean
    ) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val intent = Intent(this, InCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val answerPending = actionPendingIntent(ACTION_ANSWER, 1)
        val hangupPending = actionPendingIntent(ACTION_HANGUP, 2)

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "কল", NotificationManager.IMPORTANCE_HIGH)
        )
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.sym_call_outgoing)
            .setContentTitle(title)
            .setContentText(number)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(onlyAlertOnce)
            .setContentIntent(pending)
        if (Build.VERSION.SDK_INT >= 31) {
            val person = Person.Builder().setName(number).setImportant(true).build()
            val style = if (ringing) {
                Notification.CallStyle.forIncomingCall(person, hangupPending, answerPending)
            } else {
                Notification.CallStyle.forOngoingCall(person, hangupPending)
            }
            builder.setStyle(style)
        } else {
            if (ringing) {
                builder.addAction(Notification.Action.Builder(null, "ধরুন", answerPending).build())
            }
            builder.addAction(
                Notification.Action.Builder(null, if (ringing) "কাটুন" else "শেষ করুন", hangupPending).build()
            )
        }
        if (allowFullScreen) {
            val canFullScreen = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent()
            if (canFullScreen) builder.setFullScreenIntent(pending, true)
        }
        try { nm.notify(NOTIF_ID, builder.build()) } catch (_: Exception) {}
    }

    /** লক স্ক্রিন ও নোটিফিকেশনে Gemini AI কলের লাইভ অবস্থা দেখায়। */
    fun updateAiNotification(number: String, statusText: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val intent = Intent(this, InCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val hangupPending = actionPendingIntent(ACTION_HANGUP, 2)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "কল", NotificationManager.IMPORTANCE_HIGH)
        )
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.sym_call_outgoing)
            .setContentTitle("Gemini AI · $statusText")
            .setContentText(number)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(pending)
        if (Build.VERSION.SDK_INT >= 31) {
            val person = Person.Builder().setName(number).setImportant(true).build()
            builder.setStyle(Notification.CallStyle.forOngoingCall(person, hangupPending))
        } else {
            builder.addAction(Notification.Action.Builder(null, "শেষ করুন", hangupPending).build())
        }
        try { nm.notify(NOTIF_ID, builder.build()) } catch (_: Exception) {}
    }

    companion object {
        private const val CHANNEL = "calls"
        private const val NOTIF_ID = 2001
        private const val ACTION_ANSWER = "com.farid.simvoicecall.ACTION_CALL_ANSWER"
        private const val ACTION_HANGUP = "com.farid.simvoicecall.ACTION_CALL_HANGUP"
    }
}
