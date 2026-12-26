// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.core.content.edit

/** A keyboard can't ask for a permission itself, an invisible activity does it. */
abstract class PermissionActivity : Activity() {
    protected abstract val permissions: Array<String>
    protected abstract val refusedPref: String
    /** shown when Android doesn't ask any more and only the settings of the app are left */
    protected abstract val deniedMessage: Int
    protected abstract fun isGranted(): Boolean
    protected abstract fun onGranted()
    protected open fun onRefused() {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || isGranted()) { // old versions grant it when the app is installed
            onGranted()
            finish()
        } else if (savedInstanceState == null) requestPermissions(permissions, 1)
    }

    @RequiresApi(Build.VERSION_CODES.M)
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (isGranted()) onGranted()
        else if (grantResults.isNotEmpty()) {
            onRefused()
            openSettingsIfNeeded()
        }
        finish()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun openSettingsIfNeeded() {
        if (shouldShowRequestPermissionRationale(permissions[0])) {
            prefs().edit { putBoolean(refusedPref, true) }
            return
        }
        // refused for the second time: Android doesn't show the question any more
        if (!prefs().getBoolean(refusedPref, false)) return
        Toast.makeText(this, deniedMessage, Toast.LENGTH_LONG).show()
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }
}
