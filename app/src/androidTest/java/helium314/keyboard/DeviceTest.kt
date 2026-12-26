// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.RichInputMethodManager
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.getEnabledToolbarKeys
import helium314.keyboard.latin.utils.locale
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.voice.VoiceModels
import helium314.keyboard.latin.voice.VoiceSession
import helium314.keyboard.latin.voice.VoiceTranscript
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.SettingsDestination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.hypot

/** Uses the real keyboard on a device or an emulator. Screenshots are left in [SCREENSHOTS]. */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val switcher get() = KeyboardSwitcher.getInstance()
    private var activity: Activity? = null

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes().decodeToString() }

    private fun screenshot(name: String) {
        SystemClock.sleep(700) // animations
        shell("mkdir -p $SCREENSHOTS")
        shell("screencap -p $SCREENSHOTS/$name.png")
    }

    private fun waitFor(what: String, seconds: Int = 20, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + seconds * 1000
        while (SystemClock.elapsedRealtime() < end) {
            var isDone = false
            instrumentation.runOnMainSync { isDone = condition() }
            if (isDone) return
            SystemClock.sleep(100)
        }
        screenshot("failed-${what.replace(' ', '-')}")
        throw AssertionError("Waited too long for: $what")
    }

    private fun openField(language: String): TryActivity {
        val ime = "${context.packageName}/${LatinIME::class.java.name}"
        shell("ime enable $ime")
        shell("ime set $ime")
        instrumentation.runOnMainSync {
            val subtype = SubtypeSettings.getResourceSubtypesForLocale(Locale.forLanguageTag(language)).first()
            SubtypeSettings.addEnabledSubtype(context.prefs(), subtype)
            SubtypeSettings.setSelectedSubtype(context.prefs(), subtype)
        }
        val opened = instrumentation.startActivitySync(
            Intent(context, TryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as TryActivity
        activity = opened
        waitFor("the keyboard") { switcher.mainKeyboardView?.isShown == true && switcher.keyboard != null }
        instrumentation.runOnMainSync {
            val latinIme = switcher.mainKeyboardView!!.let { LatinImeHolder.find(switcher) }
            SubtypeSettings.getEnabledSubtypes(false).first { it.locale().toLanguageTag() == language }
                .let { latinIme.switchToSubtype(it) }
        }
        waitFor("the layout for $language") {
            RichInputMethodManager.getInstance().currentSubtypeLocale.toLanguageTag() == language
                    && switcher.keyboard?.mId?.subtype?.locale?.toLanguageTag() == language
        }
        SystemClock.sleep(1000)
        return opened
    }

    @After fun close() {
        activity?.finish()
        shell("cmd uimode night no")
    }

    private fun inject(action: Int, x: Float, y: Float, start: Long) {
        val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        assertTrue(instrumentation.uiAutomation.injectInputEvent(event, true))
        event.recycle()
    }

    private fun tap(x: Float, y: Float) {
        val start = SystemClock.uptimeMillis()
        inject(MotionEvent.ACTION_DOWN, x, y, start)
        SystemClock.sleep(40)
        inject(MotionEvent.ACTION_UP, x, y, start)
        SystemClock.sleep(80)
    }

    private fun View.center(): Pair<Float, Float> {
        val position = IntArray(2)
        getLocationOnScreen(position)
        return position[0] + width / 2f to position[1] + height / 2f
    }

    private fun keyCenter(code: Int): Pair<Float, Float> {
        val view = switcher.mainKeyboardView!!
        val key = switcher.keyboard!!.sortedKeys.first { it.code == code || Character.toLowerCase(it.code) == code }
        val position = IntArray(2)
        view.getLocationOnScreen(position)
        return position[0] + view.paddingLeft + key.x + key.width / 2f to position[1] + view.paddingTop + key.y + key.height / 2f
    }

    private fun tapKey(code: Int) = keyCenter(code).let { (x, y) -> tap(x, y) }

    private fun glide(word: String) {
        val corners = word.map { keyCenter(it.code) }
        val start = SystemClock.uptimeMillis()
        inject(MotionEvent.ACTION_DOWN, corners[0].first, corners[0].second, start)
        corners.zipWithNext().forEach { (a, b) ->
            val steps = (hypot(b.first - a.first, b.second - a.second) / 25).toInt().coerceAtLeast(1)
            for (i in 1..steps) {
                inject(MotionEvent.ACTION_MOVE, a.first + (b.first - a.first) * i / steps, a.second + (b.second - a.second) * i / steps, start)
                SystemClock.sleep(8)
            }
        }
        inject(MotionEvent.ACTION_UP, corners.last().first, corners.last().second, start)
    }

    private fun TryActivity.waitForText(expected: String) = waitFor("text $expected") { field.text.toString() == expected }

    @Test fun typesAndGlidesInRussian() {
        val activity = openField("ru")
        screenshot("russian")
        glide("привет")
        activity.waitForText("Привет")
        screenshot("russian-glide")
        glide("клавиатура")
        activity.waitForText("Привет клавиатура")
        tapKey(KeyCode.DELETE)
        waitFor("deleting") { activity.field.text.length < "Привет клавиатура".length }
    }

    @Test fun typesAndGlidesInEnglish() {
        val activity = openField("en-US")
        "hello".forEach { tapKey(it.code) }
        tapKey(' '.code)
        activity.waitForText("Hello ")
        glide("keyboard")
        activity.waitForText("Hello keyboard")
        screenshot("english")
    }

    @Test fun glidesInUkrainian() {
        val activity = openField("uk")
        glide("дякую")
        // the dictionary is huge, reading it for the first time takes long on an emulator
        SystemClock.sleep(5000)
        if (activity.field.text.isEmpty()) {
            waitFor("ukrainian words", 90) { !GlideWorker.isBusy() }
            glide("дякую")
        }
        activity.waitForText("Дякую")
    }

    /** Long press on a Russian letter offers the Ukrainian one first. */
    @Test fun ukrainianLettersOnRussianLayout() {
        val activity = openField("ru")
        var expected = ""
        for ((key, letter) in listOf('ы' to 'і', 'э' to 'є', 'х' to 'ъ', 'и' to 'і')) {
            val (x, y) = keyCenter(key.code)
            val start = SystemClock.uptimeMillis()
            inject(MotionEvent.ACTION_DOWN, x, y, start)
            SystemClock.sleep(900)
            if (key == 'ы') screenshot("russian-popup")
            inject(MotionEvent.ACTION_UP, x, y, start)
            expected += letter
            waitFor("text $expected") { activity.field.text.toString().equals(expected, true) }
        }
    }

    @Test fun darkTheme() {
        shell("cmd uimode night yes")
        SystemClock.sleep(1500)
        openField("ru")
        screenshot("russian-dark")
    }

    @Test fun microphoneKey() {
        shell("pm grant ${context.packageName} ${Manifest.permission.RECORD_AUDIO}")
        val activity = openField("ru")
        var key: View? = null
        instrumentation.runOnMainSync {
            key = activity.window.decorView.let { switcher.mainKeyboardView!!.rootView }
                .findViewById<View>(R.id.pinned_keys).findViewWithTag(ToolbarKey.VOICE)
        }
        assertNotNull("no microphone key", key)
        assertTrue(key!!.isShown)
        val (x, y) = key.center()
        tap(x, y)
        waitFor("listening") { LatinImeHolder.isListening(switcher) }
        SystemClock.sleep(5000) // loading the model
        screenshot("voice")
        // typing stops the dictation
        tapKey('а'.code)
        waitFor("the end of listening") { !LatinImeHolder.isListening(switcher) }
        waitFor("typed letter") { activity.field.text.toString().endsWith("а", true) }
    }

    @Test fun settings() {
        val intent = Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity = instrumentation.startActivitySync(intent)
        SystemClock.sleep(2000)
        screenshot("settings")
        SettingsDestination.navigateTo(SettingsDestination.Voice)
        SystemClock.sleep(2000)
        screenshot("settings-voice")
    }

    private fun find(node: AccessibilityNodeInfo?, matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node == null || matches(node)) return node
        for (i in 0 until node.childCount) find(node.getChild(i), matches)?.let { return it }
        return null
    }

    /** Taps the control on the settings screen, [position] is a part of its width. */
    private fun tapControl(name: String, position: Float = 0.5f) {
        val bounds = Rect()
        val end = SystemClock.elapsedRealtime() + 10_000
        while (bounds.isEmpty && SystemClock.elapsedRealtime() < end) {
            SystemClock.sleep(300)
            // the slider has its name only as a description
            find(instrumentation.uiAutomation.rootInActiveWindow) {
                if (position == 0.5f) it.text?.toString() == name || it.contentDescription?.toString() == name
                else it.contentDescription?.toString() == name
            }?.getBoundsInScreen(bounds)
        }
        if (bounds.isEmpty) screenshot("failed-look")
        assertFalse("no $name on the screen", bounds.isEmpty)
        tap(bounds.left + bounds.width() * position, bounds.exactCenterY())
        SystemClock.sleep(500)
    }

    /** The model shows a change at once, the keyboard only after "Apply". */
    @Test fun look() {
        openField("ru")
        val oldHeight = switcher.keyboard!!.mOccupiedHeight
        assertFalse(switcher.keyboard!!.sortedKeys.any { it.code == '1'.code })
        activity?.finish()
        shell("cmd locale set-app-locales ${context.packageName} --locales ru")
        SystemClock.sleep(1000)
        val prefs = context.prefs()
        val before = prefs.all.toMap()
        try {
            val settings = instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            activity = settings
            fun string(id: Int) = settings.getString(id)
            tapControl(string(R.string.look_title))
            SystemClock.sleep(1000)
            screenshot("look")
            tapControl(string(R.string.look_height), 0.15f)
            tapControl(string(R.string.number_row))
            screenshot("look-size")
            tapControl(string(R.string.look_tab_buttons))
            tapControl(string(R.string.undo))
            screenshot("look-buttons")
            tapControl(string(R.string.look_tab_colors))
            screenshot("look-colors")
            assertEquals("changed before Apply", before, prefs.all.toMap())
            tapControl(string(R.string.look_apply))
            assertTrue(prefs.getBoolean(Settings.PREF_SHOW_NUMBER_ROW, false))
            assertFalse(getEnabledToolbarKeys(prefs).contains(ToolbarKey.UNDO))
            screenshot("look-applied")
            settings.finish()
            openField("ru")
            screenshot("russian-low-with-numbers")
            assertTrue("no number row", switcher.keyboard!!.sortedKeys.any { it.code == '1'.code })
            // five rows are lower than four were
            assertTrue("${switcher.keyboard!!.mOccupiedHeight} of $oldHeight", switcher.keyboard!!.mOccupiedHeight < oldHeight)
        } finally {
            shell("cmd locale set-app-locales ${context.packageName} --locales ")
            prefs.edit(true) {
                (prefs.all.keys - before.keys).forEach { remove(it) }
            }
            instrumentation.runOnMainSync { switcher.setThemeNeedsReload() }
        }
    }

    /** Recordings from FLEURS, see assets/speech/README.md */
    private fun recognize(language: String): String {
        val wav = instrumentation.context.assets.open("speech/$language.wav").use { it.readBytes() }
        val shorts = ByteBuffer.wrap(wav, 44, wav.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val samples = FloatArray(shorts.remaining()) { shorts.get(it) / 32768f }
        val (model, code) = VoiceModels.find(context, Locale.forLanguageTag(language))!!
        assertEquals(language, code)
        val start = SystemClock.elapsedRealtime()
        val events = VoiceSession.recognize(context, model, code, samples)
        val transcript = VoiceTranscript("", code)
        val text = events.joinToString("") { transcript.update(it).commit }
        shell("log -t ZefirTest '$language: ${SystemClock.elapsedRealtime() - start} ms for ${samples.size / 16} ms: ${text.replace("'", "")}'")
        return text
    }

    private fun assertContains(text: String, vararg words: String) =
        words.forEach { assertTrue("\"$it\" is not in \"$text\"", text.contains(it, true)) }

    @Test fun recognizesRussian() = assertContains(recognize("ru"), "первых случаях", "сезоне", "сообщено", "июле")
    @Test fun recognizesUkrainian() = assertContains(recognize("uk"), "релігія", "православне", "християнство")
    @Test fun recognizesEnglish() = assertContains(recognize("en"), "half an hour", "village")

    @Test fun hasNoInternetPermission() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertFalse(info.requestedPermissions!!.contains(Manifest.permission.INTERNET))
    }

    /** The service is not public, these tests need it only to change the language and to see the state. */
    private object LatinImeHolder {
        fun find(switcher: KeyboardSwitcher): LatinIME =
            KeyboardSwitcher::class.java.getDeclaredField("mLatinIME").apply { isAccessible = true }.get(switcher) as LatinIME

        fun isListening(switcher: KeyboardSwitcher): Boolean {
            val voice = LatinIME::class.java.getDeclaredField("mVoiceInput").apply { isAccessible = true }.get(find(switcher))
            return (voice as helium314.keyboard.latin.voice.VoiceInput).isActive
        }
    }

    private object GlideWorker {
        fun isBusy() = Thread.getAllStackTraces().any { (thread, stack) ->
            thread.name == "glide-words" && stack.any { it.className.contains("GlideTyping") }
        }
    }

    private companion object {
        const val SCREENSHOTS = "/data/local/tmp/screenshots"
    }
}
