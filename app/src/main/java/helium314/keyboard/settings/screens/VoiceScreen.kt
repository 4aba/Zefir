// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.Links
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.voice.VoiceModel
import helium314.keyboard.latin.voice.VoiceModels
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.settings.filePicker
import helium314.keyboard.settings.preferences.Preference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

object VoiceSettings {
    const val PRIVACY = "voice_privacy"
    const val BUILT_IN = "voice_built_in"
    const val MODELS = "voice_models"
    const val MODEL_PAGE = "voice_model_page"
}

@Composable
fun VoiceScreen(onClickBack: () -> Unit) {
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.settings_screen_voice),
        settings = listOf(VoiceSettings.PRIVACY, VoiceSettings.BUILT_IN, VoiceSettings.MODELS, VoiceSettings.MODEL_PAGE)
    )
}

fun createVoiceSettings(context: Context) = listOf(
    Setting(context, VoiceSettings.PRIVACY, R.string.voice_privacy_title, R.string.voice_privacy) {
        Preference(name = it.title, description = it.description, onClick = { })
    },
    Setting(context, VoiceSettings.BUILT_IN, R.string.voice_languages_built_in) {
        Preference(name = it.title, description = VoiceModels.builtIn.languageNames(), onClick = { })
    },
    Setting(context, VoiceSettings.MODELS, R.string.voice_add_model, R.string.voice_add_model_summary) {
        ModelsPreference(it)
    },
    Setting(context, VoiceSettings.MODEL_PAGE, R.string.voice_model_page) {
        val ctx = LocalContext.current
        Preference(
            name = it.title,
            description = Links.VOICE_MODELS.removePrefix("https://"),
            onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Links.VOICE_MODELS.toUri())) }
        )
    },
)

private fun VoiceModel.languageNames() = languages.joinToString(", ") {
    Locale.forLanguageTag(it).displayName.replaceFirstChar { char -> char.uppercase() }
}

@Composable
private fun ModelsPreference(setting: Setting) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var models by remember { mutableStateOf(VoiceModels.added(ctx)) }
    var isAdding by remember { mutableStateOf(false) }
    var toDelete: VoiceModel? by remember { mutableStateOf(null) }
    val picker = filePicker { uri ->
        isAdding = true
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                try {
                    val input = ctx.contentResolver.openInputStream(uri) ?: throw java.io.IOException("can't open the file")
                    ctx.getString(R.string.voice_model_added, input.use { VoiceModels.add(ctx, it) }.languageNames())
                } catch (e: java.io.IOException) {
                    Log.w("VoiceScreen", "can't add a model", e)
                    ctx.getString(R.string.voice_model_wrong, e.message.orEmpty())
                }
            }
            models = VoiceModels.added(ctx)
            isAdding = false
            Toast.makeText(ctx, message, Toast.LENGTH_LONG).show()
        }
    }
    models.forEach { model ->
        Preference(
            name = model.languageNames(),
            description = stringResource(R.string.voice_model_delete_summary),
            onClick = { toDelete = model }
        )
    }
    Preference(
        name = setting.title,
        description = setting.description,
        onClick = {
            if (!isAdding)
                picker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"))
        }
    ) { if (isAdding) CircularProgressIndicator(Modifier.size(24.dp)) }
    toDelete?.let { model ->
        ConfirmationDialog(
            onDismissRequest = { toDelete = null },
            onConfirmed = {
                model.file?.delete()
                models = VoiceModels.added(ctx)
            },
            title = { Text(stringResource(R.string.voice_model_delete)) },
            content = { Text(model.languageNames()) }
        )
    }
}
