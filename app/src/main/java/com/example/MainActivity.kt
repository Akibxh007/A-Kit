package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.core.CrashLoopBreaker
import com.example.core.LocaleManagerHelper
import com.example.data.ThemePreferencesRepository
import com.example.feature.drop.DropUrlParser
import com.example.feature.power.PowerMonitorService

class MainActivity : ComponentActivity() {

    private lateinit var preferencesRepository: ThemePreferencesRepository
    private var pendingDropUrl by mutableStateOf<String?>(null)
    private var pendingOpenPowerTab by mutableStateOf(false)
    private var pendingOpenUpdateDialog by mutableStateOf(false)
    private var pendingOpenFastP2pShare by mutableStateOf(false)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManagerHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Install AndroidX SplashScreen before super.onCreate so cold start renders pure #000000 immediately
        runCatching { installSplashScreen() }
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }

        // Track startup_attempt_count & crash-loop auto-recovery ONLY on fresh foreground Activity
        // launches so headless background wakeups never wipe user preferences.
        if (savedInstanceState == null) {
            runCatching {
                CrashLoopBreaker.checkAndRecordForegroundLaunch(applicationContext)
            }
        }

        preferencesRepository = ThemePreferencesRepository(applicationContext)
        pendingDropUrl = runCatching { extractDropUrl(intent) }.getOrNull()
        pendingOpenPowerTab = runCatching {
            intent?.getBooleanExtra(EXTRA_OPEN_POWER_TAB, false) == true
        }.getOrDefault(false)
        pendingOpenUpdateDialog = runCatching {
            intent?.getBooleanExtra(EXTRA_OPEN_UPDATE_DIALOG, false) == true
        }.getOrDefault(false)
        pendingOpenFastP2pShare = runCatching {
            intent?.getBooleanExtra(EXTRA_OPEN_FAST_P2P_SHARE, false) == true
        }.getOrDefault(false)

        // Render initial Compose frame immediately (< 150ms); all IO, DataStore, and service starts run async
        setContent {
            AKitApp(
                preferencesRepository = preferencesRepository,
                incomingDropUrl = pendingDropUrl,
                onConsumeIncomingDropUrl = { pendingDropUrl = null },
                openPowerTabRequested = pendingOpenPowerTab,
                onConsumeOpenPowerTabRequest = { pendingOpenPowerTab = false },
                openUpdateDialogRequested = pendingOpenUpdateDialog,
                onConsumeOpenUpdateDialogRequest = { pendingOpenUpdateDialog = false },
                openFastP2pShareRequested = pendingOpenFastP2pShare,
                onConsumeOpenFastP2pShare = { pendingOpenFastP2pShare = false },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        PowerMonitorService.setAppForeground(true)
    }

    override fun onPause() {
        PowerMonitorService.setAppForeground(false)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        runCatching {
            extractDropUrl(intent)?.let { url ->
                pendingDropUrl = url
            }
            if (intent.getBooleanExtra(EXTRA_OPEN_POWER_TAB, false)) {
                pendingOpenPowerTab = true
            }
            if (intent.getBooleanExtra(EXTRA_OPEN_UPDATE_DIALOG, false)) {
                pendingOpenUpdateDialog = true
            }
            if (intent.getBooleanExtra(EXTRA_OPEN_FAST_P2P_SHARE, false)) {
                pendingOpenFastP2pShare = true
            }
        }
    }

    private fun extractDropUrl(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val raw = intent.dataString ?: return null
        return runCatching {
            if (DropUrlParser.parseQrPayload(raw) != null) raw else null
        }.getOrNull()
    }

    companion object {
        const val EXTRA_OPEN_POWER_TAB = "extra_open_power_tab"
        const val EXTRA_OPEN_UPDATE_DIALOG = "extra_open_update_dialog"
        const val EXTRA_OPEN_FAST_P2P_SHARE = "extra_open_fast_p2p_share"
    }
}
