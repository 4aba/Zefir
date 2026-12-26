// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.Manifest
import android.content.ClipDescription
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.PermissionActivity
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Copies new screenshots to the clipboard history. Works only after the user has turned it on and only while the keyboard is used.
 *  All other photos are left alone, the request to Android asks only for screenshots. */
class Screenshots(private val latinIME: LatinIME, private val onAdded: (ClipboardHistoryEntry) -> Unit) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var observer: ContentObserver? = null
    private var isChecking = false
    private var checkAgain = false

    /** Looks for new screenshots in the background, does nothing if it is turned off. */
    fun check() {
        val isEnabled = isEnabled(latinIME)
        observe(isEnabled)
        if (!isEnabled) return
        if (isChecking) {
            checkAgain = true
            return
        }
        isChecking = true
        scope.launch {
            try {
                do {
                    checkAgain = false
                    addNew()
                } while (checkAgain)
            } catch (e: Exception) {
                Log.w(TAG, "can't read screenshots", e) // e.g. the phone is still locked after a restart
            } finally {
                isChecking = false
            }
        }
    }

    fun stop() {
        observe(false)
        scope.cancel()
    }

    private fun observe(enable: Boolean) {
        if (enable == (observer != null)) return
        val resolver = latinIME.contentResolver
        observer?.let { resolver.unregisterContentObserver(it) }
        observer = null
        if (!enable) return
        val newObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            // a hidden keyboard finds the screenshot when it is shown
            override fun onChange(selfChange: Boolean) { if (latinIME.isInputViewShown) check() }
        }
        try {
            resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, newObserver)
            observer = newObserver
        } catch (e: SecurityException) {
            Log.w(TAG, "can't watch for screenshots", e)
        }
    }

    private suspend fun addNew() {
        val dao = ClipboardDao.getInstance(latinIME) ?: return
        val prefs = latinIME.prefs()
        val now = System.currentTimeMillis() / 1000
        val retention = Settings.getValues().mClipboardHistoryRetentionTime.toLong().coerceAtMost(MAX_AGE_MINUTES)
        val last = prefs.getLong(PREF_LAST_TIME, 0).takeIf { it <= now } ?: 0 // the clock may have been moved back
        val found = withContext(Dispatchers.IO) { find(latinIME, maxOf(last, now - retention * 60)) }
        for (screenshot in found) {
            val limit = prefs.getInt(Settings.PREF_CLIPBOARD_FILES_SIZE_LIMIT, Defaults.PREF_CLIPBOARD_FILES_SIZE_LIMIT) * 1000000L
            if (screenshot.size <= limit) {
                val description = ClipDescription(null, arrayOf(screenshot.mimeType))
                val file = withContext(Dispatchers.IO) { dao.prepareFile(screenshot.uri, description, latinIME, "temp_screenshot") }
                    ?: continue
                dao.addFile(screenshot.time * 1000, false, file, description, latinIME)?.let(onAdded)
            }
            prefs.edit { putLong(PREF_LAST_TIME, screenshot.time) }
        }
    }

    private class Screenshot(val uri: Uri, val time: Long, val mimeType: String, val size: Long)

    companion object {
        private const val TAG = "Screenshots"
        private const val PREF_LAST_TIME = "last_screenshot_time"
        private const val MAX_AGE_MINUTES = 60L
        private const val MAX_COUNT = 5

        val permission get() =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES
            else Manifest.permission.READ_EXTERNAL_STORAGE

        fun hasPermission(context: Context) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        /** The clipboard history has to accept images, too. */
        fun isPossible(context: Context) = context.prefs().getBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, Defaults.PREF_ENABLE_CLIPBOARD_HISTORY)
            && context.prefs().getBoolean(Settings.PREF_CLIPBOARD_USE_FILES, Defaults.PREF_CLIPBOARD_USE_FILES)

        fun isEnabled(context: Context) = isPossible(context) && hasPermission(context)
            && context.prefs().getBoolean(Settings.PREF_CLIPBOARD_SCREENSHOTS, Defaults.PREF_CLIPBOARD_SCREENSHOTS)

        /** Returns false if the user has to be asked for the permission first, the setting is changed after the answer. */
        fun enable(context: Context): Boolean {
            if (!hasPermission(context)) {
                context.startActivity(Intent(context, ScreenshotPermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return false
            }
            context.prefs().edit {
                putBoolean(Settings.PREF_CLIPBOARD_SCREENSHOTS, true)
                putBoolean(Settings.PREF_CLIPBOARD_SCREENSHOTS_OFFERED, true) // no offer after it is turned off again
            }
            return true
        }

        /** The newest screenshots after [since] (in seconds), oldest first. The folder has the same name on all phones. */
        private fun find(context: Context, since: Long): List<Screenshot> {
            val found = mutableListOf<Screenshot>()
            val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            @Suppress("DEPRECATION") // only opening files by this path is not allowed any more
            context.contentResolver.query(
                images,
                arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media.MIME_TYPE, MediaStore.Images.Media.SIZE),
                "${MediaStore.Images.Media.DATE_ADDED} > ? AND ${MediaStore.Images.Media.DATA} LIKE '%screenshot%'",
                arrayOf(since.toString()),
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use {
                while (it.moveToNext() && found.size < MAX_COUNT)
                    found.add(Screenshot(ContentUris.withAppendedId(images, it.getLong(0)), it.getLong(1), it.getString(2) ?: "image/png", it.getLong(3)))
            }
            return found.reversed()
        }
    }
}

class ScreenshotPermissionActivity : PermissionActivity() {
    // since Android 14 the user can allow only some photos, new screenshots are not among them
    override val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            arrayOf(Screenshots.permission, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        else arrayOf(Screenshots.permission)
    override val refusedPref = "screenshot_permission_refused"
    override val deniedMessage = R.string.screenshots_permission_denied
    override fun isGranted() = Screenshots.hasPermission(this)
    override fun onGranted() { Screenshots.enable(this) }
    override fun onRefused() {
        prefs().edit { putBoolean(Settings.PREF_CLIPBOARD_SCREENSHOTS, false) }
        Toast.makeText(this, R.string.screenshots_need_all, Toast.LENGTH_LONG).show()
    }
}
