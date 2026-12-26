package com.frederikberg.pai.quickactions

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.service.quicksettings.TileService
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.R

/** A tile of Android's Quick Settings that opens one place of the app; it holds no state and is never "on". */
abstract class LinkTileService(
    private val link: String,
) : TileService() {
    override fun onTileAdded() {
        super.onTileAdded()
        AddedTiles.set(this, javaClass, true)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        AddedTiles.set(this, javaClass, false)
    }

    override fun onStartListening() {
        super.onStartListening()
        // Android shows its own tiles under the same words, so a second line says whose this one is.
        val tile = qsTile ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(R.string.quickactions_tile_owner)
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        // Behind the lock screen the app opens once the phone is unlocked.
        if (isLocked) unlockAndRun(::open) else open()
    }

    private fun open() {
        val intent =
            Intent(Intent.ACTION_VIEW, Uri.parse(link), this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            openBelow34(intent)
        }
    }

    /** The only call older Androids have; it throws on newer ones. */
    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openBelow34(intent: Intent) = startActivityAndCollapse(intent)
}

class UltraFastTileService : LinkTileService("pai://createsession/ultrafast")

class NewTodoTileService : LinkTileService("pai://todos/add")

class QuickActionsTileService : LinkTileService("pai://quickactions")

class AlarmTileService : LinkTileService("pai://alarm/new")
