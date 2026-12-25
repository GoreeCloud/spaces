package com.goreecloud.spaces

import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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
    val phone = line("phone", "M7 3.5h10v17H7zM11 17.5h2")
    val account = line("account", "M12 11.5a3.3 3.3 0 1 0 0 -6.6 3.3 3.3 0 0 0 0 6.6zM5.5 19c0.6 -3 3.2 -4.8 6.5 -4.8M17 14v6M14 17h6")
    val swap = line("swap", "M4 8h15M15 4l4 4 -4 4M20 16H5M9 12l-4 4 4 4")
    val widget = line("widget", "M4 6h16v12H4zM7.5 14.500h5M7.5 9.500h3M16 9v6M13.400 10.500l5.200 3M18.600 10.500l-5.200 3")
    val more = line("more", "M5 7h14M5 12h14M5 17h9")
    val home = line("home", "M5 5h6v6H5zM13 5h6v6h-6zM5 13h6v6H5zM16 13.5v5M13.5 16h5")
    val group = line("group", "M5 7h9M5 12h6M5 17h6M16.5 12v7M13 15.5h7")
    val sun = line("sun", "M12 4v2M12 18v2M4 12h2M18 12h2M6.3 6.3l1.4 1.4M16.3 16.3l1.4 1.4M17.7 6.3l-1.4 1.4M7.7 16.3l-1.4 1.4M12 15.5a3.5 3.5 0 1 0 0 -7 3.5 3.5 0 0 0 0 7z")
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

// --- Larger drawings. Decoration only: the words beside them say everything. ---

/** A drawing on its own grid of [w] by [h], shown [width] wide. */
@Composable
private fun Art(w: Float, h: Float, width: Dp, modifier: Modifier, draw: DrawScope.() -> Unit) =
    Canvas(modifier.size(width, width * (h / w))) { scale(size.width / w, Offset.Zero) { draw() } }
private fun path(data: String) = PathParser().parsePathString(data).toPath()
private fun pen(width: Float, vararg dash: Float) =
    Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = if (dash.isEmpty()) null else PathEffect.dashPathEffect(dash))

/** Settings: three sliders. */
@Composable
internal fun SlidersArt(modifier: Modifier, strong: Color, page: Color) = Art(240f, 190f, 240.dp, modifier) {
    for ((x, y, first) in listOf(Triple(110f, 34f, true), Triple(88f, 94f, false), Triple(128f, 154f, true))) {
        drawRoundRect(if (first) SpacesColors.softSlate else strong, Offset(20f, y - 13f), Size(220f, 26f), CornerRadius(13f))
        drawCircle(page, 33f, Offset(x, y))
        drawCircle(if (first) strong else SpacesColors.green, 25f, Offset(x, y))
    }
}

/** Help: a question in a speech bubble. */
@Composable
internal fun BubbleArt(modifier: Modifier) = Art(250f, 196f, 250.dp, modifier) {
    drawPath(path("M46 10h170a34 34 0 0 1 34 34v78a34 34 0 0 1 -34 34h-92l-46 40v-40H46a34 34 0 0 1 -34 -34V44a34 34 0 0 1 34 -34z"), SpacesColors.green)
    drawPath(path("M91 66a27 27 0 1 1 41 23c-10 6 -14 11 -14 20"), SpacesColors.slate, style = pen(15f))
    drawCircle(SpacesColors.slate, 9.5f, Offset(118f, 131f))
}

/** Nothing in Work yet: an app on its way to its empty place. */
@Composable
internal fun BringArt(modifier: Modifier, accent: Color) = Art(330f, 120f, 330.dp, modifier) {
    drawRoundRect(SpacesColors.softSlate, Offset(4f, 4f), Size(112f, 112f), CornerRadius(35f))
    translate(-6.5f, -9.2f) {
        scale(1.93f, Offset.Zero) {
            val star = path("M34.5 24L38.03 31.15L45.91 32.29L40.21 37.85L41.55 45.71L34.5 42L27.45 45.71L28.79 37.85L23.09 32.29L30.97 31.15Z")
            drawPath(star, SpacesColors.slate)
            drawPath(star, SpacesColors.slate, style = pen(3.5f))
        }
    }
    drawPath(path("M132 60h46"), accent, style = pen(5f, 0.1f, 14f))
    drawPath(path("M182 44l17 16l-17 16"), accent, style = pen(5f))
    drawRoundRect(accent, Offset(217f, 7f), Size(106f, 106f), CornerRadius(33f), pen(5f, 15f, 13f))
    drawRoundRect(accent, Offset(244f, 48f), Size(52f, 36f), CornerRadius(5f), pen(6.5f))
    drawPath(path("M260 48v-9h20v9M244 65h52"), accent, style = pen(6.5f))
}

/** Nothing in Personal yet: a shelf with room on it. */
@Composable
internal fun ShelfArt(modifier: Modifier, strong: Color) = Art(342f, 132f, 342.dp, modifier) {
    for (x in listOf(10f, 122f, 234f)) drawRoundRect(SpacesColors.softSlate, Offset(x, 6f), Size(92f, 92f), CornerRadius(29f), pen(5f, 14f, 12f))
    drawLine(strong, Offset(5f, 124f), Offset(337f, 124f), 10f, StrokeCap.Round)
}

/** Nothing found: a magnifier over an empty place. */
@Composable
internal fun LensArt(modifier: Modifier, strong: Color, glass: Color, accent: Color) = Art(218f, 222f, 186.dp, modifier) {
    drawCircle(glass, 78f, Offset(92f, 92f))
    drawCircle(strong, 78f, Offset(92f, 92f), style = Stroke(18f))
    drawLine(strong, Offset(150f, 150f), Offset(202f, 202f), 26f, StrokeCap.Round)
    drawRoundRect(accent, Offset(59f, 59f), Size(66f, 66f), CornerRadius(21f), pen(5f, 11f, 10f))
}

private const val FLAKE = "M100 14v172M25.5 57l149 86M174.5 57l-149 86M74 26l26 26l26 -26M74 174l26 -26l26 26M23 90l35 -9.5l-9.5 -35M177 110l-35 9.5l9.5 35M23 110l35 9.5l-9.5 35M177 90l-35 -9.5l9.5 -35"

/** Nothing frozen, or everything: a snowflake. */
@Composable
internal fun FlakeArt(modifier: Modifier) = Art(200f, 200f, 176.dp, modifier) { drawPath(path(FLAKE), SpacesColors.ice, style = pen(15f)) }

/** Freezing by itself: a snowflake with a lock. */
@Composable
internal fun LockedFlakeArt(modifier: Modifier, page: Color) = Art(206f, 206f, 206.dp, modifier) {
    drawPath(path(FLAKE), SpacesColors.ice, style = pen(15f))
    drawCircle(page, 46f, Offset(158f, 154f))
    drawCircle(SpacesColors.green, 37f, Offset(158f, 154f))
    drawRoundRect(SpacesColors.slate, Offset(141f, 149f), Size(34f, 26f), CornerRadius(6f))
    drawPath(path("M148 149v-7a10 10 0 0 1 20 0v7"), SpacesColors.slate, style = Stroke(6f))
}

/** The phone's own apps, one of them on its way out. */
@Composable
internal fun PhoneArt(modifier: Modifier) = Art(146f, 212f, 146.dp, modifier) {
    drawRoundRect(SpacesColors.softSlate, Offset(14f, 8f), Size(118f, 196f), CornerRadius(26f))
    drawRoundRect(SpacesColors.slate, Offset(28f, 26f), Size(90f, 152f), CornerRadius(12f))
    drawRoundRect(SpacesColors.green, Offset(38f, 38f), Size(30f, 30f), CornerRadius(10f))
    for ((x, y) in listOf(78f to 38f, 38f to 78f, 38f to 118f, 78f to 118f)) drawRoundRect(SpacesColors.onSlateSoft, Offset(x, y), Size(30f, 30f), CornerRadius(10f))
    drawRoundRect(SpacesColors.green, Offset(80f, 80f), Size(26f, 26f), CornerRadius(8f), pen(4f, 7f, 6f))
}

/** Personal and Work, with things going both ways. */
@Composable
internal fun BridgeArt(modifier: Modifier) = Art(248f, 150f, 248.dp, modifier) {
    drawRoundRect(SpacesColors.softSlate, Offset(6f, 30f), Size(96f, 96f), CornerRadius(31f))
    drawRoundRect(SpacesColors.green, Offset(146f, 30f), Size(96f, 96f), CornerRadius(31f))
    drawCircle(SpacesColors.slate, 14f, Offset(54f, 66f))
    drawPath(path("M28 104c2 -14 12 -22 26 -22s24 8 26 22z"), SpacesColors.slate)
    drawRoundRect(SpacesColors.slate, Offset(168f, 68f), Size(52f, 34f), CornerRadius(7f))
    drawPath(path("M183 68v-9h22v9"), SpacesColors.slate, style = Stroke(7f))
    drawPath(path("M112 66h22M126 56l10 10l-10 10M136 92h-22M122 82l-10 10l10 10"), Color.White, style = pen(6f))
}

/** Work is not available: the outline of a briefcase, locked. */
@Composable
internal fun ShutArt(modifier: Modifier) = Art(220f, 190f, 297.dp, modifier) {
    drawRoundRect(SpacesColors.softSlate, Offset(10f, 50f), Size(200f, 130f), CornerRadius(28f), pen(11f, 27f, 23f))
    drawPath(path("M72 40V34a18 18 0 0 1 18 -18h40a18 18 0 0 1 18 18v6"), SpacesColors.softSlate, style = pen(11f, 27f, 23f))
    drawRoundRect(SpacesColors.onSlateSoft, Offset(83f, 106f), Size(54f, 42f), CornerRadius(10f))
    drawPath(path("M94 106V95a16 16 0 0 1 32 0v11"), SpacesColors.onSlateSoft, style = Stroke(9f))
}

/** Spaces' own icon, from the same file that the launcher uses. */
@Composable
internal fun SpacesIcon(side: Dp, modifier: Modifier) {
    val context = LocalContext.current
    val picture = remember { context.applicationInfo.loadUnbadgedIcon(context.packageManager).tile(512).asImageBitmap() }
    Image(picture, null, modifier.size(side).clip(RoundedCornerShape(25)))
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

/** A frozen app counts as missing unless it is asked for this way. */
private fun loadIcon(context: Context, pkg: String): ImageBitmap? =
    runCatching { context.packageManager.let { it.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES).loadUnbadgedIcon(it) }.tile(192).asImageBitmap() }.getOrNull()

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
