package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Transparent Activity invoked from ComposeKeyboardService when runtime
 * permissions (e.g. RECORD_AUDIO) are required. InputMethodService cannot
 * show permission request dialogs directly.
 */
class PermissionActivity : ComponentActivity() {

    private val requestAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            onPermissionGranted?.invoke()
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val permission = intent.getStringExtra(EXTRA_PERMISSION) ?: Manifest.permission.RECORD_AUDIO
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            onPermissionGranted?.invoke()
            finish()
        } else {
            requestAudioPermissionLauncher.launch(permission)
        }
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_PERMISSION = "extra_permission"
        var onPermissionGranted: (() -> Unit)? = null

        fun requestRecordAudio(context: Context, onGranted: (() -> Unit)? = null) {
            onPermissionGranted = onGranted
            val intent = Intent(context, PermissionActivity::class.java).apply {
                putExtra(EXTRA_PERMISSION, Manifest.permission.RECORD_AUDIO)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            context.startActivity(intent)
        }

        fun hasRecordAudioPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
}
