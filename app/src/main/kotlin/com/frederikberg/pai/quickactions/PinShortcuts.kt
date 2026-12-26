package com.frederikberg.pai.quickactions

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.quickactions.QuickAction
import com.frederikberg.pai.kit.quickactions.QuickItem
import com.frederikberg.pai.ui.theme.PaiTokens

/** Puts one tile on the home screen: a pinned shortcut that does what the tile does. */
object PinShortcuts {
    /** The intent a shortcut of [item] starts; null for what only the app itself can do. */
    fun intent(
        context: Context,
        item: QuickItem,
    ): Intent? {
        val link =
            when (item) {
                is QuickItem.Action -> item.action.link
                is QuickItem.Page -> "pai://todos/${item.page.key}"
                is QuickItem.Link -> return Intent(Intent.ACTION_VIEW, Uri.parse(item.link.url))
            } ?: return null
        return Intent(Intent.ACTION_VIEW, Uri.parse(link), context, MainActivity::class.java)
    }

    /** Asks the home screen to take it; false when it takes no shortcuts. The person confirms in the system's dialog. */
    fun pin(
        context: Context,
        item: QuickItem,
        look: TileLook,
    ): Boolean {
        val intent = intent(context, item) ?: return false
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val shortcut =
            ShortcutInfoCompat
                .Builder(context, "tile:${item.key}")
                .setShortLabel(label(context, item, look.title))
                .setIcon(icon(context, look))
                .setIntent(intent)
                .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    /** The action's own name; where the phone has an app of that name, with whose it is before it. */
    fun label(
        context: Context,
        item: QuickItem,
        title: String,
    ): String {
        val action = (item as? QuickItem.Action)?.action
        return if (action in PHONE_HAS_ITS_OWN) {
            context.getString(R.string.quickactions_pinned_own, title.replaceFirstChar(Char::lowercase))
        } else {
            title
        }
    }

    private val PHONE_HAS_ITS_OWN = setOf(QuickAction.Camera, QuickAction.Alarm, QuickAction.Weather)

    /** The tile's symbol on a pale disc of its hue, as the app's own long-press shortcuts are drawn. */
    private fun icon(
        context: Context,
        look: TileLook,
    ): IconCompat {
        val hue = PaiTokens.Light.hue(look.hue)
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(hue.container.toArgb())
        ContextCompat.getDrawable(context, look.icon)?.mutate()?.let { symbol ->
            symbol.setTint(hue.text.toArgb())
            val from = (SIZE - SYMBOL) / 2
            symbol.setBounds(from, from, from + SYMBOL, from + SYMBOL)
            symbol.draw(canvas)
        }
        return IconCompat.createWithAdaptiveBitmap(bitmap)
    }

    /** An adaptive icon is 108 units of which the middle 72 show; drawn at 4 pixels a unit. */
    private const val SIZE = 432
    private const val SYMBOL = 176
}
