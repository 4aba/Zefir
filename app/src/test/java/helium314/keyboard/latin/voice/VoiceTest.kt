// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.voice

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class) // for JSON
class VoiceTest {
    private fun words(vararg text: String) = text.joinToString(",", "[", "]") { """{"text":"$it","start":0,"end":1}""" }
    private fun commit(vararg text: String) = """{"type":"commit","words":${words(*text)}}"""
    private fun partial(vararg text: String) = """{"type":"partial","open":${words(*text)},"tail":[]}"""

    private fun write(before: String, language: String, vararg events: String): String {
        val transcript = VoiceTranscript(before, language)
        val result = StringBuilder(before)
        var partial = ""
        events.forEach {
            val update = transcript.update("[$it]")
            result.append(update.commit)
            partial = update.partial
        }
        return result.append(partial).toString()
    }

    @Test fun emptyField() = assertEquals("Привет, мир.", write("", "ru", partial("Привет,"), commit("Привет,", "мир.")))

    @Test fun continuesText() {
        assertEquals("Я думаю, что это хорошо.", write("Я думаю,", "ru", commit("Что", "это", "хорошо.")))
        assertEquals("Я думаю, что это", write("Я думаю, ", "ru", partial("Что", "это")))
        assertEquals("Да. Это хорошо.", write("Да.", "ru", commit("Это", "хорошо.")))
        assertEquals("Да\nЭто", write("Да\n", "ru", commit("Это")))
        assertEquals("(да", write("(", "ru", commit("да")))
    }

    @Test fun partialAfterCommit() =
        assertEquals("One. Two three", write("", "en", commit("One."), partial("Two"), partial("Two", "three")))

    @Test fun capitalsThatStay() {
        assertEquals("and I think", write("and", "en", commit("I", "think")))
        assertEquals("and I'm here", write("and", "en", commit("I'm", "here")))
        assertEquals("the USA", write("the", "en", commit("USA")))
        assertEquals("das Haus", write("das", "de", commit("Haus")))
    }

    @Test fun noDotsForPause() = assertEquals("Ну вот", write("", "ru", commit("Ну", "вот...")))

    @Test fun joinedWords() {
        val event = """{"type":"commit","words":[{"text":"你","start":0,"end":1},{"text":"好","start":0,"end":1,"join":true}]}"""
        assertEquals("你好", write("", "zh", event))
    }

    @Test fun partialStaysWithOtherEvents() =
        assertEquals("Да", write("", "ru", partial("Да"), """{"type":"eou","at":1.0,"p":0.1}"""))

    @Test fun languages() {
        val languages = listOf("en", "uz-Latn", "uz-Cyrl", "no", "he")
        fun find(tag: String) = VoiceModels.findLanguage(languages, Locale.forLanguageTag(tag))
        assertEquals("en", find("en-US"))
        assertEquals("en", find("en-Latn-GB"))
        assertEquals("uz-Cyrl", find("uz-Cyrl-UZ"))
        assertEquals("uz-Latn", find("uz"))
        assertEquals("no", find("nb-NO"))
        assertEquals("he", find("iw"))
        assertNull(find("ru"))
        assertNull(find("zz"))
    }
}
