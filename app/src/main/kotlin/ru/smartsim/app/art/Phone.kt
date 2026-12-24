package ru.smartsim.app.art

import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.smartsim.app.art.PhoneArt.back
import ru.smartsim.app.art.PhoneArt.front
import ru.smartsim.app.art.PhoneArt.side
import ru.smartsim.app.ui.LocalCalm
import ru.smartsim.sim.Brand
import ru.smartsim.sim.Model
import ru.smartsim.sim.PhoneSpec
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/** Всё, что нужно, чтобы нарисовать телефон: снимок данных модели для экрана. */
data class Pic(val spec: PhoneSpec, val brand: String, val color: Int = 0, val wall: Int = 0, val accent: Long = 0x3D6BFF) {
    val body: Color get() = rgb(spec.colors.getOrElse(color) { spec.colors.firstOrNull() ?: 0x2B2D2F })
}
fun picOf(b: Brand, m: Model, color: Int = 0) = Pic(m.spec, b.name, color, b.look.wall + if (b.custom) 0 else b.id, b.color)

object Shots {
    private val cache = LruCache<Any, ImageBitmap>(140)
    fun get(p: Pic, h: Int, face: Boolean) = cache.get(Triple(p, h, face))
    /** Миниатюра рисуется один раз в фоне, поэтому список из 250 моделей листается ровно. */
    fun make(p: Pic, h: Int, face: Boolean): ImageBitmap {
        get(p, h, face)?.let { return it }
        val w = (h * ratio(p.spec)).roundToInt().coerceAtLeast(1); val b = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat())) {
            val r = PhoneArt.fitRect(p.spec, size, h * .035f)
            if (face) front(p.spec, p.body, r, p.wall, rgb(p.accent)) else back(p.spec, p.body, p.brand, r)
        }
        b.prepareToDraw(); cache.put(Triple(p, h, face), b); return b
    }
    fun ratio(s: PhoneSpec) = (s.w / s.h * .93f + .07f).coerceAtMost(1.35f)
}

@Composable
fun Thumb(p: Pic, h: Dp, m: Modifier = Modifier, face: Boolean = false, label: String = "") {
    val px = with(LocalDensity.current) { h.roundToPx() }.coerceIn(1, 900)
    var b by remember(p, px, face) { mutableStateOf(Shots.get(p, px, face)) }
    LaunchedEffect(p, px, face) { if (b == null) b = withContext(Dispatchers.Default) { Shots.make(p, px, face) } }
    Box(m.height(h).aspectRatio(Shots.ratio(p.spec), true).semantics { contentDescription = label }) { b?.let { Image(it, null, Modifier.matchParentSize()) } }
}

/** Большой телефон, который переворачивается свайпом: сзади, сбоку, спереди. */
@Composable
fun Turntable(p: Pic, m: Modifier = Modifier, start: Float = 0f, onTurn: (Int) -> Unit = {}) {
    val a = remember { Animatable(start) }; val sc = rememberCoroutineScope(); val calm = LocalCalm.current
    Canvas(m.semantics { contentDescription = "Телефон, проведи пальцем, чтобы повернуть" }.pointerInput(Unit) {
        detectHorizontalDragGestures(onDragEnd = { sc.launch { val to = (a.value / 90f).roundToInt() * 90f; onTurn(Math.floorMod((to / 90).roundToInt(), 4)); if (calm) a.snapTo(to) else a.animateTo(to, spring(dampingRatio = .72f, stiffness = Spring.StiffnessLow)) } }) { ch, dx -> ch.consume(); sc.launch { a.snapTo(a.value + dx * .32f) } }
    }.graphicsLayer { rotationY = 0f }) {
        val deg = ((a.value % 360) + 360) % 360; val r = PhoneArt.fitRect(p.spec, size, 14.dp.toPx()); val c = cos(Math.toRadians(deg.toDouble())).toFloat(); val k = r.width / p.spec.w
        val face = abs(c); val edge = p.spec.d * k
        // Плоский поворот: ширина сжимается, у ребра показывается настоящая толщина
        if (face * r.width < edge * 1.25f) side(p.spec, p.body, r)
        else { val t = drawContext.transform; drawContext.canvas.save(); t.translate(r.center.x, 0f); t.scale(face.coerceAtLeast(.05f), 1f, androidx.compose.ui.geometry.Offset.Zero); t.translate(-r.center.x, 0f)
            if (c > 0) back(p.spec, p.body, p.brand, r) else front(p.spec, p.body, r, p.wall, rgb(p.accent)); drawContext.canvas.restore() }
    }
}
