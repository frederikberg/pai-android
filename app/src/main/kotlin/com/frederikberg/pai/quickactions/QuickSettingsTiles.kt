package com.frederikberg.pai.quickactions

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import com.frederikberg.pai.R

/** One of the app's tiles of Android's Quick Settings, as the request to add it names it. */
data class QuickSettingsTile(
    val service: Class<out LinkTileService>,
    val label: Int,
    val icon: Int,
) {
    companion object {
        /** The tiles to offer; Ultra-fast only while the server offers it. */
        fun offered(ultraFast: Boolean): List<QuickSettingsTile> =
            listOfNotNull(
                QuickSettingsTile(
                    UltraFastTileService::class.java,
                    R.string.quickactions_tile_ultrafast,
                    R.drawable.ic_bolt,
                ).takeIf { ultraFast },
                QuickSettingsTile(
                    NewTodoTileService::class.java,
                    R.string.quickactions_tile_todo,
                    R.drawable.ic_add_task,
                ),
                QuickSettingsTile(AlarmTileService::class.java, R.string.quickactions_tile_alarm, R.drawable.ic_alarm),
            )
    }
}

/** How asking for the tiles ended. */
enum class TileAddResult { Added, AllThere, Declined, Failed }

/** Asks Android to add the first of [tiles] that is not added yet; the system says which are. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@SuppressLint("WrongConstant")
fun addNextTile(
    context: Context,
    tiles: List<QuickSettingsTile>,
    done: (TileAddResult) -> Unit,
) {
    val tile = tiles.firstOrNull() ?: return done(TileAddResult.AllThere)
    context.getSystemService(StatusBarManager::class.java).requestAddTileService(
        ComponentName(context, tile.service),
        context.getString(tile.label),
        Icon.createWithResource(context, tile.icon),
        context.mainExecutor,
    ) { result ->
        when (result) {
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> addNextTile(context, tiles.drop(1), done)
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> done(TileAddResult.Added)
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> done(TileAddResult.Declined)
            else -> done(TileAddResult.Failed)
        }
    }
}
