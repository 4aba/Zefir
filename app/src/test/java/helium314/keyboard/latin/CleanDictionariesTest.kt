// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.latin.utils.DictionaryInfoUtils
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.cleanUnusedMainDicts
import helium314.keyboard.latin.utils.locale
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class CleanDictionariesTest {
    /** A fresh install has no enabled languages, the keyboard works with the language of the system. */
    @Test fun keepsDictionaryOfSystemLanguage() {
        val context = Robolectric.setupService(LatinIME::class.java)
        fun dictionary(locale: Locale) = File(DictionaryInfoUtils.getCacheDirectoryForLocale(locale, context)!!,
            DictionaryInfoUtils.MAIN_DICT_FILE_NAME).apply { writeText("words") }
        val used = dictionary(SubtypeSettings.getEnabledSubtypes(true).first().locale())
        val unused = dictionary(Locale.forLanguageTag("tr"))
        cleanUnusedMainDicts(context)
        assertTrue(used.exists())
        assertFalse(unused.exists())
    }
}
