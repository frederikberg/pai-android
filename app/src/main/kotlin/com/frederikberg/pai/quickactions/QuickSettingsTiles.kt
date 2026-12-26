package com.frederikberg.pai.quickactions

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.edit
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
                QuickSettingsTile(
                    QuickActionsTileService::class.java,
                    R.string.quickactions_tile_quickactions,
                    Sign.QuickActions.icon,
                ),
                QuickSettingsTile(AlarmTileService::class.java, R.string.quickactions_tile_alarm, Sign.Alarm.icon),
            )
    }
}

/** Which of the tiles stand in the person's Quick Settings, as Android last told: it cannot be asked. */
object AddedTiles {
    private const val PREFS = "pai_tiles"

    fun set(
        context: Context,
        service: Class<out LinkTileService>,
        added: Boolean,
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(service.simpleName, added) }
    }

    fun all(
        context: Context,
        tiles: List<QuickSettingsTile>,
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return tiles.all { prefs.getBoolean(it.service.simpleName, false) }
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
            -> {
                AddedTiles.set(context, tile.service, true)
                addTiles(context, tiles.drop(1), done)
            }
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> done(TileAddResult.Declined)
            else -> done(TileAddResult.Failed)
        }
    }
}
