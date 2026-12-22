package com.farid.simvoicecall

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager

/** সার্ভিসের অবস্থা — UI পড়ে। */
object ServiceState {
    @Volatile var running = false
    @Volatile var paused = false
    @Volatile var mode = "" // bulk / server
}

/**
 * ব্যাকগ্রাউন্ডে একটার পর একটা কল: bulk কিউ অথবা সার্ভার অর্ডার।
 * foreground service (phoneCall type) + STOP/PAUSE নোটিফিকেশন।
 * উত্তর না পেলে ফলো-আপ ১–২ ঘণ্টা পর (AlarmManager, রিবুটেও টিকে)।
 */
class AutoCallService : Service() {
    private val handler = Handler(android.os.Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var pollThread: HandlerThread? = null
    private var pollHandler: Handler? = null
    @Volatile private var stopped = false
    private var consecutiveFails = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            // sticky restart: নিজে থেকে কল শুরু নয়, ব্যবহারকারী আবার শুরু চাপবেন
            AppLog.add(this, "সার্ভিস রিস্টার্ট হয়েছে — অটো কল শুরু করা হয়নি, অ্যাপ থেকে আবার শুরু চাপুন")
            ServiceState.running = false
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_STOP -> { stopAll(); return START_NOT_STICKY }
            ACTION_PAUSE -> {
                ServiceState.paused = true
                AppLog.add(this, "কিউ বিরতি (চলমান কল শেষ হলে থামবে)")
                updateNotification()
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                ServiceState.paused = false
                consecutiveFails = 0
                AppLog.add(this, "কিউ আবার শুরু")
                updateNotification()
                handler.post { nextStep() }
                return START_NOT_STICKY
            }
            ACTION_START_SERVER -> ServiceState.mode = "server"
            else -> ServiceState.mode = "bulk"
        }
        if (ServiceState.running) {
            handler.post { nextStep() }
            return START_NOT_STICKY
        }
        ServiceState.running = true
        ServiceState.paused = false
        stopped = false
        consecutiveFails = 0
        if (!startForegroundWithNotification()) {
            ServiceState.running = false
            AppLog.add(this, "Foreground service শুরু হয়নি — অটো কল বন্ধ। অ্যাপ খুলে আবার চেষ্টা করুন")
            FollowUpScheduler.notify(this, "অটো কল শুরু হয়নি",
                "Foreground service আটকে গেছে — অ্যাপ খুলে আবার শুরু চাপুন")
            stopSelf()
            return START_NOT_STICKY
        }
        acquireWakeLockIfWanted()
        warnIfNotCharging()
        AppLog.add(this, if (ServiceState.mode == "server")
            "সার্ভার অটো মোড শুরু (অটো-কনফার্ম হবে না, শুধু লোকাল লগ)"
        else "bulk কিউ শুরু")
        handler.post { nextStep() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ServiceState.running = false
        releaseWakeLock()
        pollThread?.quitSafely()
        super.onDestroy()
    }

    private fun stopAll() {
        stopped = true
        ServiceState.running = false
        ServiceState.paused = false
        AppLog.add(this, "কিউ বন্ধ করা হয়েছে")
        if (CallEngine.busy) CallEngine.hangupByUser(this)
        FollowUpScheduler.scheduleNext(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun finishQueue(msg: String) {
        AppLog.add(this, msg)
        ServiceState.running = false
        FollowUpScheduler.scheduleNext(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ------------------------------------------------ মূল লুপ

    private fun nextStep() {
        if (stopped || !ServiceState.running) return
        if (ServiceState.paused) { updateNotification(); return }
        if (CallEngine.busy) return
        val limit = Prefs.getInt(this, Prefs.DAILY_CALL_LIMIT, 0)
        val snap = DailyStats.snapshot(this)
        if (CallPacing.isDailyLimitReached(snap.calls, limit)) {
            FollowUpScheduler.notify(this, "দৈনিক কল সীমা পূর্ণ",
                "আজকে ${snap.calls}টি কল হয়েছে (সীমা $limit)। কিউ থামানো হয়েছে।")
            finishQueue("দৈনিক কল সীমা ($limit) পূর্ণ হওয়ায় কিউ থামানো হয়েছে")
            return
        }
        if (Prefs.getBool(this, Prefs.CALLING_HOURS_GUARD, false) &&
            !FollowUp.isCallingHour(System.currentTimeMillis())) {
            AppLog.add(this, "কলিং-আওয়ার গার্ড: এখন রাত, সকাল ৯টার পর কল হবে। ৫ মিনিট পর আবার দেখছি")
            updateNotification("কলিং-আওয়ার গার্ডে অপেক্ষা")
            handler.postDelayed({ nextStep() }, 5 * 60_000)
            return
        }
        if (ServiceState.mode == "server") pollServerOnce() else nextBulkCall()
    }

    private fun delayThenNext() {
        val delay = CallPacing.pickDelaySec(
            baseSec = Prefs.getInt(this, Prefs.DELAY_SEC, 10),
            randomEnabled = Prefs.getBool(this, Prefs.RANDOM_DELAY_ENABLED, false),
            minSec = Prefs.getInt(this, Prefs.RANDOM_DELAY_MIN, 15),
            maxSec = Prefs.getInt(this, Prefs.RANDOM_DELAY_MAX, 40)
        )
        updateNotification("পরের কল ${delay} সেকেন্ড পর")
        handler.postDelayed({ nextStep() }, delay * 1000L)
    }

    private fun voiceFor(name: String, phone: String, order: ServerOrder?): VoiceSource? {
        val source = Prefs.getString(this, Prefs.VOICE_SOURCE, "TTS")
        if (source == "HYBRID") {
            val rec = Recordings.selected(this)
            if (rec != null) {
                val greetTpl = Prefs.getString(this, Prefs.HYBRID_GREETING, "{greeting} {name}।")
                val greeting = Scripts.render(
                    greetTpl,
                    name = order?.customerName ?: name,
                    number = order?.phone ?: phone,
                    product = order?.product ?: "",
                    total = order?.total
                )
                return VoiceSource.Hybrid(greeting, Recordings.file(this, rec), rec.name)
            }
            AppLog.add(this, "হাইব্রিডের জন্য রেকর্ডিং বাছা নেই, লাইভ TTS দিয়ে চলছে")
        }
        if (source == "REC" || source == "AI") {
            val rec = Recordings.selected(this)
            if (rec != null) return VoiceSource.Rec(Recordings.file(this, rec), rec.name)
            AppLog.add(this, "রেকর্ডিং বাছা নেই, লাইভ TTS দিয়ে চলছে")
        }
        val text = if (order != null) {
            Scripts.orderScript(order.customerName, order.product, order.total)
        } else {
            Scripts.render(
                Prefs.getString(this, Prefs.TEMPLATE, Scripts.DEFAULT_TEMPLATE),
                name = name, number = phone
            )
        }
        return VoiceSource.Tts(text)
    }

    // ------------------------------------------------ bulk

    private fun nextBulkCall() {
        val entries = QueueStore.load(this)
        val now = System.currentTimeMillis()
        val maxRounds = Prefs.getInt(this, Prefs.FOLLOWUP_ROUNDS, 1)
        val followPaused = Prefs.getBool(this, Prefs.FOLLOWUP_PAUSED, false)
        // সময় হয়ে যাওয়া ফলো-আপ আগে, তারপর নতুন নম্বর
        val dueFollowUp = entries.firstOrNull { FollowUp.isDue(it, now, maxRounds, followPaused) }
        val nextPending = entries.firstOrNull { it.status == EntryStatus.PENDING }
        val entry = dueFollowUp ?: nextPending
        if (entry == null) {
            val nextDue = FollowUp.nextDueMs(entries, maxRounds)
            if (nextDue != null && Prefs.getBool(this, Prefs.FOLLOWUP_ENABLED, true)) {
                val mins = ((nextDue - now) / 60000).coerceAtLeast(1)
                finishQueue("এখনকার কিউ শেষ। ফলো-আপ কল ~$mins মিনিট পর — অ্যালার্ম বসানো হয়েছে, নোটিফিকেশন আসবে")
            } else {
                finishQueue("কিউ শেষ — সব নম্বরে কল করা হয়ে গেছে")
            }
            return
        }
        val isFollowUp = entry === dueFollowUp
        if (DncStore.contains(this, entry.phone)) {
            entry.status = EntryStatus.FAILED
            entry.followUpAtMs = 0
            entry.note = "DNC ব্লক লিস্টে আছে — কল বাদ"
            entry.updatedAtMs = now
            QueueStore.save(this)
            AppLog.add(this, "DNC ব্লক লিস্টের কারণে কল বাদ: ${entry.phone}")
            handler.postDelayed({ nextStep() }, 300)
            return
        }
        if (isFollowUp) {
            entry.followUpRoundsDone++
            entry.followUpAtMs = 0
            AppLog.add(this, "ফলো-আপ কল (রাউন্ড ${entry.followUpRoundsDone}): ${entry.name} ${entry.phone}")
        }
        entry.status = EntryStatus.CALLING
        entry.attempts++
        entry.updatedAtMs = now
        QueueStore.save(this)
        updateNotification("কল: ${entry.name} ${entry.phone}")

        val voice = voiceFor(entry.name, entry.phone, null) ?: run {
            entry.status = EntryStatus.FAILED
            entry.note = "ভয়েস পাওয়া যায়নি"
            QueueStore.save(this)
            delayThenNext()
            return
        }
        val started = CallEngine.start(
            this,
            CallSession(
                phone = entry.phone,
                displayName = entry.name.ifBlank { entry.phone },
                voice = voice,
                repeat = Prefs.getInt(this, Prefs.REPEAT, 2),
                boost = Prefs.getBool(this, Prefs.BOOST, false),
                tag = if (isFollowUp) "followup" else "bulk"
            ) { outcome ->
                handler.post { onBulkResult(entry, outcome) }
            }
        )
        if (!started && !CallEngine.busy) {
            // start() নিজেই onResult ডেকেছে (validation/permission) — সেখানে এগোবে
        }
    }

    private fun onBulkResult(entry: QueueEntry, outcome: CallOutcome) {
        val result = outcome.result
        val note = outcome.note
        val now = System.currentTimeMillis()
        entry.updatedAtMs = now
        entry.note = note
        entry.lastCallAtMs = if (outcome.startedAtMs > 0) outcome.startedAtMs else now
        entry.answeredAtMs = outcome.answeredAtMs
        entry.durationSec = outcome.durationSec
        entry.disconnectCause = outcome.disconnectCause
        when (result) {
            CallResult.ANSWERED -> {
                entry.status = EntryStatus.ANSWERED
                entry.followUpAtMs = 0 // উত্তর পেলে শেষ, অটো আবার কল নয়
            }
            CallResult.NO_ANSWER, CallResult.BUSY, CallResult.REJECTED,
            CallResult.FAILED, CallResult.UNKNOWN -> {
                entry.status = when (result) {
                    CallResult.NO_ANSWER -> EntryStatus.NO_ANSWER
                    CallResult.BUSY -> EntryStatus.BUSY
                    CallResult.REJECTED -> EntryStatus.REJECTED
                    CallResult.UNKNOWN -> EntryStatus.UNKNOWN
                    else -> EntryStatus.FAILED
                }
                // UNKNOWN (টাইমার মোড) হলেও ১-২ ঘণ্টা ফলো-আপ schedule হয়
                scheduleFollowUpIfWanted(entry, now)
            }
            CallResult.CANCELLED -> {
                entry.status = EntryStatus.PENDING
                entry.attempts = (entry.attempts - 1).coerceAtLeast(0)
            }
        }
        if (result != CallResult.CANCELLED) {
            DailyStats.record(this, answered = result == CallResult.ANSWERED, durationSec = outcome.durationSec)
        }
        QueueStore.save(this)
        FollowUpScheduler.scheduleNext(this)
        if (result == CallResult.ANSWERED) {
            consecutiveFails = 0
        } else if (result == CallResult.FAILED) {
            consecutiveFails++
            val failLimit = Prefs.getInt(this, Prefs.AUTO_PAUSE_FAIL_LIMIT, 5)
            if (AutoPauseLogic.shouldAutoPause(consecutiveFails, failLimit)) {
                ServiceState.paused = true
                FollowUpScheduler.notify(
                    this,
                    "⚠ কিউ অটো-বিরতি হয়েছে",
                    "টানা ${consecutiveFails}টি কল ব্যর্থ হয়েছে — নেটওয়ার্ক বা SIM পরীক্ষা করে আবার শুরু করুন।"
                )
                AppLog.add(this, "সেফটি গার্ড: টানা ${consecutiveFails}টি কল ব্যর্থ হওয়ায় কিউ অটো-বিরতি হয়েছে")
                updateNotification("অটো-বিরতি (টানা ${consecutiveFails}টি ব্যর্থ)")
                return
            }
        }
        if (result == CallResult.CANCELLED) {
            if (!stopped) updateNotification()
            return
        }
        if (!stopped && ServiceState.running && !ServiceState.paused) delayThenNext()
        else updateNotification()
    }

    private fun scheduleFollowUpIfWanted(entry: QueueEntry, now: Long) {
        if (!Prefs.getBool(this, Prefs.FOLLOWUP_ENABLED, true)) return
        val maxRounds = Prefs.getInt(this, Prefs.FOLLOWUP_ROUNDS, 1)
        if (entry.followUpRoundsDone >= maxRounds) {
            entry.followUpAtMs = 0
            AppLog.add(this, "ফলো-আপ রাউন্ড শেষ: ${entry.phone}")
            return
        }
        val delayMin = Prefs.getInt(this, Prefs.FOLLOWUP_DELAY_MIN, 60).coerceIn(5, 24 * 60)
        var at = now + delayMin * 60_000L
        at = FollowUp.applyCallingHours(
            at, Prefs.getBool(this, Prefs.CALLING_HOURS_GUARD, false))
        entry.followUpAtMs = at
        val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
        AppLog.add(this, "ফলো-আপ নির্ধারিত: ${entry.phone} → ${fmt.format(java.util.Date(at))}")
    }

    // ------------------------------------------------ সার্ভার অটো

    private fun pollServerOnce() {
        val apiKey = SecureStore.apiKey(this)
        if (apiKey.isEmpty()) {
            finishQueue("সার্ভার অটো বন্ধ: API key দেওয়া হয়নি")
            return
        }
        val base = Prefs.getString(this, Prefs.SERVER_URL, ServerClient.DEFAULT_BASE)
        updateNotification("সার্ভার থেকে অর্ডার দেখা হচ্ছে…")
        if (pollThread == null) {
            pollThread = HandlerThread("server-poll").apply { start() }
            pollHandler = Handler(pollThread!!.looper)
        }
        pollHandler?.post {
            try {
                val pending = ServerClient.fetchOrders(base, apiKey, "pending")
                val noResponse = ServerClient.fetchOrders(base, apiKey, "no_response")
                val called = Prefs.calledOrderIds(this)
                val candidate = (pending + noResponse).firstOrNull {
                    it.id !in called && it.attempts < 3 && BdPhone.isValid(it.phone) &&
                        !DncStore.contains(this, it.phone)
                }
                handler.post {
                    if (stopped || !ServiceState.running || ServiceState.paused) return@post
                    if (candidate == null) {
                        AppLog.add(this, "সার্ভারে নতুন অর্ডার নেই, ৬০ সেকেন্ড পর আবার দেখবো")
                        updateNotification("অর্ডারের অপেক্ষায়")
                        handler.postDelayed({ nextStep() }, 60_000)
                    } else {
                        callServerOrder(candidate)
                    }
                }
            } catch (e: Exception) {
                handler.post {
                    AppLog.add(this, "সার্ভার থেকে অর্ডার আনা যায়নি: ${e.message} — ৬০ সেকেন্ড পর আবার")
                    if (!stopped && ServiceState.running) {
                        handler.postDelayed({ nextStep() }, 60_000)
                    }
                }
            }
        }
    }

    private fun callServerOrder(order: ServerOrder) {
        Prefs.markOrderCalled(this, order.id)
        Prefs.putString(this, Prefs.LAST_ORDER_ID, order.id)
        Prefs.putBool(this, Prefs.LAST_ORDER_ANSWERED, false)
        updateNotification("অর্ডার কল: ${order.customerName} ${order.phone}")
        val voice = voiceFor(order.customerName, order.phone, order) ?: return
        CallEngine.start(
            this,
            CallSession(
                phone = order.phone,
                displayName = order.customerName.ifBlank { order.phone },
                voice = voice,
                repeat = Prefs.getInt(this, Prefs.REPEAT, 2),
                boost = Prefs.getBool(this, Prefs.BOOST, false),
                tag = "server"
            ) { outcome ->
                handler.post {
                    val result = outcome.result
                    val note = outcome.note
                    // অটো-কনফার্ম নয় — শুধু লোকাল লগ; কনফার্ম ম্যানুয়াল বাটনে
                    val answered = result == CallResult.ANSWERED
                    if (result != CallResult.CANCELLED) {
                        DailyStats.record(this, answered = answered, durationSec = outcome.durationSec)
                    }
                    Prefs.putBool(this, Prefs.LAST_ORDER_ANSWERED, answered)
                    AppLog.add(this, "অর্ডার #${order.id} কল শেষ: $result ($note)" +
                        if (answered) " — কনফার্ম করতে চাইলে অ্যাপে 'ম্যানুয়াল কনফার্ম' বাটন চাপুন"
                        else " — সার্ভারে অর্ডার যেমন ছিল তেমনই আছে")
                    if (!stopped && ServiceState.running && !ServiceState.paused) delayThenNext()
                }
            }
        )
    }

    // ------------------------------------------------ নোটিফিকেশন/অন্যান্য

    private fun startForegroundWithNotification(): Boolean {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(
            NotificationChannel(CHANNEL, "অটো কল", NotificationManager.IMPORTANCE_LOW)
        )
        val notif = buildNotification("শুরু হচ্ছে…")
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL)
            } else {
                startForeground(NOTIF_ID, notif)
            }
            true
        } catch (e: Exception) {
            AppLog.add(this, "foreground service শুরুতে সমস্যা: ${e.message}")
            try { startForeground(NOTIF_ID, notif); true } catch (e2: Exception) { false }
        }
    }

    private fun updateNotification(text: String? = null) {
        if (!ServiceState.running) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        try { nm.notify(NOTIF_ID, buildNotification(text)) } catch (e: Exception) {}
    }

    private fun buildNotification(text: String?): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        fun actionPending(action: String, code: Int): PendingIntent =
            PendingIntent.getService(
                this, code, Intent(this, AutoCallService::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        val stats = QueueStats.of(QueueStore.load(this))
        val body = text ?: if (ServiceState.mode == "server") {
            "সার্ভার অটো মোড চলছে"
        } else {
            "হয়েছে ${stats.done}/${stats.total} · উত্তর ${stats.answered} · " +
                "উত্তর নেই ${stats.noAnswer} · বাকি ${stats.remaining}" +
                if (ServiceState.paused) " · বিরতি" else ""
        }
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.sym_call_outgoing)
            .setContentTitle("SIM Voice Call — অটো কল")
            .setContentText(body)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "STOP",
                actionPending(ACTION_STOP, 1)).build())
        if (ServiceState.paused) {
            builder.addAction(Notification.Action.Builder(null, "আবার শুরু",
                actionPending(ACTION_RESUME, 2)).build())
        } else {
            builder.addAction(Notification.Action.Builder(null, "বিরতি",
                actionPending(ACTION_PAUSE, 3)).build())
        }
        return builder.build()
    }

    private fun acquireWakeLockIfWanted() {
        val wanted = Prefs.getBool(this, Prefs.WAKE_LOCK, false) ||
            Prefs.getBool(this, Prefs.SCREEN_OFF_AUTO_CALL, false)
        if (!wanted) return
        try {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "simvoicecall:queue")
                ?.apply { setReferenceCounted(false); acquire(12 * 60 * 60 * 1000L) }
            AppLog.add(this, "Wake lock চালু (ফোন জাগিয়ে রাখা হবে)")
        } catch (e: Exception) {}
    }

    private fun releaseWakeLock() {
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (e: Exception) {}
        wakeLock = null
    }

    private fun warnIfNotCharging() {
        try {
            val bm = getSystemService(BatteryManager::class.java)
            val charging = bm?.isCharging == true
            val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (!charging) {
                AppLog.add(this, "সতর্কতা: ফোন চার্জে নেই (ব্যাটারি $level%) — লম্বা কিউতে চার্জার লাগিয়ে রাখুন")
            }
        } catch (e: Exception) {}
    }

    companion object {
        const val ACTION_START_BULK = "com.farid.simvoicecall.START_BULK"
        const val ACTION_START_SERVER = "com.farid.simvoicecall.START_SERVER"
        const val ACTION_PAUSE = "com.farid.simvoicecall.PAUSE"
        const val ACTION_RESUME = "com.farid.simvoicecall.RESUME"
        const val ACTION_STOP = "com.farid.simvoicecall.STOP"
        private const val CHANNEL = "auto_call"
        private const val NOTIF_ID = 1001

        fun start(ctx: Context, serverMode: Boolean) {
            val intent = Intent(ctx, AutoCallService::class.java)
                .setAction(if (serverMode) ACTION_START_SERVER else ACTION_START_BULK)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(intent)
            else ctx.startService(intent)
        }

        fun sendAction(ctx: Context, action: String) {
            try {
                ctx.startService(Intent(ctx, AutoCallService::class.java).setAction(action))
            } catch (e: Exception) {}
        }
    }
}

/**
 * ফলো-আপ অ্যালার্ম: সময়ের ৫ মিনিট আগে নোটিফিকেশন, সময় হলে সার্ভিস শুরু করার
 * চেষ্টা (ব্যাকগ্রাউন্ড থেকে FGS আটকালে নোটিফিকেশনে ট্যাপ করে শুরু)।
 */
object FollowUpScheduler {
    const val ACTION_PRE = "com.farid.simvoicecall.FOLLOWUP_PRE"
    const val ACTION_DUE = "com.farid.simvoicecall.FOLLOWUP_DUE"

    fun scheduleNext(ctx: Context) {
        val entries = QueueStore.load(ctx)
        val maxRounds = Prefs.getInt(ctx, Prefs.FOLLOWUP_ROUNDS, 1)
        val nextDue = FollowUp.nextDueMs(entries, maxRounds)
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        cancel(am, ctx, ACTION_PRE, 11)
        cancel(am, ctx, ACTION_DUE, 12)
        if (nextDue == null) return
        if (!Prefs.getBool(ctx, Prefs.FOLLOWUP_ENABLED, true)) return
        if (Prefs.getBool(ctx, Prefs.FOLLOWUP_PAUSED, false)) return
        val now = System.currentTimeMillis()
        val preAt = nextDue - 5 * 60_000
        if (preAt > now) setAlarm(am, ctx, ACTION_PRE, 11, preAt)
        setAlarm(am, ctx, ACTION_DUE, 12, maxOf(nextDue, now + 5_000))
        AppLog.add(ctx, "ফলো-আপ অ্যালার্ম বসানো হয়েছে")
    }

    private fun pending(ctx: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, code,
            Intent(ctx, FollowUpReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun cancel(am: AlarmManager, ctx: Context, action: String, code: Int) {
        try { am.cancel(pending(ctx, action, code)) } catch (e: Exception) {}
    }

    private fun setAlarm(am: AlarmManager, ctx: Context, action: String, code: Int, atMs: Long) {
        val pi = pending(ctx, action, code)
        try {
            val exactOk = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (exactOk) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
                AppLog.add(ctx, "exact alarm অনুমতি নেই — ফলো-আপ আনুমানিক সময়ে হতে পারে। " +
                    "অ্যাপের সেটিংস অংশ থেকে অনুমতি দিন")
            }
        } catch (e: SecurityException) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi) } catch (e2: Exception) {}
        } catch (e: Exception) {}
    }

    fun notify(ctx: Context, title: String, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel("followup", "ফলো-আপ কল", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = Notification.Builder(ctx, "followup")
            .setSmallIcon(android.R.drawable.sym_call_outgoing)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { nm.notify(3001, notif) } catch (e: Exception) {}
    }
}

class FollowUpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val entries = QueueStore.load(context)
        val maxRounds = Prefs.getInt(context, Prefs.FOLLOWUP_ROUNDS, 1)
        val dueCount = entries.count {
            FollowUp.isDue(it, System.currentTimeMillis(), maxRounds,
                Prefs.getBool(context, Prefs.FOLLOWUP_PAUSED, false))
        }
        when (intent.action) {
            FollowUpScheduler.ACTION_PRE -> {
                FollowUpScheduler.notify(context, "ফলো-আপ কল আসছে",
                    "৫ মিনিট পর উত্তর না-পাওয়া নম্বরে আবার কল হবে")
                AppLog.add(context, "ফলো-আপ ৫ মিনিট পর")
            }
            FollowUpScheduler.ACTION_DUE -> {
                if (dueCount == 0) { FollowUpScheduler.scheduleNext(context); return }
                AppLog.add(context, "ফলো-আপ সময় হয়েছে (${dueCount}টি নম্বর)")
                try {
                    AutoCallService.start(context, serverMode = false)
                } catch (e: Exception) {
                    // ব্যাকগ্রাউন্ড থেকে FGS আটকালে নোটিফিকেশনে ট্যাপ করে শুরু করতে হবে
                    FollowUpScheduler.notify(context, "ফলো-আপ কল শুরু করুন",
                        "${dueCount}টি নম্বরে আবার কল বাকি — ট্যাপ করে অ্যাপ খুলে শুরু চাপুন")
                }
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        FollowUpScheduler.scheduleNext(context)
        val entries = QueueStore.load(context)
        val maxRounds = Prefs.getInt(context, Prefs.FOLLOWUP_ROUNDS, 1)
        val due = entries.count {
            FollowUp.isDue(it, System.currentTimeMillis(), maxRounds,
                Prefs.getBool(context, Prefs.FOLLOWUP_PAUSED, false))
        }
        if (due > 0) {
            FollowUpScheduler.notify(context, "ফলো-আপ কল বাকি",
                "${due}টি নম্বরে আবার কল বাকি — ট্যাপ করে শুরু করুন")
        }
        AppLog.add(context, "ফোন রিস্টার্টের পর ফলো-আপ অ্যালার্ম আবার বসানো হয়েছে")
    }
}
