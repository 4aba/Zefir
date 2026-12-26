// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.glide

import java.util.Locale
import java.util.Random
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GlideDecoderTest {
    private class Layout(rows: List<String>, keyWidth: Int, private val keyHeight: Int = 165) {
        val centers = rows.flatMapIndexed { row, letters ->
            val left = (1080 - letters.length * keyWidth) / 2
            letters.mapIndexed { i, letter -> letter to (left + i * keyWidth + keyWidth / 2 to row * keyHeight + keyHeight / 2) }
        }.toMap()
        val keys = GlideKeys(centers.keys.toCharArray(), centers.values.map { it.first }.toIntArray(),
            centers.values.map { it.second }.toIntArray(), keyWidth, keyHeight)

        /** A line through the letters, [noise] is the usual distance to the center of a key in pixels. */
        fun trace(word: String, noise: Double = 0.0): Pair<IntArray, IntArray> {
            val random = Random(word.hashCode().toLong())
            val corners = word.map { centers.getValue(it) }
                .map { it.first + random.nextGaussian() * noise to it.second + random.nextGaussian() * noise }
            val points = corners.zipWithNext().flatMap { (a, b) ->
                val steps = (hypot(b.first - a.first, b.second - a.second) / 20).toInt().coerceAtLeast(1)
                (0 until steps).map { a.first + (b.first - a.first) * it / steps to a.second + (b.second - a.second) * it / steps }
            } + corners.last()
            return points.map { it.first.toInt() }.toIntArray() to points.map { it.second.toInt() }.toIntArray()
        }
    }

    private val english = Layout(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"), 108)
    private val russian = Layout(listOf("йцукенгшщзх", "фывапролджэ", "ячсмитьбю"), 98)

    private val englishWords = ("the of and to in is you that it he was for on are as with his they at be this have from or one had by " +
            "word but not what all were we when your can said there use an each which she do how their if will up other about out many " +
            "then them these so some her would make like him into time has look two more write go see number no way could people my " +
            "than first water been call who oil its now find long down day did get come made may part hello world keyboard").split(" ")
    private val russianWords = ("и в не на что тот быть с а весь это как она по но они к у ты из мы за вы так же от сказать этот который " +
            "мочь человек о один ещё бы такой только себя свой какой когда уже для вот кто да говорить год знать мой до или если " +
            "время рука нет самый ни стать большой даже другой наш под где дело есть сам раз чтобы два там чем глаз жизнь первый " +
            "день тут ничто потом очень со хотеть ли при голова надо без видеть идти теперь тоже стоять друг дом сейчас можно " +
            "после слово здесь думать место спросить через лицо что тогда ведь хороший каждый новый жить должный смотреть почему " +
            "привет клавиатура спасибо").split(" ")

    private fun lexicon(layout: Layout, words: List<String>, locale: String) =
        GlideLexicon.Builder(layout.keys, Locale(locale)).apply { words.forEach { add(it, 100) } }.build()

    private fun Layout.decode(word: String, lexicon: GlideLexicon, noise: Double = 0.0): List<String> {
        val (xs, ys) = trace(word, noise)
        return GlideDecoder(keys).decode(xs, ys, xs.size, listOf(lexicon), 8).map { it.word }
    }

    private fun assertExactTraces(layout: Layout, words: List<String>, locale: String) {
        val lexicon = lexicon(layout, words, locale)
        // letters of these words are on one line, so no trace can tell them apart
        val wrong = words.map { it.replace('ё', 'е') }.filter { it.length > 2 }
            .filter { layout.decode(it, lexicon).firstOrNull()?.replace('ё', 'е') != it }
        assertTrue(wrong.size <= words.size / 50, "not found: $wrong")
    }

    @Test fun exactEnglish() = assertExactTraces(english, englishWords, "en")
    @Test fun exactRussian() = assertExactTraces(russian, russianWords, "ru")

    @Test fun inaccurateFinger() {
        val lexicon = lexicon(russian, russianWords, "ru")
        val words = russianWords.filter { it.length > 3 && 'ё' !in it }
        val found = words.count { it in russian.decode(it, lexicon, 25.0).take(3) }
        assertTrue(found >= words.size * 95 / 100, "$found of ${words.size}")
    }

    @Test fun commonWordWins() {
        // both words have the same trace
        val lexicon = GlideLexicon.Builder(english.keys, Locale.ENGLISH).apply { add("tooth", 60); add("toth", 20) }.build()
        assertEquals(listOf("tooth", "toth"), english.decode("toth", lexicon))
    }

    @Test fun lettersWithoutOwnKey() {
        val words = GlideLexicon.Builder(russian.keys, Locale("ru")).apply { add("ёлка", 80); add("подъезд", 80) }.build()
        assertEquals("ёлка", russian.decode("елка", words).first())
        assertEquals("подъезд", russian.decode("подьезд", words).first())
        val french = GlideLexicon.Builder(english.keys, Locale.FRENCH).apply { add("été", 80); add("aujourd'hui", 80) }.build()
        assertEquals("été", english.decode("ete", french).first())
        assertEquals("aujourd'hui", english.decode("aujourdhui", french).first())
    }

    @Test fun foreignWordsAreSkipped() {
        assertNull(english.keys.keysOf("привет", Locale("ru")))
        assertEquals(0, lexicon(english, listOf("привет", "a"), "ru").size())
    }

    @Test fun rareWordsLeaveBigDictionary() {
        val builder = GlideLexicon.Builder(english.keys, Locale.ENGLISH)
        for (i in 0 until GlideLexicon.MAX_WORDS + 1000) {
            var number = i
            val word = String(CharArray(5) { ('a' + number % 26).also { number /= 26 } })
            builder.add(word, 1 + i % 100)
        }
        builder.add("hello", 200)
        val lexicon = builder.build()
        assertTrue(lexicon.size() < GlideLexicon.MAX_WORDS)
        assertEquals("hello", english.decode("hello", lexicon).first())
    }

    @Test fun emptyInput() {
        val lexicon = lexicon(english, englishWords, "en")
        assertTrue(GlideDecoder(english.keys).decode(IntArray(1), IntArray(1), 1, listOf(lexicon), 8).isEmpty())
    }
}
