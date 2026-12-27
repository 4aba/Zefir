// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.PhotoTheme
import helium314.keyboard.keyboard.PictureTheme
import helium314.keyboard.keyboard.ThemePhotos
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.Look
import helium314.keyboard.settings.LookVariant
import helium314.keyboard.settings.dialogs.InfoDialog
import helium314.keyboard.settings.dialogs.getUserThemeNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun themeTitle(theme: String, context: Context): String =
    if (PhotoTheme.parse(theme) != null) context.getString(R.string.look_photo)
    else theme.getStringResourceOrName("theme_name_", context)

/** Themes in groups. A tap shows the theme on the model. */
@Composable
internal fun ThemesTab(look: Look, variant: LookVariant, hasNightColors: Boolean, onChange: (Look) -> Unit) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    var photosVersion by remember { mutableIntStateOf(0) }
    val photoIds = remember(photosVersion) { ThemePhotos.ids(ctx) }
    val selectedPhoto = PhotoTheme.parse(look.theme)
    if (hasNightColors)
        Text(
            stringResource(if (variant.night) R.string.look_colors_night else R.string.look_colors_day),
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    LookSwitch(R.string.key_borders, look.borders) { onChange(look.copy(borders = it)) }

    @Composable
    fun Group(title: Int, themes: List<String>) {
        if (themes.isEmpty()) return
        GroupTitle(title)
        Tiles(themes, THEME_COLUMNS) { theme, modifier ->
            ThemeTile(theme, variant.night, look.borders, theme == look.theme, modifier) { onChange(look.copy(theme = theme)) }
        }
    }

    // the settings of a photo are a part of the name
    val photos = photoIds.map { id -> selectedPhoto?.takeIf { it.id == id } ?: savedPhoto(prefs, id) ?: PhotoTheme(id) }
    GroupTitle(R.string.look_themes_mine)
    val mine = listOf<String?>(null) + photos.map { it.name } + getUserThemeNames(prefs)
    Tiles(mine, THEME_COLUMNS) { theme, modifier ->
        if (theme == null)
            AddPhotoTile(modifier) { photosVersion++; onChange(look.copy(theme = it.name)) }
        else
            ThemeTile(theme, variant.night, look.borders, theme == look.theme, modifier) { onChange(look.copy(theme = theme)) }
    }
    if (selectedPhoto != null) {
        LookSlider(R.string.look_photo_dim, selectedPhoto.dim, PhotoTheme.DEFAULT_DIM, 0f..0.8f) {
            onChange(look.copy(theme = selectedPhoto.copy(dim = it).name))
        }
        LookSlider(R.string.look_photo_shift, selectedPhoto.shift, PhotoTheme.DEFAULT_SHIFT, 0f..1f) {
            onChange(look.copy(theme = selectedPhoto.copy(shift = it).name))
        }
        TextButton({
            deletePhoto(ctx, selectedPhoto.id)
            photosVersion++
            onChange(look.copy(theme = variant.defaultTheme))
        }, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.look_photo_delete)) }
    }

    val available = KeyboardTheme.getAvailableDefaultColors(prefs, variant.night)
    val (usual, colored) = available.partition { it in usualThemes }
    Group(R.string.look_themes_usual, usual)
    Group(R.string.look_themes_pictures, PictureTheme.scenes.map { it.name })
    Group(R.string.look_themes_gradients, PictureTheme.gradients.map { it.name })
    Group(R.string.look_themes_colors, colored)
}

@Composable
private fun GroupTitle(title: Int) = Text(
    stringResource(title),
    Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMedium
)

private fun savedPhoto(prefs: SharedPreferences, id: String) =
    listOf(Settings.PREF_THEME_COLORS, Settings.PREF_THEME_COLORS_NIGHT)
        .firstNotNullOfOrNull { key -> prefs.getString(key, null)?.let { PhotoTheme.parse(it) }?.takeIf { it.id == id } }

private fun deletePhoto(ctx: Context, id: String) {
    val prefs = ctx.prefs()
    ThemePhotos.delete(ctx, id)
    val used = listOf(Settings.PREF_THEME_COLORS, Settings.PREF_THEME_COLORS_NIGHT)
        .filter { key -> prefs.getString(key, null)?.let { PhotoTheme.parse(it) }?.id == id }
    if (used.isEmpty()) return
    prefs.edit { used.forEach { remove(it) } }
    KeyboardSwitcher.getInstance().setThemeNeedsReload()
}

@Composable
private fun AddPhotoTile(modifier: Modifier, onAdded: (PhotoTheme) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }
    val currentOnAdded by rememberUpdatedState(onAdded)
    // the system shows the photos, the app gets only the chosen one and needs no permission
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isLoading = true
        scope.launch {
            val photo = withContext(Dispatchers.IO) { ThemePhotos.add(ctx, uri) }
            isLoading = false
            if (photo == null) showError = true else currentOnAdded(photo)
        }
    }
    val colors = MaterialTheme.colorScheme
    TileFrame(stringResource(R.string.look_photo_add), modifier.clip(tileShape).clickable(!isLoading, role = Role.Button) {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }) {
        Box(it.background(colors.surfaceContainerHigh), Alignment.Center) {
            if (isLoading) CircularProgressIndicator(Modifier.size(28.dp))
            else Icon(painterResource(R.drawable.ic_plus), null, Modifier.size(32.dp), colors.primary)
        }
    }
    if (showError)
        InfoDialog(stringResource(R.string.file_read_error)) { showError = false }
}

/** A tiny keyboard with the theme. */
@Composable
private fun ThemeTile(theme: String, isNight: Boolean, borders: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val picture = remember(theme) {
        PhotoTheme.parse(theme)?.let { ThemePhotos.load(ctx, it, sample = 4) } ?: PictureTheme.find(theme, ctx)
    }
    val colors = remember(theme, isNight) {
        picture?.toColors(KeyboardTheme.STYLE_ROUNDED, true) ?: KeyboardTheme.getColorsOfTheme(theme, ctx, isNight, true)
    }
    val scheme = MaterialTheme.colorScheme
    TileFrame(themeTitle(theme, ctx), modifier.clip(tileShape).selectable(selected, role = Role.RadioButton, onClick = onClick)) {
        Canvas(it.border(if (selected) 3.dp else 1.dp, if (selected) scheme.primary else scheme.outlineVariant, tileShape)) {
            drawTinyKeyboard(colors, picture, borders)
        }
    }
}

@Composable
private fun TileFrame(name: String, modifier: Modifier, content: @Composable (Modifier) -> Unit) =
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        content(Modifier.fillMaxWidth().aspectRatio(1.45f).clip(tileShape))
        Text(
            name,
            Modifier.padding(vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

private fun DrawScope.drawTinyKeyboard(colors: Colors, picture: PictureTheme?, borders: Boolean) {
    fun color(type: ColorType) = Color(colors.get(type))
    drawRect(color(ColorType.MAIN_BACKGROUND))
    picture?.draw(drawContext.canvas.nativeCanvas, size.width, size.height)
    val space = size.width * 0.07f
    val gap = size.width * 0.022f
    val rowHeight = (size.height - 2 * space + gap) / 4
    val unit = (size.width - 2 * space + gap) / 7
    fun key(x: Float, row: Int, width: Float, color: Color) = drawRoundRect(
        color, Offset(space + x * unit, space + row * rowHeight), Size(width * unit - gap, rowHeight - gap), CornerRadius(rowHeight / 2.6f)
    )
    for (row in 0..2) for (i in 0..6) {
        val isFunctional = row == 2 && (i == 0 || i == 6)
        if (borders) key(i.toFloat(), row, 1f, color(if (isFunctional) ColorType.FUNCTIONAL_KEY_BACKGROUND else ColorType.KEY_BACKGROUND))
        else drawCircle(color(ColorType.KEY_TEXT), gap * 0.8f,
            Offset(space + (i + 0.5f) * unit - gap / 2, space + (row + 0.5f) * rowHeight - gap / 2))
    }
    if (borders) key(0f, 3, 1.4f, color(ColorType.FUNCTIONAL_KEY_BACKGROUND))
    key(1.4f, 3, 4.2f, color(ColorType.SPACE_BAR_BACKGROUND))
    key(5.6f, 3, 1.4f, color(ColorType.ACTION_KEY_BACKGROUND))
}

private const val THEME_COLUMNS = 3
private val tileShape = RoundedCornerShape(16.dp)
private val usualThemes = setOf(KeyboardTheme.THEME_DYNAMIC, KeyboardTheme.THEME_GRAFFIT, KeyboardTheme.THEME_LIGHT,
    KeyboardTheme.THEME_DARK, KeyboardTheme.THEME_DARKER, KeyboardTheme.THEME_BLACK, KeyboardTheme.THEME_HOLO_WHITE)
