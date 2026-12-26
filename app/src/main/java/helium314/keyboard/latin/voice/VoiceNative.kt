// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.voice

import helium314.keyboard.latin.utils.Log
import java.io.IOException
import java.nio.ByteBuffer

/** The TinyASR library, see voice/openklava_voice.c. All calls for one model have to come from one thread. */
internal object VoiceNative {
    /** False on devices the library is not built for: 32 bit x86. */
    val isAvailable: Boolean = try {
        System.loadLibrary("openklava_voice")
        true
    } catch (e: UnsatisfiedLinkError) {
        Log.w("VoiceNative", "no voice typing on this device: ${e.message}")
        false
    }

    /** Both buffers have to be direct, they are copied. */
    @JvmStatic
    @Throws(IOException::class)
    external fun load(model: ByteBuffer, vad: ByteBuffer): Long

    @JvmStatic
    external fun free(models: Long)

    /** Codes of the languages, joined with + */
    @JvmStatic
    external fun languages(models: Long): ByteArray

    @JvmStatic
    external fun useBigCores(models: Long)

    @JvmStatic
    @Throws(IOException::class)
    external fun start(models: Long, language: String, lowCpu: Boolean): Long

    /** @return events as JSON, see tinyasr.h */
    @JvmStatic
    external fun push(session: Long, samples: FloatArray, count: Int): ByteArray?

    @JvmStatic
    external fun finish(session: Long): ByteArray?

    @JvmStatic
    external fun end(session: Long)
}
