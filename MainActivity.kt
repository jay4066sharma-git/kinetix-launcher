package com.kinetix.funtouchlauncher

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import com.kinetix.funtouchlauncher.data.InstalledAppsRepository
import com.kinetix.funtouchlauncher.security.VaultSecurityManager
import com.kinetix.funtouchlauncher.ui.LauncherScreen

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appsRepo = InstalledAppsRepository(applicationContext)
        val security = VaultSecurityManager(applicationContext)

        setContent {
            val darkTheme = isSystemInDarkTheme()
            val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (darkTheme) darkColorScheme() else lightColorScheme()
            }

            MaterialTheme(colorScheme = colorScheme) {
                LauncherScreen(
                    activity = this,
                    appsRepo = appsRepo,
                    security = security
                )
            }
        }
    }
}
