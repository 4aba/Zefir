// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.Look
import helium314.keyboard.settings.LookVariant
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class LookTest {
    @Test fun savesOnlyWhatIsChanged() {
        val prefs = Robolectric.setupService(LatinIME::class.java).prefs()
        val portrait = LookVariant(landscape = false, folded = false, night = false)
        val look = Look.read(prefs, portrait)
        val changed = look.copy(height = 0.8f, numberRow = true, toolbar = look.toolbar - ToolbarKey.UNDO + ToolbarKey.EMOJI)
        assertFalse(prefs.contains(Settings.PREF_SHOW_NUMBER_ROW))
        changed.save(prefs, portrait)
        assertEquals(changed, Look.read(prefs, portrait))
        assertEquals(ToolbarKey.EMOJI, Look.read(prefs, portrait).toolbar.last())
        assertFalse(prefs.contains(Settings.PREF_PINNED_TOOLBAR_KEYS))
        assertFalse(prefs.contains(Settings.PREF_THEME_COLORS))
        // the height is separate in landscape, the number row is common
        val landscape = Look.read(prefs, portrait.copy(landscape = true))
        assertEquals(look.height, landscape.height)
        assertTrue(landscape.numberRow)
    }
}
