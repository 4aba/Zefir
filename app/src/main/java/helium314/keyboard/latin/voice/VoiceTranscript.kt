// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.voice

import org.json.JSONArray

/** Turns events of the recognizer into text that fits after [textBefore]. */
class VoiceTranscript(textBefore: CharSequence, private val language: String) {
    /** [commit] is final. [partial] may still change and replaces the previous one. */
    class Update(val commit: String, val partial: String)

    private class Word(val text: String, val joined: Boolean)

    private var before = textBefore.toString()
    private var open = emptyList<Word>()

    fun update(events: String): Update {
        val final = mutableListOf<Word>()
        val array = JSONArray(events)
        for (i in 0 until array.length()) {
            val event = array.getJSONObject(i)
            when (event.getString("type")) {
                "commit" -> {
                    final += readWords(event.optJSONArray("words"))
                    open = emptyList()
                }
                "partial" -> open = readWords(event.optJSONArray("open")) + readWords(event.optJSONArray("tail"))
            }
        }
        val commit = write(final, before)
        before = (before + commit).takeLast(KEPT_LENGTH)
        return Update(commit, write(open, before))
    }

    private fun readWords(array: JSONArray?): List<Word> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull {
            val word = array.getJSONObject(it)
            // the recognizer marks an unfinished thought with three dots, nobody has asked for them
            val text = word.getString("text").removeSuffix("...").removeSuffix("…")
            if (text.isEmpty()) null else Word(text, word.optBoolean("join"))
        }
    }

    private fun write(words: List<Word>, before: String): String {
        val result = StringBuilder()
        for (word in words) {
            val last = result.lastOrNull() ?: before.lastOrNull()
            if (!word.joined && last != null && !last.isWhitespace() && last !in OPENING) result.append(' ')
            result.append(if (result.isBlank() && continuesSentence(before)) decapitalize(word.text) else word.text)
        }
        return result.toString()
    }

    private fun continuesSentence(before: String): Boolean {
        val last = before.trimEnd(' ', '\u00a0').lastOrNull() ?: return false
        return last.isLetterOrDigit() || last in ",;:-–—"
    }

    // Only for a word that got its capital because a phrase has started: names and nouns of some languages keep it.
    private fun decapitalize(word: String): String {
        if (language !in LOWERCASE_LANGUAGES || word.length > 1 && word[1].isUpperCase()) return word
        if (language == "en" && (word == "I" || word.startsWith("I'") || word.startsWith("I’"))) return word
        return word.replaceFirstChar { it.lowercaseChar() }
    }

    private companion object {
        const val KEPT_LENGTH = 64
        const val OPENING = "([{«„“\"'¿¡/"
        val LOWERCASE_LANGUAGES = setOf("ru", "uk", "be", "en")
    }
}
