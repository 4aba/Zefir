// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.R
import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.RichInputMethodManager
import helium314.keyboard.latin.settings.Settings
import java.util.Locale

/** Writes what the user says into the text field. Everything here happens on the main thread. */
class VoiceInput(private val context: Context, private val connection: RichInputConnection, private val host: Host) {
    interface Host {
        /** The word that is being typed has to be finished, suggestions must not be shown until [onVoiceEnded]. */
        fun onVoiceStarted()
        fun onVoiceEnded()
        fun showVoiceState(text: String, level: Float)
    }

    private var session: VoiceSession? = null
    private var transcript = VoiceTranscript("", "")
    private var partial = ""
    private var state = ""

    val isActive get() = session != null
    private var isFinishing = false

    /** Called when the microphone key is pressed. */
    fun toggle() {
        val session = session
        when {
            session == null -> start()
            isFinishing -> interrupt()
            else -> {
                isFinishing = true
                session.stop()
                showState(R.string.voice_finishing)
            }
        }
    }

    /** Stops at once and keeps the words that are already visible. */
    fun interrupt() {
        val session = session ?: return
        session.cancel()
        end()
    }

    private fun start() {
        if (!Settings.getValues().mShowsVoiceInputKey) return // password
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            context.startActivity(Intent(context, VoicePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val locale = RichInputMethodManager.getInstance().currentSubtypeLocale
        val (model, language) = VoiceModels.find(context, locale) ?: run {
            showMessage(context.getString(R.string.voice_no_model, locale.getDisplayLanguage(Locale.getDefault())))
            return
        }
        val newSession = VoiceSession(context.applicationContext, model, language, Listener())
        if (!newSession.start()) {
            showMessage(context.getString(R.string.voice_microphone_busy))
            return
        }
        session = newSession
        isFinishing = false
        partial = ""
        host.onVoiceStarted()
        transcript = VoiceTranscript(connection.getTextBeforeCursor(64, 0) ?: "", language)
        showState(R.string.voice_loading)
    }

    private fun end() {
        session = null
        isFinishing = false
        if (partial.isNotEmpty()) {
            connection.beginBatchEdit()
            connection.finishComposingText()
            connection.endBatchEdit()
            partial = ""
        }
        host.onVoiceEnded()
    }

    private fun showState(text: Int, level: Float = 0f) {
        state = context.getString(text)
        host.showVoiceState(state, level)
    }

    private fun showMessage(text: String) = KeyboardSwitcher.getInstance().showToast(text, false)

    private fun write(events: String) {
        val update = transcript.update(events)
        if (update.commit.isEmpty() && update.partial == partial) return
        connection.beginBatchEdit()
        if (update.commit.isNotEmpty()) {
            connection.commitText(update.commit, 1)
            partial = ""
        }
        if (update.partial != partial) connection.setComposingText(update.partial, 1)
        partial = update.partial
        connection.endBatchEdit()
    }

    /** Called when the cursor has moved. If it was the user, they want to do something else. */
    fun onUpdateSelection(oldStart: Int, newStart: Int, newEnd: Int, composingEnd: Int) {
        if (!isActive) return
        val isExpected = when {
            newStart != newEnd -> false
            composingEnd >= 0 -> newEnd == composingEnd
            // text without composing only grows, and late updates come in the right order
            partial.isEmpty() -> newStart >= oldStart || newStart == connection.expectedSelectionStart
            else -> true
        }
        if (!isExpected) interrupt()
    }

    /** The keyboard is visible: continue if the user has just allowed to use the microphone. */
    fun onShown() {
        if (!isActive && SystemClock.elapsedRealtime() < startUntil) {
            startUntil = 0
            start()
        }
    }

    private inner class Listener : VoiceSession.Listener {
        override fun onReady() {
            if (!isFinishing) showState(R.string.voice_listening)
        }

        override fun onLevel(level: Float) {
            if (!isFinishing) host.showVoiceState(state, level)
        }

        override fun onEvents(events: String) = write(events)

        override fun onEnd(error: String?) {
            end()
            if (error != null) showMessage(context.getString(R.string.voice_error, error))
        }
    }

    companion object {
        private var startUntil = 0L

        @JvmStatic
        val isAvailable get() = VoiceNative.isAvailable

        /** Start when the keyboard is shown again, but not if that happens much later. */
        internal fun startWhenShown() {
            startUntil = SystemClock.elapsedRealtime() + 3000
        }
    }
}
