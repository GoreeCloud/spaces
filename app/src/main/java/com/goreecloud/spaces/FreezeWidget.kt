package com.goreecloud.spaces

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews

/** What the widget says. It never holds a name, and holds apps only if the person allowed their icons. */
internal class WidgetState(val total: Int, val active: Int, val icons: List<String> = emptyList()) {
    val empty get() = total == 0
    val frozen get() = total > 0 && active == 0
    val title get() = if (frozen) "All frozen" else "Freeze group"
    val text get() = when {
        empty -> "No apps chosen yet"
        frozen -> if (total == 1) "1 app is resting" else "$total apps are resting"
        else -> if (active == 1) "1 app is active" else "$active apps are active"
    }
    val button get() = if (empty) "Choose apps" else if (frozen) "Thaw" else "Freeze"
    /** All the words there is room for when the widget is small. */
    val short get() = if (empty) "Choose" else if (frozen) "$total frozen" else "Freeze $active"
    /** For a screen reader, where the small widget is one button. */
    val spoken get() = if (empty) "Choose apps for the freeze group" else "$text. $button the group"
}

/** Freezes or thaws the group from the home screen. Only Work has it, because only Work can freeze. */
class FreezeWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            FREEZE -> briefly { ProfileEngine(context).freezeGroup(); refresh(context) }
            THAW -> briefly { ProfileEngine(context).thawGroup(); refresh(context) }
            else -> super.onReceive(context, intent)
        }
    }
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = briefly { refresh(context) }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = briefly { refresh(context) }

    internal companion object {
        const val FREEZE = "com.goreecloud.spaces.action.WIDGET_FREEZE"
        const val THAW = "com.goreecloud.spaces.action.WIDGET_THAW"
        private const val WIDE = 250f
        private const val TALL = 150f

        /** Offers the widget in Work only, and lets the home screen in Personal show it. */
        fun follow(context: Context) {
            if (context.role() != SpaceRole.OWNED_WORK) return
            context.packageManager.setComponentEnabledSetting(ComponentName(context, FreezeWidget::class.java),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            context.policy().addCrossProfileWidgetProvider(context.admin(), context.packageName)
        }
        fun pin(context: Context): Boolean = context.getSystemService(AppWidgetManager::class.java)
            .let { it.isRequestPinAppWidgetSupported && it.requestPinAppWidget(ComponentName(context, FreezeWidget::class.java), null, null) }

        fun refresh(context: Context) {
            if (context.role() != SpaceRole.OWNED_WORK) return
            val manager = context.getSystemService(AppWidgetManager::class.java)
            val ids = manager.getAppWidgetIds(ComponentName(context, FreezeWidget::class.java))
            if (ids.isEmpty()) return
            val state = ProfileEngine(context).widgetState()
            for (id in ids) manager.updateAppWidget(id, if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(
                SizeF(110f, 110f) to small(context, state), SizeF(WIDE, 110f) to low(context, state), SizeF(WIDE, TALL) to wide(context, state)))
            else manager.getAppWidgetOptions(id).let {
                val height = it.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160)
                if (it.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) < WIDE) small(context, state) else if (height < TALL) low(context, state) else wide(context, state)
            })
        }

        fun small(context: Context, state: WidgetState) = RemoteViews(context.packageName, R.layout.widget_small).apply {
            setInt(android.R.id.background, "setBackgroundResource", if (state.frozen) R.drawable.widget_ice else R.drawable.widget_slate)
            setImageViewResource(R.id.widget_art, if (state.empty) R.drawable.widget_empty else if (state.frozen) R.drawable.widget_flake_white else R.drawable.widget_flake_ice)
            setTextViewText(R.id.widget_text, state.short)
            setTextColor(R.id.widget_text, context.getColor(if (state.frozen) R.color.widget_on_ice else R.color.widget_on_slate))
            setContentDescription(android.R.id.background, state.spoken)
            setOnClickPendingIntent(android.R.id.background, action(context, state))
        }

        private fun RemoteViews.words(context: Context, state: WidgetState) {
            setInt(android.R.id.background, "setBackgroundResource", if (state.frozen) R.drawable.widget_ice else R.drawable.widget_slate)
            setTextViewText(R.id.widget_title, state.title)
            setTextColor(R.id.widget_title, context.getColor(if (state.frozen) R.color.widget_on_ice else R.color.widget_on_slate))
            setTextViewText(R.id.widget_text, state.text)
            setTextColor(R.id.widget_text, context.getColor(if (state.frozen) R.color.widget_soft_on_ice else R.color.widget_soft_on_slate))
            setContentDescription(R.id.widget_button, if (state.empty) "Choose apps" else "${state.button} the group")
            setOnClickPendingIntent(R.id.widget_button, action(context, state))
            setOnClickPendingIntent(android.R.id.background, open(context))
        }
        private fun glyph(state: WidgetState) = if (state.empty) R.drawable.widget_add else if (state.frozen) R.drawable.widget_sun else R.drawable.widget_snow

        fun low(context: Context, state: WidgetState) = RemoteViews(context.packageName, R.layout.widget_low).apply {
            words(context, state)
            setInt(R.id.widget_button, "setBackgroundResource", if (state.empty) R.drawable.widget_round_green else if (state.frozen) R.drawable.widget_round_dark else R.drawable.widget_round_ice)
            setImageViewResource(R.id.widget_button, glyph(state))
        }

        fun wide(context: Context, state: WidgetState) = RemoteViews(context.packageName, R.layout.widget_wide).apply {
            words(context, state)
            val stack = if (state.icons.isEmpty()) null else runCatching { stack(context, state) }.getOrNull()
            setViewVisibility(R.id.widget_art, if (state.empty || stack != null) View.GONE else View.VISIBLE)
            setImageViewResource(R.id.widget_art, if (state.frozen) R.drawable.widget_flake_white else R.drawable.widget_flake_ice)
            setViewVisibility(R.id.widget_empty, if (state.empty) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.widget_apps, if (stack != null) View.VISIBLE else View.GONE)
            if (stack != null) setImageViewBitmap(R.id.widget_apps, stack)
            setInt(R.id.widget_button, "setBackgroundResource", if (state.empty) R.drawable.widget_button_green else if (state.frozen) R.drawable.widget_button_dark else R.drawable.widget_button_ice)
            setImageViewResource(R.id.widget_button_icon, glyph(state))
            setTextViewText(R.id.widget_button_text, state.button)
            setTextColor(R.id.widget_button_text, context.getColor(if (state.empty) R.color.widget_on_green else if (state.frozen) R.color.widget_on_slate else R.color.widget_on_ice))
        }

        private fun action(context: Context, state: WidgetState): PendingIntent = if (state.empty) open(context) else
            PendingIntent.getBroadcast(context, 0, Intent(if (state.frozen) THAW else FREEZE).setClass(context, FreezeWidget::class.java), PendingIntent.FLAG_IMMUTABLE)
        private fun open(context: Context): PendingIntent = PendingIntent.getActivity(context, 0, Intent(MainActivity.FREEZING).setClass(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)

        /** Up to three app icons, each cut out from the one below it. */
        private fun stack(context: Context, state: WidgetState): Bitmap {
            val unit = context.resources.displayMetrics.density
            val side = 50 * unit; val rim = 3 * unit; val step = 44 * unit
            val shown = state.icons.take(3)
            val bitmap = Bitmap.createBitmap((side + 2 * rim + step * (shown.size - 1)).toInt(), (side + 2 * rim).toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val pm = context.packageManager
            val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(if (state.frozen) R.color.widget_ice else R.color.widget_slate) }
            shown.forEachIndexed { i, pkg ->
                val left = i * step
                canvas.drawRoundRect(RectF(left, 0f, left + side + 2 * rim, side + 2 * rim), 20 * unit, 20 * unit, edge)
                val icon = pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES).loadUnbadgedIcon(pm).tile(side.toInt())
                canvas.save()
                canvas.clipPath(Path().apply { addRoundRect(RectF(left + rim, rim, left + rim + side, rim + side), side / 3, side / 3, Path.Direction.CW) })
                canvas.drawBitmap(icon, left + rim, rim, null)
                canvas.restore()
            }
            return bitmap
        }
    }
}
