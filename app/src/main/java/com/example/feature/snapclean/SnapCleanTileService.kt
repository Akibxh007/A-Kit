package com.example.feature.snapclean

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.R
import com.example.core.AKitCoroutineGuards
import com.example.core.BootReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Native Android Quick Settings tile synced with SnapClean Auto-Watch.
 * One tap toggles Auto-Watch preference and immediately starts/stops [SnapCleanWatcherService].
 */
class SnapCleanTileService : TileService() {

    private var tileScope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "SnapCleanTileService")

    override fun onStartListening() {
        super.onStartListening()
        if (!isScopeAlive()) {
            tileScope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "SnapCleanTileService")
        }
        tileScope.launch {
            val enabled = runCatching {
                SnapCleanRepository(applicationContext).getSettingsOnce().autoWatchEnabled
            }.getOrDefault(false)
            updateTileUi(enabled)
        }
    }

    override fun onClick() {
        super.onClick()
        if (!isScopeAlive()) {
            tileScope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "SnapCleanTileService")
        }
        tileScope.launch {
            val app = applicationContext
            val repo = SnapCleanRepository(app)
            val current = runCatching { repo.getSettingsOnce().autoWatchEnabled }.getOrDefault(false)
            val next = !current
            runCatching { repo.setAutoWatchEnabled(next) }
            if (next) {
                runCatching { SnapCleanWatcherService.start(app) }
            } else {
                runCatching { SnapCleanWatcherService.stop(app) }
            }
            val missingPerm = next && !BootReceiver.hasMediaPermission(app)
            updateTileUi(enabled = next, missingPermission = missingPerm)
        }
    }

    override fun onDestroy() {
        runCatching { tileScope.cancel() }
        super.onDestroy()
    }

    private fun isScopeAlive(): Boolean =
        runCatching { tileScope.coroutineContext[kotlinx.coroutines.Job]?.isActive == true }.getOrDefault(false)

    private fun updateTileUi(enabled: Boolean, missingPermission: Boolean = false) {
        val tile = qsTile ?: return
        runCatching {
            tile.label = getString(R.string.qs_tile_snapclean_label)
            tile.state = if (enabled && !missingPermission) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = when {
                    missingPermission -> getString(R.string.qs_tile_state_perm)
                    enabled -> getString(R.string.qs_tile_state_on)
                    else -> getString(R.string.qs_tile_state_off)
                }
            }
            tile.updateTile()
        }
    }
}
