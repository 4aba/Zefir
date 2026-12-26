// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.voice

import android.content.Context
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale
import java.util.zip.GZIPInputStream

/** A file with a neural network that knows some languages. [file] is null for the one that comes with the app. */
class VoiceModel(val languages: List<String>, val file: File?) {
    val id get() = file?.path ?: "built-in"

    internal fun open(context: Context): ByteBuffer =
        if (file == null) openAsset(context, "voice/${languages.joinToString("-")}.tzf")
        else FileInputStream(file).use { it.channel.map(FileChannel.MapMode.READ_ONLY, 0, file.length()) }

    companion object {
        internal fun openVad(context: Context) = openAsset(context, "voice/silero_vad.onnx")

        // the files are not compressed inside the apk, so they don't have to be unpacked
        private fun openAsset(context: Context, name: String): ByteBuffer = context.assets.openFd(name).use { fd ->
            fd.createInputStream().use { it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length) }
        }
    }
}

object VoiceModels {
    val builtIn = VoiceModel(listOf("en", "ru", "uk"), null)
    private const val EXTENSION = ".tzf"
    private const val SEPARATOR = "+"
    private const val MAX_SIZE = 200L * 1024 * 1024

    /** Android and TinyASR call some languages differently. */
    private val otherNames = mapOf("nb" to "no", "nn" to "no", "iw" to "he", "in" to "id", "ji" to "yi", "tl" to "fil")

    private fun folder(context: Context) = File(context.filesDir, "voice")

    fun added(context: Context): List<VoiceModel> =
        folder(context).listFiles { file -> file.name.endsWith(EXTENSION) }.orEmpty().sortedBy { it.name }
            .map { VoiceModel(it.name.removeSuffix(EXTENSION).split(SEPARATOR), it) }

    /** @return the model for the locale and the name of the language in it. Models the user has added go first. */
    fun find(context: Context, locale: Locale): Pair<VoiceModel, String>? =
        (added(context) + builtIn).firstNotNullOfOrNull { model ->
            findLanguage(model.languages, locale)?.let { model to it }
        }

    internal fun findLanguage(languages: List<String>, locale: Locale): String? {
        val language = otherNames[locale.language] ?: locale.language
        if (language.isEmpty()) return null
        if (locale.script.isNotEmpty())
            languages.firstOrNull { it.equals("$language-${locale.script}", true) }?.let { return it }
        return languages.firstOrNull { it.equals(language, true) }
            ?: languages.firstOrNull { it.startsWith("$language-", true) }
    }

    /** Checks and stores a model, packed with gzip or not. Takes a few seconds, don't call on the main thread. */
    @Throws(IOException::class)
    fun add(context: Context, input: InputStream): VoiceModel {
        if (!VoiceNative.isAvailable) throw IOException("not supported on this device")
        val folder = folder(context)
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("can't create a folder")
        val temp = File(folder, "new.tmp")
        try {
            unpack(input, temp)
            val languages = readLanguages(context, temp)
            val file = File(folder, languages.joinToString(SEPARATOR) + EXTENSION)
            if (!temp.renameTo(file)) throw IOException("can't store the file")
            return VoiceModel(languages, file)
        } finally {
            temp.delete()
        }
    }

    private fun unpack(input: InputStream, target: File) {
        val buffered = BufferedInputStream(input)
        buffered.mark(2)
        val isGzip = buffered.read() == 0x1f && buffered.read() == 0x8b
        buffered.reset()
        val source = if (isGzip) GZIPInputStream(buffered) else buffered
        target.outputStream().use { output ->
            val buffer = ByteArray(1 shl 16)
            var size = 0L
            while (true) {
                val count = source.read(buffer)
                if (count < 0) break
                size += count
                if (size > MAX_SIZE) throw IOException("the file is too big")
                output.write(buffer, 0, count)
            }
        }
    }

    private fun readLanguages(context: Context, file: File): List<String> {
        val models = VoiceNative.load(VoiceModel(emptyList(), file).open(context), VoiceModel.openVad(context))
        val languages = VoiceNative.languages(models).decodeToString()
        VoiceNative.free(models)
        // the names become the name of a file
        if (!languages.matches("[A-Za-z0-9_+-]+".toRegex())) throw IOException("no languages inside")
        return languages.split(SEPARATOR)
    }
}
