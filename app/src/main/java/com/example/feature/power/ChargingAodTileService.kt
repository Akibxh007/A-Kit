package com.example.feature.power

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.R
import com.example.core.AKitCoroutineGuards
import com.example.data.ThemePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Native Android Quick Settings tile synced with the Auto-Launch Charging AOD preference.
 * One tap toggles Charging AOD plug-in auto-launch and immediately updates the tile state/subtitle.
 */
class ChargingAodTileService : TileService() {

    private var tileScope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "ChargingAodTileService")

    override fun onStartListening() {
        super.onStartListening()
        if (!isScopeAlive()) {
            tileScope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "ChargingAodTileService")
        }
        tileScope.launch {
            val enabled = runCatching {
                ThemePreferencesRepository(applicationContext).preferencesFlow.first().autoLaunchAodOnPlugIn
            }.getOrDefault(PowerTelemetryEngine.isAutoLaunchAodEnabled)
            updateTileUi(enabled)
        }
    }

    override fun onClick() {
        super.onClick()
        if (!isScopeAlive()) {
            tileScope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "ChargingAodTileService")
        }
        tileScope.launch {
            val repo = ThemePreferencesRepository(applicationContext)
            val current = runCatching { repo.preferencesFlow.first().autoLaunchAodOnPlugIn }
                .getOrDefault(PowerTelemetryEngine.isAutoLaunchAodEnabled)
            val next = !current
            runCatching { repo.setAutoLaunchAodOnPlugIn(next) }
            runCatching { PowerTelemetryEngine.ensureInitialized(applicationContext) }
            PowerTelemetryEngine.setAutoLaunchAodOnPlugIn(enabled = next, syncService = true)
            updateTileUi(next)
        }
    }

    override fun onDestroy() {
        runCatching { tileScope.cancel() }
        super.onDestroy()
    }

    private fun isScopeAlive(): Boolean =
        runCatching { tileScope.coroutineContext[kotlinx.coroutines.Job]?.isActive == true }.getOrDefault(false)

    private fun updateTileUi(enabled: Boolean) {
        val tile = qsTile ?: return
        runCatching {
            tile.label = getString(R.string.qs_tile_charging_aod_label)
            tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = getString(if (enabled) R.string.qs_tile_state_on else R.string.qs_tile_state_off)
            }
            tile.updateTile()
        }
    }
}
