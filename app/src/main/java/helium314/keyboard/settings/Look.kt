// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.SharedPreferences
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.createPrefKeyForBooleanSettings
import helium314.keyboard.latin.settings.findIndexOfDefaultSetting
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.getEnabledToolbarKeys
import helium314.keyboard.latin.utils.getPinnedToolbarKeys
import helium314.keyboard.latin.utils.toToolbarPref
import java.io.Serializable

/** Sizes and colors are stored separately for these states of the phone. */
data class LookVariant(val landscape: Boolean, val folded: Boolean, val night: Boolean) {
    private val index = findIndexOfDefaultSetting(landscape, folded)
    val heightKey = createPrefKeyForBooleanSettings(Settings.PREF_KEYBOARD_HEIGHT_SCALE_PREFIX, index, 2)
    val defaultHeight = Defaults.PREF_KEYBOARD_HEIGHT_SCALE[index]
    val bottomGapKey = createPrefKeyForBooleanSettings(Settings.PREF_BOTTOM_PADDING_SCALE_PREFIX, index, 2)
    val defaultBottomGap = Defaults.PREF_BOTTOM_PADDING_SCALE[index]
    val themeKey = if (night) Settings.PREF_THEME_COLORS_NIGHT else Settings.PREF_THEME_COLORS
    val defaultTheme = if (night) Defaults.PREF_THEME_COLORS_NIGHT else Defaults.PREF_THEME_COLORS
}

/** What can be changed on the screen with the model of the keyboard. Nothing is stored until [save]. */
data class Look(
    val height: Float,
    val bottomGap: Float,
    val letterSize: Float,
    val numberRow: Boolean,
    val hints: Boolean,
    val languageKey: Boolean,
    val emojiKey: Boolean,
    val borders: Boolean,
    val theme: String,
    val toolbar: List<ToolbarKey>,
    val pinned: List<ToolbarKey>,
) : Serializable {
    /** Stores what is different from the current settings and does not touch the rest. */
    fun save(prefs: SharedPreferences, variant: LookVariant) {
        val old = read(prefs, variant)
        prefs.edit {
            if (height != old.height) putFloat(variant.heightKey, height)
            if (bottomGap != old.bottomGap) putFloat(variant.bottomGapKey, bottomGap)
            if (letterSize != old.letterSize) putFloat(Settings.PREF_FONT_SCALE, letterSize)
            if (numberRow != old.numberRow) putBoolean(Settings.PREF_SHOW_NUMBER_ROW, numberRow)
            if (hints != old.hints) putBoolean(Settings.PREF_SHOW_HINTS, hints)
            if (languageKey != old.languageKey) putBoolean(Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY, languageKey)
            if (emojiKey != old.emojiKey) putBoolean(Settings.PREF_SHOW_EMOJI_KEY, emojiKey)
            if (borders != old.borders) putBoolean(Settings.PREF_THEME_KEY_BORDERS, borders)
            if (theme != old.theme) putString(variant.themeKey, theme)
            if (toolbar != old.toolbar) putString(Settings.PREF_TOOLBAR_KEYS, toToolbarPref(toolbar))
            if (pinned != old.pinned) putString(Settings.PREF_PINNED_TOOLBAR_KEYS, toToolbarPref(pinned))
        }
    }

    companion object {
        fun read(prefs: SharedPreferences, variant: LookVariant) = Look(
            height = prefs.getFloat(variant.heightKey, variant.defaultHeight),
            bottomGap = prefs.getFloat(variant.bottomGapKey, variant.defaultBottomGap),
            letterSize = prefs.getFloat(Settings.PREF_FONT_SCALE, Defaults.PREF_FONT_SCALE),
            numberRow = prefs.getBoolean(Settings.PREF_SHOW_NUMBER_ROW, Defaults.PREF_SHOW_NUMBER_ROW),
            hints = prefs.getBoolean(Settings.PREF_SHOW_HINTS, Defaults.PREF_SHOW_HINTS),
            languageKey = prefs.getBoolean(Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY, Defaults.PREF_SHOW_LANGUAGE_SWITCH_KEY),
            emojiKey = prefs.getBoolean(Settings.PREF_SHOW_EMOJI_KEY, Defaults.PREF_SHOW_EMOJI_KEY),
            borders = prefs.getBoolean(Settings.PREF_THEME_KEY_BORDERS, Defaults.PREF_THEME_KEY_BORDERS),
            theme = prefs.getString(variant.themeKey, variant.defaultTheme)!!,
            toolbar = getEnabledToolbarKeys(prefs),
            pinned = getPinnedToolbarKeys(prefs),
        )
    }
}
