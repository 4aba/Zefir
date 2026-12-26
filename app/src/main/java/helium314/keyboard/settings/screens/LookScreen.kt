// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.BackButton
import helium314.keyboard.latin.utils.FoldableUtils
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.ResourceUtils
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.ToolbarMode
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.GetIconOrEmpty
import helium314.keyboard.settings.KeyboardModel
import helium314.keyboard.settings.Look
import helium314.keyboard.settings.LookVariant
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.settings.dialogs.getUserThemeNames
import helium314.keyboard.settings.preferences.Preference
import kotlin.math.roundToInt

/** The most used settings of the look with a model of the keyboard. The keyboard changes when they are applied. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookScreen(
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val b = (ctx.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    if ((b?.value ?: 0) < 0)
        Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
    remember { KeyboardIconsSet.instance.loadIcons(ctx) }
    val hasNightColors = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        && prefs.getBoolean(Settings.PREF_THEME_DAY_NIGHT, Defaults.PREF_THEME_DAY_NIGHT)
    val variant = LookVariant(
        landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE,
        folded = FoldableUtils.isFolded,
        night = hasNightColors && ResourceUtils.isNight(ctx.resources)
    )
    val saved = Look.read(prefs, variant)
    var look by rememberSaveable(variant) { mutableStateOf(saved) }
    var tab by rememberSaveable { mutableIntStateOf(TAB_SIZE) }
    var behindArrow by rememberSaveable { mutableStateOf(true) }
    var wasApplied by rememberSaveable { mutableStateOf(false) }
    var askToApply by rememberSaveable { mutableStateOf(false) }
    val isChanged = look != saved

    fun apply() {
        look.save(prefs, variant)
        wasApplied = true
        KeyboardSwitcher.getInstance().setThemeNeedsReload()
    }
    fun leave() = if (isChanged) askToApply = true else onClickBack()
    BackHandler(isChanged) { askToApply = true }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.look_title)) },
                navigationIcon = { BackButton(::leave) }
            )
        }
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding), horizontalAlignment = Alignment.CenterHorizontally) {
            PrimaryTabRow(tab) {
                listOf(R.string.look_tab_size, R.string.look_tab_buttons, R.string.look_tab_colors).forEachIndexed { i, name ->
                    Tab(tab == i, onClick = { tab = i }, text = { Text(stringResource(name)) })
                }
            }
            key(tab) { // every tab starts at the top
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)
                ) {
                    when (tab) {
                        TAB_SIZE -> SizeTab(look, variant) { look = it }
                        TAB_BUTTONS -> ButtonsTab(look, { look = it }, behindArrow, { behindArrow = it })
                        else -> ColorsTab(look, variant, hasNightColors) { look = it }
                    }
                }
            }
            KeyboardModel(look, variant, toolbarOpen = tab == TAB_BUTTONS && behindArrow, Modifier.padding(top = 4.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isChanged)
                    TextButton({ look = saved }, Modifier.weight(1f)) {
                        Text(stringResource(R.string.look_undo), textAlign = TextAlign.Center)
                    }
                Button(::apply, Modifier.weight(1f).heightIn(min = 48.dp), enabled = isChanged) {
                    Text(stringResource(if (wasApplied && !isChanged) R.string.look_applied else R.string.look_apply))
                }
            }
        }
    }
    if (askToApply)
        ConfirmationDialog(
            onDismissRequest = { askToApply = false },
            content = { Text(stringResource(R.string.look_unsaved)) },
            confirmButtonText = stringResource(R.string.look_apply),
            onConfirmed = { apply(); onClickBack() },
            neutralButtonText = stringResource(R.string.look_discard),
            onNeutral = { askToApply = false; onClickBack() }
        )
}

@Composable
private fun SizeTab(look: Look, variant: LookVariant, onChange: (Look) -> Unit) {
    LookSlider(R.string.look_height, look.height, variant.defaultHeight, 0.6f..1.4f) { onChange(look.copy(height = it)) }
    LookSwitch(R.string.number_row, look.numberRow) { onChange(look.copy(numberRow = it)) }
    LookSlider(R.string.look_bottom_gap, look.bottomGap, variant.defaultBottomGap, 0f..5f) { onChange(look.copy(bottomGap = it)) }
    LookSlider(R.string.look_letter_size, look.letterSize, Defaults.PREF_FONT_SCALE, 0.7f..1.4f) { onChange(look.copy(letterSize = it)) }
    LookSwitch(R.string.look_hints, look.hints) { onChange(look.copy(hints = it)) }
    if (SubtypeSettings.getEnabledSubtypes(true).size > 1) // the key is not shown for a single language
        LookSwitch(R.string.show_language_switch_key, look.languageKey) { onChange(look.copy(languageKey = it)) }
    LookSwitch(R.string.show_emoji_key, look.emojiKey) { onChange(look.copy(emojiKey = it)) }
}

@Composable
private fun LookSwitch(name: Int, value: Boolean, onChange: (Boolean) -> Unit) =
    Preference(name = stringResource(name), onClick = { onChange(!value) }) { Switch(value, onChange) }

/** Moves in steps of 5%. */
@Composable
private fun LookSlider(nameId: Int, value: Float, default: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val name = stringResource(nameId)
    Column(Modifier.padding(horizontal = 12.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (value != default)
                TextButton({ onChange(default) }) { Text(stringResource(R.string.look_reset)) }
            Text("${(value * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value.coerceIn(range),
            onValueChange = { onChange((it * 20).roundToInt() / 20f) },
            valueRange = range,
            modifier = Modifier.semantics { contentDescription = name }
        )
    }
}

@Composable
private fun ButtonsTab(look: Look, onChange: (Look) -> Unit, behindArrow: Boolean, onBehindArrowChange: (Boolean) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    if (Settings.readToolbarMode(LocalContext.current.prefs()) != ToolbarMode.EXPANDABLE)
        SettingsActivity.settingsContainer[Settings.PREF_TOOLBAR_MODE]?.Preference()
    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(behindArrow, { onBehindArrowChange(true) }, { Text(stringResource(R.string.look_behind_arrow)) })
        FilterChip(!behindArrow, { onBehindArrowChange(false) }, { Text(stringResource(R.string.look_always_visible)) })
    }
    Text(
        stringResource(R.string.look_buttons_hint),
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val enabled = if (behindArrow) look.toolbar else look.pinned
    val shown = if (showAll) usefulKeys + (ToolbarKey.entries - usefulKeys.toSet() - ToolbarKey.CLOSE_HISTORY)
        else usefulKeys + (enabled - usefulKeys.toSet())
    Tiles(shown) { key, modifier ->
        ButtonTile(key, key in enabled, modifier) {
            val keys = if (it) enabled + key else enabled - key
            onChange(if (behindArrow) look.copy(toolbar = keys) else look.copy(pinned = keys))
        }
    }
    if (!showAll)
        TextButton({ showAll = true }, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.look_all_buttons)) }
}

@Composable
private fun <T> Tiles(items: List<T>, tile: @Composable (T, Modifier) -> Unit) =
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

@Composable
private fun ButtonTile(key: ToolbarKey, enabled: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (enabled) colors.primaryContainer else colors.surfaceContainerHigh)
            .toggleable(enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 88.dp)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) colors.onPrimaryContainer else colors.onSurfaceVariant) {
            KeyboardIconsSet.instance.GetIconOrEmpty(key.name)
            Text(
                key.name.lowercase().getStringResourceOrName("", LocalContext.current),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ColorsTab(look: Look, variant: LookVariant, hasNightColors: Boolean, onChange: (Look) -> Unit) {
    val prefs = LocalContext.current.prefs()
    if (hasNightColors)
        Text(
            stringResource(if (variant.night) R.string.look_colors_night else R.string.look_colors_day),
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    LookSwitch(R.string.key_borders, look.borders) { onChange(look.copy(borders = it)) }
    val themes = KeyboardTheme.getAvailableDefaultColors(prefs, variant.night) + getUserThemeNames(prefs) + look.theme
    Tiles(themes.distinct()) { theme, modifier ->
        ThemeTile(theme, variant.night, theme == look.theme, modifier) { onChange(look.copy(theme = theme)) }
    }
}

/** A tiny keyboard in the colors of the theme. */
@Composable
private fun ThemeTile(theme: String, isNight: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val colors = remember(theme, isNight) { KeyboardTheme.getColorsOfTheme(theme, ctx, isNight, true) }
    fun color(type: ColorType) = Color(colors.get(type))
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(color(ColorType.MAIN_BACKGROUND))
                .border(if (selected) 3.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(4) { TinyKey(color(ColorType.KEY_BACKGROUND), Modifier.weight(1f)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TinyKey(color(ColorType.FUNCTIONAL_KEY_BACKGROUND), Modifier.weight(1f))
                TinyKey(color(ColorType.SPACE_BAR_BACKGROUND), Modifier.weight(2.3f))
                TinyKey(color(ColorType.ACTION_KEY_BACKGROUND), Modifier.weight(1f))
            }
        }
        Text(
            theme.getStringResourceOrName("theme_name_", ctx),
            Modifier.padding(vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TinyKey(color: Color, modifier: Modifier) = Box(modifier.height(10.dp).clip(CircleShape).background(color))

private const val TAB_SIZE = 0
private const val TAB_BUTTONS = 1
private const val COLUMNS = 4

/** What most people know from other keyboards. The other ones are shown on demand. */
private val usefulKeys = listOf(
    ToolbarKey.SETTINGS, ToolbarKey.CLIPBOARD, ToolbarKey.VOICE, ToolbarKey.EMOJI,
    ToolbarKey.UNDO, ToolbarKey.REDO, ToolbarKey.SELECT_ALL, ToolbarKey.COPY,
    ToolbarKey.CUT, ToolbarKey.PASTE, ToolbarKey.LEFT, ToolbarKey.RIGHT,
    ToolbarKey.ONE_HANDED, ToolbarKey.FLOATING, ToolbarKey.NUMPAD, ToolbarKey.INCOGNITO
)
