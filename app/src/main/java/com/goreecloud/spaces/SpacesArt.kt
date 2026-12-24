package com.goreecloud.spaces

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as BitmapCanvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One family of original line glyphs, drawn on a 24-unit grid. Each shows what its control does. */
internal object Glyphs {
    private fun line(name: String, data: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            PathParser().parsePathString(data).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()

    val person = line("person", "M12 12a3.8 3.8 0 1 0 0 -7.6 3.8 3.8 0 0 0 0 7.6zM4.8 20c0.8 -3.6 3.6 -5.6 7.2 -5.6s6.4 2 7.2 5.6")
    val briefcase = line("briefcase", "M4 8h16v11H4zM9 8V5.5h6V8M4 13h16")
    val freeze = line("freeze", "M12 3v18M4.2 7.5l15.6 9M19.8 7.5l-15.6 9M9.5 4.5L12 7l2.5 -2.5M9.5 19.5L12 17l2.5 2.5")
    val search = line("search", "M11 18a7 7 0 1 0 0 -14 7 7 0 0 0 0 14zM20 20l-4 -4")
    val settings = line("settings", "M4 7h9M17 7h3M4 17h3M11 17h9M15 9.2a2.2 2.2 0 1 0 0 -4.4 2.2 2.2 0 0 0 0 4.4zM9 19.2a2.2 2.2 0 1 0 0 -4.4 2.2 2.2 0 0 0 0 4.4z")
    val copy = line("copy", "M9 9h11v11H9zM15 9V4H4v11h5M14.5 12v5M12 14.5h5")
    val add = line("add", "M12 5v14M5 12h14")
    val file = line("file", "M14 4H7v16h11V8zM14 4v4h4M12.5 11v6M9.8 14.4l2.7 2.7 2.7 -2.7")
    val open = line("open", "M10 5H5v14h14v-5M14 4h6v6M20 4l-9 9")
    val info = line("info", "M12 20a8 8 0 1 0 0 -16 8 8 0 0 0 0 16zM12 11.5V16M12 8v0.1")
    val help = line("help", "M12 20a8 8 0 1 0 0 -16 8 8 0 0 0 0 16zM9.6 9.8a2.4 2.4 0 1 1 3.5 2.1c-0.8 0.4 -1.1 0.9 -1.1 1.7M12 16.2v0.1")
    val save = line("save", "M12 4v11M7.5 10.5L12 15l4.5 -4.5M5 19h14")
    val remove = line("remove", "M5 7h14M9.5 7V4.5h5V7M7 7l1 12.5h8L17 7M10.5 11v5M13.5 11v5")
    val lock = line("lock", "M5 11h14v9H5zM8 11V8a4 4 0 0 1 8 0v3")
    val done = line("done", "M5 12.5l4.5 4.5L19 7.5")
    val close = line("close", "M6 6l12 12M18 6L6 18")
    val back = ImageVector.Builder("back", 24.dp, 24.dp, 24f, 24f, autoMirror = true).addPath(
        PathParser().parsePathString("M20 12H5M11 5.5L4.5 12l6.5 6.5").toNodes(), stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()
}

/** The same briefcase as in the icon, drawn large. Decoration only. */
@Composable
internal fun BriefcaseArt(modifier: Modifier, body: Color, line: Color) = Canvas(modifier) {
    scale(size.width / 220f, Offset.Zero) {
        drawRoundRect(body, Offset(74f, 18f), Size(72f, 60f), CornerRadius(20f), Stroke(15f))
        drawRoundRect(body, Offset(10f, 50f), Size(200f, 130f), CornerRadius(26f))
        drawLine(line, Offset(10f, 108f), Offset(210f, 108f), 9f)
        drawRoundRect(line, Offset(91.5f, 90.5f), Size(37f, 35f), CornerRadius(11f))
        drawRoundRect(body, Offset(100.5f, 99.5f), Size(19f, 17f), CornerRadius(3f))
    }
}

@Composable
internal fun PersonArt(modifier: Modifier, color: Color) = Canvas(modifier) {
    scale(size.width / 200f, Offset.Zero) {
        drawCircle(color, 40f, Offset(100f, 48f))
        drawPath(Path().apply {
            moveTo(14f, 180f); cubicTo(18f, 130f, 52f, 102f, 100f, 102f); cubicTo(148f, 102f, 182f, 130f, 186f, 180f); close()
        }, color)
    }
}

/** A dotted line down from the original, or into the copy when [arrow] is set. */
@Composable
internal fun CopyTrail(height: Dp, color: Color, arrow: Boolean) = Canvas(Modifier.size(32.dp, height)) {
    val x = size.width / 2
    val dots = Stroke(3.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 10.dp.toPx())))
    drawPath(Path().apply { moveTo(x, 4.dp.toPx()); lineTo(x, size.height - 6.dp.toPx()) }, color, style = dots)
    if (arrow) drawPath(Path().apply {
        moveTo(x - 10.dp.toPx(), size.height - 14.dp.toPx()); lineTo(x, size.height - 3.dp.toPx()); lineTo(x + 10.dp.toPx(), size.height - 14.dp.toPx())
    }, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Draws every app icon as the same rounded tile, whatever mask the launcher uses. */
internal fun Drawable.tile(px: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = BitmapCanvas(bitmap)
    if (this is AdaptiveIconDrawable) {
        val extra = px / 4
        for (layer in listOfNotNull(background, foreground)) {
            layer.setBounds(-extra, -extra, px + extra, px + extra)
            layer.draw(canvas)
        }
    } else {
        setBounds(0, 0, px, px)
        draw(canvas)
    }
    return bitmap
}

private fun loadIcon(context: Context, pkg: String): ImageBitmap? =
    runCatching { context.packageManager.let { it.getApplicationInfo(pkg, 0).loadUnbadgedIcon(it) }.tile(192).asImageBitmap() }.getOrNull()

/** Keeps the shape of the picture but washes it with ice, so a frozen app is easy to spot. */
private val ice = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    0.12f, 0.24f, 0.05f, 0f, 118f,
    0.12f, 0.24f, 0.05f, 0f, 142f,
    0.12f, 0.24f, 0.05f, 0f, 160f,
    0f, 0f, 0f, 1f, 0f)))

@Composable
internal fun AppTile(pkg: String, side: Dp, frozen: Boolean = false) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, pkg) { value = withContext(Dispatchers.IO) { loadIcon(context, pkg) } }
    TileFrame(picture, side, frozen)
}

@Composable
internal fun TileFrame(picture: ImageBitmap?, side: Dp, frozen: Boolean = false, modifier: Modifier = Modifier) =
    Box(modifier.size(side).clip(RoundedCornerShape(33)), contentAlignment = Alignment.Center) {
        if (picture != null) Image(picture, null, Modifier.fillMaxSize(), colorFilter = if (frozen) ice else null)
        else Box(Modifier.fillMaxSize().background(SpacesColors.softSlate))
    }
