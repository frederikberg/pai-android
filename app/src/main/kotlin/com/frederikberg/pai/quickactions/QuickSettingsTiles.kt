package com.frederikberg.pai.quickactions

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.Sign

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
                    Sign.Ultrafast.icon,
                ).takeIf { ultraFast },
                QuickSettingsTile(
                    NewTodoTileService::class.java,
                    R.string.quickactions_tile_todo,
                    Sign.NewTodo.icon,
                ),
                QuickSettingsTile(AlarmTileService::class.java, R.string.quickactions_tile_alarm, Sign.Alarm.icon),
            )
    }
}

/** How asking for the tiles ended. */
enum class TileAddResult { AllThere, Declined, Failed }

/** Asks Android for each of [tiles] that is not added yet, one after the other, until the person declines one. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@SuppressLint("WrongConstant")
fun addTiles(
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
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED,
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
            -> addTiles(context, tiles.drop(1), done)
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> done(TileAddResult.Declined)
            else -> done(TileAddResult.Failed)
        }
    }
}
