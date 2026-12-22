package com.hg8145v5.manager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hg8145v5.manager.data.LimitService
import com.hg8145v5.manager.ui.OnuApp
import com.hg8145v5.manager.ui.OnuTheme
import com.hg8145v5.manager.vm.RouterViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 13+: the background watcher's notification needs one OK from the user.
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 71)
        }
        enableEdgeToEdge()
        setContent {
            val vm: RouterViewModel = viewModel()
            val dark = when (vm.themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            OnuTheme(dark = dark, lang = vm.lang) {
                val dir = if (vm.lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
                CompositionLocalProvider(LocalLayoutDirection provides dir) {
                    OnuApp(vm)
                }
            }
        }
    }

    /** The watcher stands down while the app is on screen — it polls the router itself then. */
    override fun onResume() {
        super.onResume()
        LimitService.appVisible = true
    }

    override fun onPause() {
        LimitService.appVisible = false
        super.onPause()
    }
}
