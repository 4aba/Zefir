// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.voice

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import helium314.keyboard.latin.utils.Log
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.sqrt

/**
 * One dictation. The sound goes from the microphone to the recognizer through memory and is forgotten after that.
 * The methods of the [listener] are called on the main thread.
 */
internal class VoiceSession(
    private val context: Context, private val model: VoiceModel, private val language: String, private val listener: Listener
) {
    interface Listener {
        fun onReady()
        /** from 0 to 1 */
        fun onLevel(level: Float)
        fun onEvents(events: String)
        /** The last call, [error] is null if everything went well. */
        fun onEnd(error: String?)
    }

    private val sound = LinkedBlockingQueue<FloatArray>()
    @Volatile private var recording = false
    @Volatile private var cancelled = false

    /** Needs the microphone permission. @return false if the microphone is not available */
    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val minSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minSize <= 0) return false
        val record = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minSize, SAMPLE_RATE)) // half a second
        } catch (e: RuntimeException) {
            Log.w(TAG, "no microphone", e)
            return false
        }
        val started = record.state == AudioRecord.STATE_INITIALIZED && try {
            record.startRecording()
            record.recordingState == AudioRecord.RECORDSTATE_RECORDING
        } catch (e: IllegalStateException) {
            Log.w(TAG, "can't record", e)
            false
        }
        if (!started) {
            record.release()
            return false
        }
        recording = true
        // recording starts before the model is ready, so the first words are not lost
        Thread({ record(record) }, "voice-record").start()
        worker.removeCallbacks(freeModel)
        worker.post(::recognize)
        return true
    }

    /** No more sound, but what was said is still written. */
    fun stop() {
        recording = false
    }

    /** Nothing is written any more, the listener isn't called. */
    fun cancel() {
        cancelled = true
        recording = false
    }

    private fun record(record: AudioRecord) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val buffer = ShortArray(CHUNK)
        try {
            while (recording && sound.size < MAX_QUEUE) {
                val count = record.read(buffer, 0, buffer.size)
                if (count < 0) break
                if (count == 0) continue
                val samples = FloatArray(count) { buffer[it] / 32768f }
                sound.put(samples)
                val level = levelOf(samples)
                notify { listener.onLevel(level) }
            }
        } finally {
            recording = false
            try {
                record.stop()
            } catch (e: IllegalStateException) {
                Log.w(TAG, "can't stop recording", e)
            }
            record.release()
            sound.put(END)
        }
    }

    private fun recognize() {
        var error: String? = null
        try {
            if (!cancelled) recognizeOrThrow()
        } catch (e: IOException) {
            Log.w(TAG, "can't recognize", e)
            error = e.message ?: e.toString()
        }
        recording = false
        worker.removeCallbacks(freeModel)
        worker.postDelayed(freeModel, KEEP_MODEL_MS)
        notify { listener.onEnd(error) }
    }

    private fun recognizeOrThrow() {
        val models = loadModel(context, model)
        val session = VoiceNative.start(models, language, isSlowDevice(context))
        try {
            notify { listener.onReady() }
            var silence = 0
            var lastEvents = ""
            while (true) {
                val samples = sound.take()
                if (cancelled) return
                if (samples === END) break
                val events = VoiceNative.push(session, samples, samples.size)?.decodeToString().orEmpty()
                if (hasText(events) && events != lastEvents) {
                    lastEvents = events
                    silence = 0
                    notify { listener.onEvents(events) }
                } else {
                    if (events.contains("\"type\"")) notify { listener.onEvents(events) }
                    silence += samples.size
                    if (silence > MAX_SILENCE_SECONDS * SAMPLE_RATE) recording = false
                }
            }
            val events = VoiceNative.finish(session)?.decodeToString().orEmpty()
            if (events.isNotEmpty()) notify { listener.onEvents(events) }
        } finally {
            VoiceNative.end(session)
        }
    }

    private fun notify(action: () -> Unit) {
        mainThread.post { if (!cancelled) action() }
    }

    internal companion object {
        private const val TAG = "VoiceSession"
        const val SAMPLE_RATE = 16000
        private const val CHUNK = SAMPLE_RATE / 10
        private const val MAX_QUEUE = 1200 // two minutes, reached only if the device can't keep up
        private const val MAX_SILENCE_SECONDS = 10
        private const val KEEP_MODEL_MS = 2 * 60 * 1000L
        private val END = FloatArray(0)

        private val mainThread = Handler(Looper.getMainLooper())
        private val worker by lazy {
            Handler(HandlerThread("voice-recognize", Process.THREAD_PRIORITY_URGENT_DISPLAY).apply { start() }.looper)
        }

        // the loaded model is only used on the worker thread
        private var loadedId: String? = null
        private var loaded = 0L
        private val freeModel = Runnable { freeModel() }

        private fun freeModel() {
            if (loaded != 0L) VoiceNative.free(loaded)
            loaded = 0L
            loadedId = null
        }

        private fun loadModel(context: Context, model: VoiceModel): Long {
            if (loadedId == model.id) return loaded
            freeModel()
            loaded = VoiceNative.load(model.open(context), VoiceModel.openVad(context))
            loadedId = model.id
            VoiceNative.useBigCores(loaded)
            return loaded
        }

        private fun isSlowDevice(context: Context) = Runtime.getRuntime().availableProcessors() <= 4
                || (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice

        private fun hasText(events: String) = events.contains("\"text\"")

        private fun levelOf(samples: FloatArray): Float {
            var sum = 0f
            for (sample in samples) sum += sample * sample
            return sqrt(sqrt(sum / samples.size)).coerceIn(0f, 1f) // loudness is not linear
        }

        /** Recognizes a whole recording, for tests. */
        fun recognize(context: Context, model: VoiceModel, language: String, samples: FloatArray): List<String> {
            val models = VoiceNative.load(model.open(context), VoiceModel.openVad(context))
            val session = VoiceNative.start(models, language, false)
            val events = mutableListOf<String>()
            for (start in samples.indices step CHUNK) {
                val chunk = samples.copyOfRange(start, minOf(start + CHUNK, samples.size))
                VoiceNative.push(session, chunk, chunk.size)?.let { events += it.decodeToString() }
            }
            VoiceNative.finish(session)?.let { events += it.decodeToString() }
            VoiceNative.end(session)
            VoiceNative.free(models)
            return events
        }
    }
}
