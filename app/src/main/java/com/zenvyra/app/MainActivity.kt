package com.zenvyra.app

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import com.zenvyra.app.data.model.ImportRequests
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenvyra.app.ui.ZenvyraRoot
import com.zenvyra.app.ui.AppViewModel
import com.zenvyra.app.ui.AppViewModelFactory
import com.zenvyra.app.ui.theme.ZenvyraTheme
import com.zenvyra.app.util.AppShortcuts

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels {
        AppViewModelFactory((application as ZenvyraApp).container)
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* The foreground service still runs if notifications are denied. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (savedInstanceState == null) handleViewIntent(intent)
        AppShortcuts.publish(this)
        handleShortcutIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            ZenvyraTheme(themeMode = state.settings.themeMode) {
                ZenvyraRoot(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleViewIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun handleShortcutIntent(intent: Intent?) {
        when (intent?.action) {
            AppShortcuts.ACTION_CONNECT -> viewModel.connectHome()
            AppShortcuts.ACTION_DISCONNECT -> viewModel.disconnect()
            AppShortcuts.ACTION_DIAGNOSE -> {
                // Diagnose screen is opened via pending deep link in root if needed;
                // trigger run after navigation is available by flagging pending import-style state.
                viewModel.runDiagnose()
            }
        }
    }

    private fun handleViewIntent(intent: Intent?) {
        val data = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return
        ImportRequests.fromUri(data)?.let { (application as ZenvyraApp).container.pendingImport.value = it }
    }

    // The clipboard can only be read while the window has focus.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        val text = runCatching {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        }.getOrNull()
        viewModel.checkClipboard(text)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshVpnState()
    }
}
