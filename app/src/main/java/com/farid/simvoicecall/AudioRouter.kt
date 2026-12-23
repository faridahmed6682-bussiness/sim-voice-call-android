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
            loopbackBoost = Prefs.getBool(ctx, Prefs.LOOPBACK_BOOST, true)
        )

    fun effectiveLoopbackVolumePct(ctx: Context): Int =
        Prefs.getInt(ctx, Prefs.LOOPBACK_VOLUME_PCT, 95).coerceIn(25, 100)

    fun effectiveLoopbackBoostDb(ctx: Context): Int =
        AudioRouteLogic.clampLoopbackBoostDb(Prefs.getInt(ctx, Prefs.LOOPBACK_BOOST_DB, 11))

    fun isLoopbackLimiterEnabled(ctx: Context): Boolean =
        Prefs.getBool(ctx, Prefs.LOOPBACK_LIMITER, false)

    fun useAccessibilityStreamForLoopback(ctx: Context): Boolean =
        isWiredLoopbackTarget(ctx) && Prefs.getBool(ctx, Prefs.LOOPBACK_ACCESSIBILITY_STREAM, false)

    fun lastTestWavFile(ctx: Context): java.io.File =
        java.io.File(ctx.cacheDir, "loopback_test.wav")
}

/**
 * কেবল লাগিয়ে টেস্ট ভয়েস বাজানোর সময় মাইকে আসল সিগন্যাল ঢুকছে কিনা তা মাপে এবং
 * নিজের ফোনেই শুনে যাচাই করার জন্য সেই মাইক অডিও WAV হিসেবে সংরক্ষণ করে।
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
        if (!VoicePlayer.callPlaying) {
            try { VoicePlayer.stop() } catch (_: Exception) {}
        }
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
        val useAcc = AudioRouter.useAccessibilityStreamForLoopback(appCtx)
        val prevAccVol = if (useAcc) {
            try { am?.getStreamVolume(AudioManager.STREAM_ACCESSIBILITY) ?: -1 } catch (_: Exception) { -1 }
        } else -1
        val hw = AudioRouter.inspectHardware(appCtx)
        val pct = if (hw.connected) AudioRouter.effectiveLoopbackVolumePct(appCtx) else 100
        if (am != null) {
            try {
                val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val targetV = ((maxV * pct + 50) / 100).coerceIn(1, maxV)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetV, 0)
            } catch (_: Exception) {}
            if (useAcc) {
                try {
                    val maxAcc = am.getStreamMaxVolume(AudioManager.STREAM_ACCESSIBILITY)
                    val targetAcc = ((maxAcc * pct + 50) / 100).coerceIn(1, maxAcc)
                    am.setStreamVolume(AudioManager.STREAM_ACCESSIBILITY, targetAcc, 0)
                } catch (_: Exception) {}
            }
        }

        running = true
        val callbackSent = java.util.concurrent.atomic.AtomicBoolean(false)
        fun finishOnce(ok: Boolean, msg: String) {
            if (callbackSent.compareAndSet(false, true)) {
                mainHandler.post {
                    onLevelPct(0)
                    onFinished(ok, msg)
                }
            }
        }
        var peakPct = 0
        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)
        val wavFile = AudioRouter.lastTestWavFile(appCtx)
        try { if (wavFile.exists()) wavFile.delete() } catch (_: Exception) {}

        val t = Thread {
            var recorder: AudioRecord? = null
            val pcmOut = java.io.ByteArrayOutputStream()
            val maxPcmBytes = sampleRate * 2 * 5
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    running = false
                    restoreVol(am, prevVol, prevAccVol)
                    finishOnce(false, "মাইক চালু করা যায়নি")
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
                            val sample = buf[i].toInt()
                            val v = sample.toDouble()
                            sumSq += v * v
                            if (pcmOut.size() + 2 <= maxPcmBytes) {
                                pcmOut.write(sample and 0xFF)
                                pcmOut.write((sample shr 8) and 0xFF)
                            }
                        }
                        val rms = sqrt(sumSq / read)
                        val levelPct = ((rms / 14_000.0) * 100.0).toInt().coerceIn(0, 100)
                        if (levelPct > peakPct) peakPct = levelPct
                        mainHandler.post { if (running) onLevelPct(levelPct) }
                    }
                }
            } catch (_: SecurityException) {
                running = false
                restoreVol(am, prevVol, prevAccVol)
                finishOnce(false, "মাইক অনুমতি (RECORD_AUDIO) নেই")
                return@Thread
            } catch (_: Exception) {
            } finally {
                try { recorder?.stop() } catch (_: Exception) {}
                try { recorder?.release() } catch (_: Exception) {}
                running = false
                restoreVol(am, prevVol, prevAccVol)
            }
            val pcmBytes = pcmOut.toByteArray()
            if (pcmBytes.isNotEmpty()) {
                try { writePcm16MonoWav(pcmBytes, sampleRate, wavFile) } catch (_: Exception) {}
            }
            val (ok, msg) = AudioRouteLogic.evaluateLoopbackTestPeak(peakPct)
            finishOnce(ok, msg)
        }
        thread = t
        t.start()

        val testBoost = AudioRouter.effectiveCallBoost(
            appCtx,
            Prefs.getBool(appCtx, Prefs.BOOST, true)
        )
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
                finishOnce(false, err)
            }
        )
    }

    private fun writePcm16MonoWav(pcm: ByteArray, sampleRate: Int, outFile: java.io.File) {
        val dataSize = pcm.size
        val totalDataLen = dataSize + 36
        val byteRate = sampleRate * 2
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        writeIntLE(header, 4, totalDataLen)
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        writeIntLE(header, 16, 16)
        writeShortLE(header, 20, 1)
        writeShortLE(header, 22, 1)
        writeIntLE(header, 24, sampleRate)
        writeIntLE(header, 28, byteRate)
        writeShortLE(header, 32, 2)
        writeShortLE(header, 34, 16)
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        writeIntLE(header, 40, dataSize)
        java.io.FileOutputStream(outFile).use { fos ->
            fos.write(header)
            fos.write(pcm)
        }
    }

    private fun writeIntLE(buf: ByteArray, offset: Int, v: Int) {
        buf[offset] = (v and 0xFF).toByte()
        buf[offset + 1] = ((v shr 8) and 0xFF).toByte()
        buf[offset + 2] = ((v shr 16) and 0xFF).toByte()
        buf[offset + 3] = ((v shr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(buf: ByteArray, offset: Int, v: Int) {
        buf[offset] = (v and 0xFF).toByte()
        buf[offset + 1] = ((v shr 8) and 0xFF).toByte()
    }

    private fun restoreVol(am: AudioManager?, prevVol: Int, prevAccVol: Int) {
        if (am != null && prevVol >= 0) {
            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, prevVol, 0) } catch (_: Exception) {}
        }
        if (am != null && prevAccVol >= 0) {
            try { am.setStreamVolume(AudioManager.STREAM_ACCESSIBILITY, prevAccVol, 0) } catch (_: Exception) {}
        }
    }
}
