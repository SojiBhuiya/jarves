package com.sojibhuiya.jarves.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread

/**
 * 0.0.118: consented playback-audio capture. The reel plays in Sojeeb's own
 * Facebook app (already logged in there; Jarves never logs in). With his
 * MediaProjection consent, Jarves records only the playback audio for up to
 * a bounded time (22s to identify, up to ~90s when he asks
 * for the whole thing) and hands the WAV bytes back for Gemini transcription.
 * Some apps opt out of playback capture; then the recording is silent and
 * the caller says so honestly and offers the share-the-video route.
 */
class ReelAudioCaptureService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_DATA)
        }
        startForegroundWithNotification()
        if (data == null || Build.VERSION.SDK_INT < 29) {
            finish(null)
            return START_NOT_STICKY
        }
        val recordMs = (intent?.getLongExtra(EXTRA_RECORD_MS, RECORD_MS) ?: RECORD_MS)
            .coerceIn(5_000L, MAX_RECORD_MS)
        thread(name = "reel-audio-capture") {
            val wav = runCatching { record(resultCode, data, recordMs) }.getOrNull()
            finish(wav)
        }
        return START_NOT_STICKY
    }

    private fun record(resultCode: Int, data: Intent, recordMs: Long): ByteArray? {
        val manager = getSystemService(MediaProjectionManager::class.java)
        val projection: MediaProjection = manager.getMediaProjection(resultCode, data)
        val sampleRate = 16_000
        val config = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val recorder = AudioRecord.Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minBuffer, sampleRate * 2))
            .setAudioPlaybackCaptureConfig(config)
            .build()
        val pcm = ByteArrayOutputStream()
        val chunk = ByteArray(4096)
        val deadline = System.currentTimeMillis() + recordMs
        var peak = 0
        try {
            recorder.startRecording()
            while (System.currentTimeMillis() < deadline) {
                val read = recorder.read(chunk, 0, chunk.size)
                if (read > 0) {
                    pcm.write(chunk, 0, read)
                    var i = 0
                    while (i + 1 < read) {
                        val sample = (chunk[i].toInt() and 0xFF) or (chunk[i + 1].toInt() shl 8)
                        val abs = kotlin.math.abs(sample.toShort().toInt())
                        if (abs > peak) peak = abs
                        i += 2
                    }
                }
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
            runCatching { projection.stop() }
        }
        // Silent capture (app opted out) is reported as no audio, not sent on.
        if (peak < 200 || pcm.size() < sampleRate) return null
        return wavBytes(pcm.toByteArray(), sampleRate)
    }

    private fun wavBytes(pcm: ByteArray, sampleRate: Int): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeIntLE(v: Int) { for (i in 0..3) out.write((v shr (8 * i)) and 0xFF) }
        fun writeShortLE(v: Int) { for (i in 0..1) out.write((v shr (8 * i)) and 0xFF) }
        out.write("RIFF".toByteArray()); writeIntLE(36 + pcm.size)
        out.write("WAVE".toByteArray()); out.write("fmt ".toByteArray())
        writeIntLE(16); writeShortLE(1); writeShortLE(1)
        writeIntLE(sampleRate); writeIntLE(sampleRate * 2)
        writeShortLE(2); writeShortLE(16)
        out.write("data".toByteArray()); writeIntLE(pcm.size)
        out.write(pcm)
        return out.toByteArray()
    }

    private fun startForegroundWithNotification() {
        val channelId = "reel_audio_capture"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(channelId, "Reel audio", NotificationManager.IMPORTANCE_LOW)
        )
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Jarves reel-এর শব্দ শুনছে")
            .setContentText("Facebook app-এ reel-টা চলতে দাও, আমি শুনে বলছি।")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(4711, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(4711, notification)
        }
    }

    private fun finish(wav: ByteArray?) {
        val callback = onResult
        onResult = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        callback?.invoke(wav)
    }

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"
        const val RECORD_MS = 22_000L
        const val MAX_RECORD_MS = 90_000L
        const val EXTRA_RECORD_MS = "record_ms"
        @Volatile var onResult: ((ByteArray?) -> Unit)? = null

        fun start(
            context: Context, resultCode: Int, data: Intent,
            recordMs: Long = RECORD_MS, callback: (ByteArray?) -> Unit
        ) {
            onResult = callback
            val intent = Intent(context, ReelAudioCaptureService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RECORD_MS, recordMs)
                .putExtra(EXTRA_DATA, data)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
            else context.startService(intent)
        }
    }
}
