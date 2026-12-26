// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.PermissionActivity

class VoicePermissionActivity : PermissionActivity() {
    override val permissions = arrayOf(Manifest.permission.RECORD_AUDIO)
    override val refusedPref = "voice_permission_refused"
    override val deniedMessage = R.string.voice_permission_denied
    override fun isGranted() = ContextCompat.checkSelfPermission(this, permissions[0]) == PackageManager.PERMISSION_GRANTED
    override fun onGranted() = VoiceInput.startWhenShown()
}
