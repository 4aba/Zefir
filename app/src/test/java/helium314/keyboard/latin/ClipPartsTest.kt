// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class ClipPartsTest {
    private fun check(text: String, vararg parts: String) =
        assertEquals(parts.toList(), ClipParts.find(text).map { it.text }, text)

    @Test fun links() {
        check("Дивись https://example.com/a?b=1234567890.", "https://example.com/a?b=1234567890")
        check("(www.example.com) та t.me/zefir, ок", "www.example.com", "t.me/zefir")
        check("https://uk.wikipedia.org/wiki/Київ_(місто)!", "https://uk.wikipedia.org/wiki/Київ_(місто)")
        check("і т.д. file.txt mail 1234567890@example.com")
        assertEquals("example.com/a", ClipParts.find("x https://www.example.com/a").single().label)
    }

    @Test fun phones() {
        check("Телефон 067 123 45 67", "0671234567")
        check("тел. +38 (067) 123-45-67, дякую", "+380671234567")
        check("+38 0671234567 Оля", "+380671234567")
        check("0671234567 0501234567", "0671234567", "0501234567")
        check("0671234567\n0501234567", "0671234567", "0501234567")
        check("067 123 45 67", "0671234567")
        check("067\u00A0123\u00A045\u00A067", "0671234567")
    }

    @Test fun cards() {
        check("4149 4993 1234 5678", "4149499312345678") // the checksum is wrong, but the digits are still useful
        check("Картка 4111 1111 1111 1111 12/29 123", "4111111111111111")
        check("4111-1111-1111-1111 200 грн", "4111111111111111")
        check("IBAN GB82 WEST 1234 5698 7654 32 банк", "GB82WEST12345698765432")
    }

    @Test fun otherNumbers() {
        check("Код: 123456", "123456")
        check("ТТН 20 4507 1234 5678", "20450712345678")
        check("0671234567") // the text is the number itself
        check("")
    }

    @Test fun notNumbers() {
        check("27.12.2026 14:30, 2026-12-27 14:30, 2020-2026 рік")
        check("Ціна 1 200 грн або 1234567.89, в 2026 році 15 000")
        check("id a1b2-12345678 v123456789abc 192.168.100.200")
    }

    @Test fun longTexts() {
        ClipParts.find("1 ".repeat(100_000))
        ClipParts.find("a.".repeat(100_000))
        ClipParts.find("1".repeat(100_000))
    }
}
