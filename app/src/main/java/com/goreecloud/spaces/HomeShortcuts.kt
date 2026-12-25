package com.goreecloud.spaces

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Bundle
import android.widget.Toast

/** Buttons on the home screen. The home screen asks before it adds one. */
internal class HomeShortcuts(private val context: Context) {
    private val manager = context.getSystemService(ShortcutManager::class.java)
    fun openApp(app: AppEntry): Boolean {
        check(context.role() == SpaceRole.OWNED_WORK && Guard.validPackage(app.pkg))
        val pm = context.packageManager
        val icon = pm.getApplicationInfo(app.pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES).loadUnbadgedIcon(pm)
        return pin("open:${app.pkg}", app.label, Icon.createWithAdaptiveBitmap(icon.fullTile()), Intent(ShortcutActivity.OPEN).putExtra(ShortcutActivity.APP, app.pkg))
    }
    fun freezeGroup(): Boolean = pin("freeze-group", "Freeze", Icon.createWithResource(context, R.mipmap.freeze_group), Intent(ShortcutActivity.FREEZE))

    private fun pin(id: String, label: String, icon: Icon, intent: Intent): Boolean =
        manager.isRequestPinShortcutSupported && manager.requestPinShortcut(
            ShortcutInfo.Builder(context, id).setShortLabel(label).setIcon(icon).setIntent(intent.setClass(context, ShortcutActivity::class.java)).build(), null)
}

/** The whole square that a home screen expects before it cuts its own shape. */
private fun Drawable.fullTile(px: Int = 432): Bitmap {
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val edge = if (this is AdaptiveIconDrawable) 0 else px * 2 / 9
    val layers = if (this is AdaptiveIconDrawable) listOfNotNull(background, foreground) else { canvas.drawColor(Color.WHITE); listOf(this) }
    for (layer in layers) { layer.setBounds(edge, edge, px - edge, px - edge); layer.draw(canvas) }
    return bitmap
}

/** Runs one home-screen button and gets out of the way. Other apps cannot start it. */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val problem = try { run(); null } catch (_: RuntimeException) { "Android did not allow that. Open Spaces to see why." }
        if (problem != null) say(problem)
        val app = applicationContext
        kotlin.concurrent.thread { runCatching { FreezeWidget.refresh(app) } }
        finish()
    }
    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    private fun run() {
        val engine = ProfileEngine(this)
        when (intent.action) {
            FREEZE -> say(engine.freezeGroup().words())
            OPEN -> {
                val pkg = checkNotNull(intent.getStringExtra(APP))
                val app = engine.snapshot().apps.firstOrNull { it.pkg == pkg } ?: return say("That app is no longer in Work.")
                if (app.frozen) check(engine.freeze(pkg, false))
                startActivity(checkNotNull(packageManager.getLaunchIntentForPackage(pkg)))
            }
        }
    }
    internal companion object {
        const val OPEN = "com.goreecloud.spaces.action.OPEN"
        const val FREEZE = "com.goreecloud.spaces.action.FREEZE_GROUP"
        const val APP = "app"
    }
}
