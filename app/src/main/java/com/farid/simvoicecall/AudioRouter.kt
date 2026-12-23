package com.farid.simvoicecall

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import kotlin.math.sqrt

/**
 * USB-C / 3.5mm Audio Loopback কেবল ও ওয়্যার্ড স্প্লিটার শনাক্তকরণ এবং লাইভ মাইক সিগন্যাল টেস্ট।
 */
object AudioRouter {

    enum class HardwareKind { NONE, USB_AUDIO, WIRED_TRRS, WIRED_OUTPUT_ONLY }

    data class WiredHardwareStatus(
        val connected: Boolean,
        val hasWiredMic: Boolean,
        val labelBn: String,
        val kind: HardwareKind
    )

    fun inspectHardware(ctx: Context): WiredHardwareStatus {
        val am = ctx.getSystemService(AudioManager::class.java)
            ?: return WiredHardwareStatus(false, false, "🔈 অডিও সার্ভিস পাওয়া যায়নি", HardwareKind.NONE)
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val inputs = am.getDevices(AudioManager.GET_DEVICES_INPUTS)

        val usbOut = outputs.any {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
        }
        val usbIn = inputs.any {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
        }
        val trrsOut = outputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_LINE_ANALOG
        }
        val trrsIn = inputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_LINE_ANALOG
        }
        val hpOut = outputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_AUX_LINE
        }

        return when {
            usbOut || usbIn -> WiredHardwareStatus(
                connected = true,
                hasWiredMic = usbIn,
                labelBn = if (usbIn) "🎧 USB-C লুপব্যাক / হেডসেট কেবল যুক্ত"
                else "🔊 USB-C অডিও আউটপুট যুক্ত",
                kind = HardwareKind.USB_AUDIO
            )
            trrsOut || trrsIn -> WiredHardwareStatus(
                connected = true,
                hasWiredMic = true,
                labelBn = "🎧 3.5mm লুপব্যাক / TRRS কেবল যুক্ত",
                kind = HardwareKind.WIRED_TRRS
            )
            hpOut -> WiredHardwareStatus(
                connected = true,
                hasWiredMic = false,
                labelBn = "🔊 3.5mm অডিও আউটপুট / মিনি স্পিকার যুক্ত",
                kind = HardwareKind.WIRED_OUTPUT_ONLY
            )
            else -> WiredHardwareStatus(
                connected = false,
                hasWiredMic = false,
                labelBn = "🔈 কেবল যুক্ত নেই — ফোনের স্পিকার ব্যবহৃত হবে",
                kind = HardwareKind.NONE
            )
        }
    }

    fun currentMode(ctx: Context): AudioOutputMode =
        AudioRouteLogic.fromPref(Prefs.getString(ctx, Prefs.AUDIO_OUTPUT_MODE, AudioOutputMode.AUTO.name))

    fun currentTargetRoute(ctx: Context): TargetCallRoute =
        AudioRouteLogic.targetRoute(currentMode(ctx), inspectHardware(ctx).connected)

    fun isWiredLoopbackTarget(ctx: Context): Boolean =
        currentTargetRoute(ctx) == TargetCallRoute.WIRED_LOOPBACK

    fun effectiveCallBoost(ctx: Context, baseBoost: Boolean): Boolean =
        AudioRouteLogic.effectiveBoost(
            route = currentTargetRoute(ctx),
            speakerBoost = baseBoost,
            loopbackBoost = Prefs.getBool(ctx, Prefs.LOOPBACK_BOOST, false)
        )

    fun effectiveLoopbackVolumePct(ctx: Context): Int =
        Prefs.getInt(ctx, Prefs.LOOPBACK_VOLUME_PCT, 80).coerceIn(25, 100)
}

/**
 * কেবল লাগিয়ে টেস্ট ভয়েস বাজানোর সময় মাইকে আসল সিগন্যাল ঢুকছে কিনা তা মাপে।
 */
object LoopbackMicTester {
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    @Volatile private var thread: Thread? = null

    fun isRunning(): Boolean = running

    fun stop() {
        running = false
        thread?.interrupt()
        thread = null
    }

    fun startTest(
        ctx: Context,
        onLevelPct: (Int) -> Unit,
        onFinished: (ok: Boolean, msgBn: String) -> Unit
    ) {
        if (running) return
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onFinished(false, "মাইক অনুমতি (RECORD_AUDIO) প্রয়োজন")
            return
        }
        val appCtx = ctx.applicationContext
        val am = appCtx.getSystemService(AudioManager::class.java)
        val prevVol = try { am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1 } catch (_: Exception) { -1 }
        val hw = AudioRouter.inspectHardware(appCtx)
        val pct = if (hw.connected) AudioRouter.effectiveLoopbackVolumePct(appCtx) else 100
        if (am != null) {
            try {
                val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val targetV = ((maxV * pct + 50) / 100).coerceIn(1, maxV)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetV, 0)
            } catch (_: Exception) {}
        }

        running = true
        var peakPct = 0
        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val t = Thread {
            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    mainHandler.post {
                        running = false
                        restoreVol(am, prevVol)
                        onFinished(false, "মাইক চালু করা যায়নি")
                    }
                    return@Thread
                }
                recorder.startRecording()
                val buf = ShortArray(minBuf / 2)
                val endAt = System.currentTimeMillis() + 4_500L
                while (running && System.currentTimeMillis() < endAt) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val v = buf[i].toDouble()
                            sumSq += v * v
                        }
                        val rms = sqrt(sumSq / read)
                        val levelPct = ((rms / 14_000.0) * 100.0).toInt().coerceIn(0, 100)
                        if (levelPct > peakPct) peakPct = levelPct
                        mainHandler.post { onLevelPct(levelPct) }
                    }
                }
            } catch (_: SecurityException) {
                mainHandler.post {
                    running = false
                    restoreVol(am, prevVol)
                    onFinished(false, "মাইক অনুমতি (RECORD_AUDIO) নেই")
                }
                return@Thread
            } catch (_: Exception) {
            } finally {
                try { recorder?.stop() } catch (_: Exception) {}
                try { recorder?.release() } catch (_: Exception) {}
                running = false
                restoreVol(am, prevVol)
            }
            val (ok, msg) = AudioRouteLogic.evaluateLoopbackTestPeak(peakPct)
            mainHandler.post {
                onLevelPct(0)
                onFinished(ok, msg)
            }
        }
        thread = t
        t.start()

        val testBoost = if (hw.connected) {
            Prefs.getBool(appCtx, Prefs.LOOPBACK_BOOST, false)
        } else {
            Prefs.getBool(appCtx, Prefs.BOOST, true)
        }
        VoicePlayer.playPreview(
            appCtx,
            VoiceSource.Tts("আসসালামু আলাইকুম। লুপব্যাক কেবল টেস্ট চলছে।"),
            testBoost,
            done = {
                mainHandler.postDelayed({
                    if (running) running = false
                }, 400L)
            },
            error = { err ->
                running = false
                mainHandler.post { onFinished(false, err) }
            }
        )
    }

    private fun restoreVol(am: AudioManager?, prevVol: Int) {
        if (am != null && prevVol >= 0) {
            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, prevVol, 0) } catch (_: Exception) {}
        }
    }
}
