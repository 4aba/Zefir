// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.util.LruCache

/** A link or a number inside of a copied text. [text] is what gets typed: numbers have no spaces. */
data class ClipPart(val text: String, val isLink: Boolean) {
    /** Links are shown without the beginning that they all have. */
    val label get() = if (isLink) text.replace(linkStart, "") else text

    private companion object {
        val linkStart = "^(?:https?://)?(?:www\\.)?".toRegex(RegexOption.IGNORE_CASE)
    }
}

/** Finds links, phone numbers, card numbers, IBANs and other long numbers in a copied text. Works on the phone, nothing is stored. */
object ClipParts {
    private const val MAX_LENGTH = 5000
    private const val MAX_PARTS = 5
    private const val MIN_DIGITS = 6 // shorter ones are mostly years, prices and amounts
    private const val MIN_DIGITS_WITH_GAPS = 7
    private const val MAX_DIGITS = 20
    private const val WHOLE_NUMBER_DIGITS = 9 // a group this long is a number of its own, not a part of the next one

    private const val SPACE = "[ \\u00A0\\u202F]"
    private const val DASH = "[-\\u2010\\u2011]"
    private const val GAP = "(?:$SPACE?[()]$SPACE?|$SPACE|$DASH)?"

    private val link = ("(?:https?://|www\\.)[^\\s<>\"«»“”]+" +
        "|(?<![\\w@.-])(?:[a-z0-9-]{1,63}\\.){1,5}[a-z]{2,20}/[^\\s<>\"«»“”]*").toRegex(RegexOption.IGNORE_CASE)
    private val email = "[^\\s@]{1,64}@[^\\s@]{1,255}".toRegex()
    private val iban = "(?<![\\p{L}\\d])[A-Z]{2}\\d{2}(?:$SPACE?[A-Z\\d]{4}){2,7}(?:$SPACE?[A-Z\\d]{1,3})?(?![\\p{L}\\d])".toRegex()
    private val card = "(?<![\\p{L}\\d])\\d{4}(?:(?:$SPACE|$DASH)?\\d{4}){3}(?!\\d)".toRegex()
    private val number = ("(?<![\\p{L}\\d]|[\\p{L}\\d][-_.,:/])\\+?\\d(?:$GAP\\d){${MIN_DIGITS - 1},60}" +
        "(?!\\d|[.,:/]\\d|[-_]\\p{L})").toRegex()
    private val date = "(?:\\d{4}-\\d{2}-\\d{2}|\\d{2}-\\d{2}-\\d{4}|(?:19|20)\\d{2}-(?:19|20)\\d{2})(?:$SPACE\\d{1,2})?".toRegex()
    private val spaces = "$SPACE+".toRegex()

    private val cache = LruCache<String, List<ClipPart>>(50)

    /** The parts in the order of the text. Empty if [text] is nothing but the only part. */
    fun find(text: String): List<ClipPart> =
        cache.get(text) ?: search(text).also { cache.put(text, it) }

    private fun search(text: String): List<ClipPart> {
        val rest = StringBuilder(text.take(MAX_LENGTH))
        val found = sortedMapOf<Int, ClipPart>()

        /** what was looked at is removed, so that digits of a link are not taken for a number */
        fun each(regex: Regex, action: (MatchResult) -> Boolean) {
            regex.findAll(rest.toString()).toList().forEach {
                if (action(it)) for (i in it.range) rest[i] = '\n'
            }
        }
        each(link) {
            val url = trimLink(it.value)
            if (url.any { char -> char == '.' }) found[it.range.first] = ClipPart(url, true)
            true
        }
        each(email) { true }
        each(iban) {
            val value = it.value.filter(Char::isLetterOrDigit)
            isIban(value).also { valid -> if (valid) found[it.range.first] = ClipPart(value, false) }
        }
        each(card) {
            val value = it.value.filter(Char::isDigit)
            isCard(value).also { valid -> if (valid) found[it.range.first] = ClipPart(value, false) }
        }
        each(number) {
            var position = it.range.first
            splitNumbers(it.value).forEach { value -> found[position++] = ClipPart(value, false) }
            true
        }
        return found.values.distinct().filter { it.text != text.trim() }.take(MAX_PARTS)
    }

    private fun trimLink(link: String): String {
        var url = link
        while (url.isNotEmpty()) {
            val last = url.last()
            val isExtra = last in ".,;:!?'’…*" || last == ')' && '(' !in url || last == ']' && '[' !in url
            if (!isExtra) break
            url = url.dropLast(1)
        }
        return url
    }

    private fun splitNumbers(match: String): List<String> {
        if (date.matches(match)) return emptyList()
        val groups = match.split(spaces)
        val hasWholeNumber = groups.any { it.count(Char::isDigit) >= WHOLE_NUMBER_DIGITS }
        val isCountryCodeApart = groups.size == 2 && groups[0].startsWith('+')
        val numbers = if (hasWholeNumber && !isCountryCodeApart) groups else listOf(match)
        return numbers.mapNotNull { number ->
            val digits = number.filter(Char::isDigit)
            val minimum = if (number.trimStart('+').all(Char::isDigit)) MIN_DIGITS else MIN_DIGITS_WITH_GAPS
            if (digits.length !in minimum..MAX_DIGITS) null
            else if (number.startsWith('+')) "+$digits" else digits
        }
    }

    /** the Luhn checksum */
    private fun isCard(digits: String) = digits.reversed().mapIndexed { i, char ->
        val digit = char - '0'
        if (i % 2 == 0) digit else if (digit > 4) digit * 2 - 9 else digit * 2
    }.sum() % 10 == 0

    private fun isIban(value: String) = value.length in 15..34
        && (value.drop(4) + value.take(4)).fold(0) { rest, char ->
            if (char.isDigit()) (rest * 10 + (char - '0')) % 97 else (rest * 100 + (char - 'A' + 10)) % 97
        } == 1
}
