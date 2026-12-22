package com.farid.simvoicecall

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.telecom.Call
import android.telecom.InCallService

/**
 * ডিফল্ট ডায়ালারের কল সার্ভিস। ইনকামিং + চলমান — দুই ধরনের কলেরই UI দেখানো
 * বাধ্যতামূলক; না হলে ফোনে কল ধরার উপায় থাকবে না।
 */
class SimInCallService : InCallService() {

    /** API 34+ অডিও এন্ডপয়েন্টের তালিকা (স্পিকার বাছতে লাগে)। */
    @Volatile var availableEndpoints: List<android.telecom.CallEndpoint> = emptyList()
        private set

    override fun onAvailableCallEndpointsChanged(
        availableEndpoints: MutableList<android.telecom.CallEndpoint>
    ) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        this.availableEndpoints = availableEndpoints.toList()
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

    private fun showInCallUi(call: Call) {
        val number = call.details?.handle?.schemeSpecificPart ?: "অজানা নম্বর"
        val ringing = call.state == Call.STATE_RINGING
        val intent = Intent(this, InCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // পুরো স্ক্রিনের UI সরাসরি খোলার চেষ্টা (ডিফল্ট ডায়ালার হিসেবে অনুমতি থাকে)
        try { startActivity(intent) } catch (e: Exception) {}

        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "কল", NotificationManager.IMPORTANCE_HIGH)
        )
        val person = Person.Builder().setName(number).setImportant(true).build()
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.sym_call_outgoing)
            .setContentTitle(if (ringing) "ইনকামিং কল" else "কল চলছে")
            .setContentText(number)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(pending)
        if (Build.VERSION.SDK_INT >= 31) {
            val style = if (ringing) {
                Notification.CallStyle.forIncomingCall(person, pending, pending)
            } else {
                Notification.CallStyle.forOngoingCall(person, pending)
            }
            builder.setStyle(style)
        }
        if (ringing) {
            val canFullScreen = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent()
            if (canFullScreen) builder.setFullScreenIntent(pending, true)
        }
        try { nm.notify(NOTIF_ID, builder.build()) } catch (e: Exception) {}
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
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "কল", NotificationManager.IMPORTANCE_HIGH)
        )
        val person = Person.Builder().setName(number).setImportant(true).build()
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.sym_call_outgoing)
            .setContentTitle("Gemini AI · $statusText")
            .setContentText(number)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(pending)
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setStyle(Notification.CallStyle.forOngoingCall(person, pending))
        }
        try { nm.notify(NOTIF_ID, builder.build()) } catch (e: Exception) {}
    }

    companion object {
        private const val CHANNEL = "calls"
        private const val NOTIF_ID = 2001
    }
}
