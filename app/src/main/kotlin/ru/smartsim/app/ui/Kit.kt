package ru.smartsim.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.currentCompositeKeyHashCode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import ru.smartsim.app.core
import ru.smartsim.app.sys.Sfx
import ru.smartsim.sim.Engine
import ru.smartsim.sim.Fmt
import kotlin.math.roundToInt

// ---------- данные мира на экране ----------
/** Имя экрана: по нему прошлые снимки живут в памяти, и назад возвращаешься без мигания. */
val LocalScreen = compositionLocalOf<Any> { "root" }

/** Снимок мира для экрана. Считается в потоке симуляции, обновляется раз в [every] секунд и сразу после действия. */
@Suppress("UNCHECKED_CAST")
@Composable
fun <T : Any> live(key: Any? = Unit, every: Int = 1, f: (Engine) -> T?): T? {
    // Ветка заводит собственную группу: иначе два снимка на одном экране получили бы один ключ
    val place = if (every > 0) currentCompositeKeyHashCode else 0L
    val id = listOf(LocalScreen.current, place, key)
    val st = remember(id) { mutableStateOf(core.cache[id] as T?) }
    val fn by rememberUpdatedState(f)
    LaunchedEffect(id) {
        combine(core.changes, core.pulse) { a, b -> a to b / every }.distinctUntilChanged().collect { val v = core.read { fn(it) }; if (v != null) core.cache.put(id, v); st.value = v }
    }
    return st.value
}

// ---------- текст ----------
@Composable
fun Txt(s: String, st: TextStyle = Ty.body, c: Color = Color.Unspecified, m: Modifier = Modifier, lines: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    BasicText(s, m, st.copy(color = if (c == Color.Unspecified) pal.ink else c, textAlign = align ?: TextAlign.Unspecified), maxLines = lines, overflow = TextOverflow.Ellipsis)

/** Число плавно докручивается до нового значения. */
@Composable
fun Count(v: Double, st: TextStyle = Ty.big, c: Color = Color.Unspecified, m: Modifier = Modifier, lines: Int = 1, f: (Double) -> String) {
    val calm = LocalCalm.current
    var from by remember { mutableStateOf(if (calm) v else v * 0.82) }
    var shown by remember { mutableStateOf(from) }
    LaunchedEffect(v) {
        if (calm) { shown = v; return@LaunchedEffect }
        from = shown; val t0 = withFrameNanos { it }; var k = 0f
        while (k < 1f) { val t = withFrameNanos { it }; k = ((t - t0) / 650e6f).coerceAtMost(1f); shown = from + (v - from) * FastOutSlowInEasing.transform(k) }
    }
    if (lines == 1) Fit(f(shown), st, if (c == Color.Unspecified) pal.ink else c, m) else Txt(f(shown), st, c, m, lines)
}

/** Живой счётчик: между секундными снимками число бежит само. */
@Composable
fun Running(v: Long, st: TextStyle = Ty.giant, c: Color = Color.Unspecified, m: Modifier = Modifier) {
    val calm = LocalCalm.current
    var shown by remember { mutableStateOf(v) }
    LaunchedEffect(v) {
        val a = shown; if (calm || v <= a || v - a > a / 2 + 100_000) { shown = v; return@LaunchedEffect }
        for (k in 1..12) { shown = a + (v - a) * k / 12; delay(80) }
    }
    Txt(Fmt.grouped(shown), st, c, m, 1)
}

// ---------- нажатия ----------
fun Modifier.tap(sound: Sfx? = Sfx.TAP, enabled: Boolean = true, scale: Float = 0.97f, label: String? = null, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val on by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (on) scale else 1f, spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.6f), label = "press")
    graphicsLayer { scaleX = k; scaleY = k }.then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
        .clickable(src, null, enabled) { sound?.let { core.sound.play(it) }; onClick() }
}

@Composable
fun MainButton(text: String, m: Modifier = Modifier, ico: String? = null, enabled: Boolean = true, c: Color = pal.accent, on: Color = pal.onAccent, sound: Sfx? = Sfx.TAP, onClick: () -> Unit) {
    val p = pal
    Row(
        m.fillMaxWidth().heightIn(min = 58.dp).tap(sound, enabled, 0.98f, onClick = onClick).clip(RoundedCornerShape(20.dp)).background(if (enabled) c else p.raise).padding(horizontal = 20.dp, vertical = 14.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        val t = if (enabled) on else p.faint
        if (ico != null) { Icon(ico, c = t, s = 22.dp); Spacer(Modifier.width(10.dp)) }
        Txt(text, Ty.head.copy(fontSize = Ty.head.fontSize * 1.06f), t, align = TextAlign.Center)
    }
}

@Composable
fun Soft(text: String, m: Modifier = Modifier, ico: String? = null, c: Color = pal.ink, bg: Color = pal.raise, onClick: () -> Unit) =
    Row(m.heightIn(min = 46.dp).tap(onClick = onClick).clip(RoundedCornerShape(15.dp)).background(bg).padding(horizontal = 15.dp, vertical = 10.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (ico != null) { Icon(ico, c = c, s = 19.dp); Spacer(Modifier.width(8.dp)) }
        Txt(text, Ty.head.copy(fontSize = Ty.body.fontSize), c, align = TextAlign.Center)
    }

@Composable
fun IcoBtn(ico: String, label: String, m: Modifier = Modifier, c: Color = pal.ink, bg: Color = Color.Transparent, onClick: () -> Unit) =
    Box(m.size(48.dp).tap(label = label, scale = 0.88f, onClick = onClick).clip(CircleShape).background(bg), Alignment.Center) { Icon(ico, c = c) }

@Composable
fun Chip(text: String, on: Boolean, m: Modifier = Modifier, ico: String? = null, dot: Color? = null, onClick: () -> Unit) {
    val p = pal
    val bg by animateColorAsState(if (on) p.ink else p.raise, label = "chip")
    val fg by animateColorAsState(if (on) p.bg else p.ink, label = "chipText")
    Row(m.heightIn(min = 40.dp).tap(onClick = onClick).clip(RoundedCornerShape(13.dp)).background(bg).padding(horizontal = 13.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) { Box(Modifier.size(9.dp).background(dot, CircleShape)); Spacer(Modifier.width(7.dp)) }
        if (ico != null) { Icon(ico, c = fg, s = 17.dp); Spacer(Modifier.width(6.dp)) }
        Txt(text, Ty.small.copy(fontWeight = Ty.tiny.fontWeight), fg, lines = 1)
    }
}

/** Ряд вариантов с прокруткой. */
@Composable
fun Chips(items: List<String>, sel: Int, m: Modifier = Modifier, pad: Dp = 20.dp, dot: ((Int) -> Color?)? = null, onPick: (Int) -> Unit) =
    androidx.compose.foundation.layout.BoxWithConstraints(m) {
        val sc = rememberScrollState(); val at = remember(items.size) { FloatArray(items.size + 1) }; val w = constraints.maxWidth
        // Выбранная кнопка всегда на виду
        LaunchedEffect(sel, sc.maxValue) { val x = at.getOrElse(sel) { 0f }; if (sel >= 0 && sc.maxValue in 1 until Int.MAX_VALUE && (x < sc.value || x > sc.value + w * .7f)) sc.animateScrollTo((x - w * .3f).toInt().coerceAtLeast(0)) }
        Row(Modifier.horizontalScroll(sc).padding(horizontal = pad), Arrangement.spacedBy(8.dp)) { items.forEachIndexed { i, s -> Box(Modifier.onPlaced { if (i < at.size) at[i] = it.positionInParent().x }) { Chip(s, i == sel, dot = dot?.invoke(i)) { onPick(i) } } } }
    }

@Composable
fun Seg(items: List<String>, sel: Int, m: Modifier = Modifier, onPick: (Int) -> Unit) {
    val p = pal
    androidx.compose.foundation.layout.BoxWithConstraints(m.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(15.dp)).background(p.raise).padding(4.dp)) {
        val w = maxWidth / items.size
        val x by animateDpAsState(w * sel, spring(stiffness = 500f, dampingRatio = 0.8f), label = "seg")
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(w).height(38.dp).clip(RoundedCornerShape(12.dp)).background(p.sheet))
        Row { items.forEachIndexed { i, s -> Box(Modifier.width(w).heightIn(min = 38.dp).tap { onPick(i) }, Alignment.Center) { Fit(s, Ty.small.copy(fontWeight = Ty.head.fontWeight), if (i == sel) p.ink else p.dim, Modifier.padding(horizontal = 5.dp), TextAlign.Center) } } }
    }
}

@Composable
fun Toggle(on: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val p = pal
    val k by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 600f), label = "toggle")
    Canvas(Modifier.size(54.dp, 32.dp).tap(label = label) { onChange(!on) }) {
        drawRoundRect(mix(if (p.dark) Color(0xFF3A464B) else Color(0xFFC4CDCF), p.accent, k), cornerRadius = CornerRadius(size.height / 2))
        drawCircle(Color.White, size.height * 0.38f, Offset(size.height / 2 + (size.width - size.height) * k, size.height / 2))
    }
}

@Composable
fun Line(title: String, sub: String? = null, m: Modifier = Modifier, ico: String? = null, tint: Color = pal.ink, onClick: (() -> Unit)? = null, end: @Composable RowScope.() -> Unit = { if (onClick != null) Icon("next", c = pal.faint, s = 18.dp) }) =
    Row(m.fillMaxWidth().then(if (onClick != null) Modifier.tap(scale = 0.985f, onClick = onClick) else Modifier).heightIn(min = 56.dp).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (ico != null) { Icon(ico, c = tint, s = 23.dp); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) { Txt(title, Ty.head); if (!sub.isNullOrEmpty()) Txt(sub, Ty.small, pal.dim, Modifier.padding(top = 2.dp)) }
        Spacer(Modifier.width(10.dp)); end()
    }

@Composable fun Rule(m: Modifier = Modifier) = Box(m.fillMaxWidth().height(1.dp).background(pal.line))

/** Светлая панель. Используется только там, где вещи действительно собраны в группу. */
@Composable
fun Panel(m: Modifier = Modifier, c: Color = pal.sheet, pad: PaddingValues = PaddingValues(18.dp), r: Dp = 26.dp, content: @Composable ColumnScope.() -> Unit) = Column(m.fillMaxWidth().clip(RoundedCornerShape(r)).background(c).padding(pad), content = content)

@Composable
fun Section(t: String, m: Modifier = Modifier, more: String? = null, onMore: (() -> Unit)? = null) =
    Row(m.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(t, Ty.title, m = Modifier.weight(1f))
        if (more != null && onMore != null) Txt(more, Ty.head.copy(fontSize = Ty.small.fontSize), pal.accent, Modifier.tap(onClick = onMore).padding(vertical = 8.dp, horizontal = 4.dp))
    }

@Composable
fun SliderBar(v: Float, m: Modifier = Modifier, label: String = "", steps: Int = 0, c: Color = pal.accent, onDone: (() -> Unit)? = null, onChange: (Float) -> Unit) {
    val p = pal
    val change by rememberUpdatedState(onChange); val done by rememberUpdatedState(onDone)
    fun snap(x: Float): Float { val k = x.coerceIn(0f, 1f); return if (steps > 0) (k * steps).roundToInt() / steps.toFloat() else k }
    Canvas(
        m.fillMaxWidth().height(40.dp).semantics { contentDescription = label }
            .pointerInput(steps) { detectTapGestures { change(snap((it.x - 14.dp.toPx()) / (size.width - 28.dp.toPx()))); core.sound.play(Sfx.TICK); done?.invoke() } }
            .pointerInput(steps) {
                var last = -1f
                detectHorizontalDragGestures(onDragEnd = { done?.invoke() }) { ch, _ -> val n = snap((ch.position.x - 14.dp.toPx()) / (size.width - 28.dp.toPx())); if (n != last) { if (steps in 1..40) core.sound.play(Sfx.TICK); last = n; change(n) }; ch.consume() }
            },
    ) {
        val r = 14.dp.toPx(); val y = size.height / 2; val h = 7.dp.toPx(); val x = r + (size.width - 2 * r) * v.coerceIn(0f, 1f)
        drawRoundRect(p.raise, Offset(r - h / 2, y - h / 2), Size(size.width - 2 * r + h, h), CornerRadius(h))
        drawRoundRect(c, Offset(r - h / 2, y - h / 2), Size(x - r + h / 2, h), CornerRadius(h))
        drawCircle(Color.Black.copy(alpha = 0.12f), r, Offset(x, y + 1.5.dp.toPx())); drawCircle(if (p.dark) Color(0xFFEEF3F4) else Color.White, r - 1.dp.toPx(), Offset(x, y)); drawCircle(c, 4.5.dp.toPx(), Offset(x, y))
    }
}

@Composable
fun Bar(k: Float, c: Color = pal.accent, m: Modifier = Modifier, h: Dp = 8.dp) {
    val calm = LocalCalm.current; val a = remember { Animatable(if (calm) k else 0f) }
    LaunchedEffect(k) { a.animateTo(k.coerceIn(0f, 1f), tween(if (calm) 0 else 700, easing = FastOutSlowInEasing)) }
    val bg = pal.raise
    Canvas(m.fillMaxWidth().height(h)) { drawRoundRect(bg, cornerRadius = CornerRadius(size.height)); if (a.value > 0.001f) drawRoundRect(c, size = Size((size.width * a.value).coerceAtLeast(size.height), size.height), cornerRadius = CornerRadius(size.height)) }
}

@Composable
fun Stars(v: Float, m: Modifier = Modifier, s: Dp = 15.dp, c: Color = Color(0xFFF2A81D)) {
    val off = if (c == Color.White) c.copy(alpha = .3f) else pal.raise
    Canvas(m.size(s * 5.6f, s).semantics { contentDescription = "${Fmt.num(v.toDouble())} из 5" }) {
        val w = size.height
        for (i in 0..4) {
            val k = (v - i).coerceIn(0f, 1f); val x = i * w * 1.15f
            fun star(col: Color) = with(this) { drawContext.transform.let { t -> drawContext.canvas.save(); t.translate(x, 0f); t.scale(w / 24f, w / 24f, Offset.Zero); drawPath(Ico.path("star"), col); drawContext.canvas.restore() } }
            star(off); if (k > 0) { drawContext.canvas.save(); drawContext.transform.clipRect(x, 0f, x + w * k, w); star(c); drawContext.canvas.restore() }
        }
    }
}

@Composable
fun Delta(d: Double, m: Modifier = Modifier, goodUp: Boolean = true, st: TextStyle = Ty.small) {
    val p = pal; val c = if (kotlin.math.abs(d) < 0.0005) p.faint else if ((d > 0) == goodUp) p.good else p.bad
    Txt(Fmt.signPct(d), st.copy(fontWeight = Ty.head.fontWeight), c, m, 1)
}

@Composable
fun Field(v: String, hint: String, m: Modifier = Modifier, number: Boolean = false, lines: Int = 1, max: Int = 40, st: TextStyle = Ty.head, onChange: (String) -> Unit) {
    val p = pal
    BasicTextField(
        v, { if (it.length <= max) onChange(it) }, m.fillMaxWidth().semantics { contentDescription = hint }, textStyle = st.copy(color = p.ink), singleLine = lines == 1, maxLines = lines, cursorBrush = SolidColor(p.accent),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text, imeAction = ImeAction.Done),
        decorationBox = { inner -> Box(Modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(p.raise).padding(horizontal = 16.dp, vertical = 14.dp), Alignment.CenterStart) { if (v.isEmpty()) Txt(hint, st, p.faint, lines = 1); inner() } },
    )
}

/** Кнопка, которую нужно удерживать: для сброса мира. */
@Composable
fun HoldButton(text: String, ms: Int, c: Color = pal.bad, onDone: () -> Unit) {
    val k = remember { Animatable(0f) }; val sc = rememberCoroutineScope(); val done by rememberUpdatedState(onDone)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(c.copy(alpha = 0.22f)).semantics { contentDescription = text }
            .drawBehind { drawRect(c, size = Size(size.width * k.value, size.height)) }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val j = sc.launch { k.animateTo(1f, tween((ms * (1 - k.value)).toInt(), easing = LinearEasing)); core.sound.play(Sfx.BAD); done() }
                    tryAwaitRelease(); if (k.value < 1f) { j.cancel(); sc.launch { k.animateTo(0f, tween(250)) } }
                })
            }.padding(16.dp), Alignment.Center,
    ) { Txt(text, Ty.head, if (k.value > 0.5f) Color.White else pal.ink, align = TextAlign.Center) }
}

// ---------- листы снизу ----------
class Sheets { var content by mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null); fun show(c: @Composable ColumnScope.() -> Unit) { content = c }; fun hide() { content = null } }
val LocalSheets = compositionLocalOf { Sheets() }
val sheets: Sheets @Composable get() = LocalSheets.current

@Composable
fun BoxScope.SheetHost(s: Sheets) {
    var last by remember { mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null) }
    val c = s.content; if (c != null) last = c
    BackHandler(c != null) { s.hide() }
    AnimatedVisibility(c != null, Modifier.fillMaxSize(), fadeIn(), fadeOut()) { Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)).pointerInput(Unit) { detectTapGestures { s.hide() } }) }
    AnimatedVisibility(c != null, Modifier.align(Alignment.BottomCenter), slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it }, slideOutVertically(tween(220)) { it }) {
        var y by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(c) { y = 0f }
        val maxH = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * 0.88f).toDp() }
        Column(
            Modifier.offset { IntOffset(0, y.roundToInt()) }.widthIn(max = 620.dp).fillMaxWidth().heightIn(max = maxH).imePadding().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(pal.sheet)
                .draggable(rememberDraggableState { y = (y + it).coerceAtLeast(0f) }, Orientation.Vertical, onDragStopped = { v -> if (y > 260 || v > 1400) s.hide() else y = 0f }),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), Alignment.Center) { Box(Modifier.size(42.dp, 5.dp).background(pal.raise, CircleShape)) }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 22.dp).navigationBarsPadding()) { last?.invoke(this) }
        }
    }
}

// ---------- страница ----------
/** Экран: заголовок, содержимое и одна главная кнопка под большим пальцем. */
@Composable
fun Page(title: String, sub: String? = null, state: LazyListState = rememberLazyListState(), back: Boolean = true, actions: @Composable RowScope.() -> Unit = {}, onBack: (() -> Unit)? = null, main: (@Composable () -> Unit)? = null, bg: Color = pal.bg, content: LazyListScope.() -> Unit) {
    val nav = nav; val p = pal
    Box(Modifier.fillMaxSize().background(bg), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(start = if (back) 6.dp else 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (back) IcoBtn("back", "Назад") { onBack?.invoke() ?: nav.back() }
                Column(Modifier.weight(1f).padding(start = if (back) 4.dp else 0.dp)) { Txt(title, Ty.title, lines = 1); if (sub != null) Txt(sub, Ty.small, p.dim, lines = 1) }
                actions()
            }
            Box(Modifier.weight(1f)) {
                val nb = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
                LazyColumn(Modifier.fillMaxSize().imePadding(), state, PaddingValues(bottom = (if (main != null) 104.dp else 32.dp) + nb), content = content)
                if (main != null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg.copy(alpha = 0.92f), bg))).padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 14.dp).navigationBarsPadding()) { main() }
            }
        }
    }
}

/** Подсказка по ходу игры: показывается один раз, выключается в настройках. */
@Composable
fun Hint(key: String, text: String, m: Modifier = Modifier) {
    var open by remember(key) { mutableStateOf(!core.prefs.hintSeen(key)) }
    if (!core.prefs.hints || !open) return
    Row(m.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(pal.stage).padding(start = 14.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon("bulb", c = pal.accent, s = 22.dp); Spacer(Modifier.width(10.dp)); Txt(text, Ty.small, m = Modifier.weight(1f).padding(vertical = 8.dp)); IcoBtn("close", "Скрыть подсказку", c = pal.dim) { core.prefs.closeHint(key); open = false }
    }
}

/** «Откуда это?»: маленькая кнопка рядом с цифрой. */
@Composable
fun Why(text: String, status: String, m: Modifier = Modifier) {
    val s = sheets
    Box(m.size(40.dp).tap(label = "Откуда это?") { s.show { Txt("Откуда это?", Ty.title); Spacer(Modifier.height(10.dp)); Tag(status); Spacer(Modifier.height(10.dp)); Txt(text, c = pal.dim); Spacer(Modifier.height(6.dp)); Txt("Полный список источников лежит в файле DATA_SOURCES.md вместе с кодом игры.", Ty.small, pal.faint) } }, Alignment.Center) { Icon("info", c = pal.faint, s = 18.dp) }
}
object Src { const val SIM = "Результат симуляции"; const val FACT = "Факт"; const val GUESS = "Оценка" }

@Composable
fun Tag(t: String, c: Color = pal.accent, m: Modifier = Modifier) = Txt(t, Ty.tiny, c, m.clip(RoundedCornerShape(8.dp)).background(c.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 4.dp), 1)

@Composable
fun Wait(m: Modifier = Modifier) {
    var n by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { delay(350); while (true) { n++; delay(260) } }
    Row(m.fillMaxWidth().padding(40.dp), Arrangement.Center) { for (i in 0..2) Box(Modifier.padding(5.dp).size(8.dp).background(if (n > 0 && n % 3 == i) pal.accent else pal.raise, CircleShape)) }
}

@Composable
fun Empty(ico: String, title: String, text: String, m: Modifier = Modifier) = Column(m.fillMaxWidth().padding(36.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Icon(ico, c = pal.faint, s = 44.dp, w = 1.3f); Spacer(Modifier.height(14.dp)); Txt(title, Ty.head, align = TextAlign.Center); Txt(text, Ty.small, pal.dim, Modifier.padding(top = 5.dp), align = TextAlign.Center)
}

/** Две-три цифры в ряд без рамок. */
@Composable
fun Fit(s: String, st: TextStyle, c: Color = pal.ink, m: Modifier = Modifier, align: TextAlign? = null) =
    BasicText(s, m, st.copy(color = c, textAlign = align ?: TextAlign.Unspecified), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(st.fontSize * .55f, st.fontSize, androidx.compose.ui.unit.TextUnit(.5f, androidx.compose.ui.unit.TextUnitType.Sp)))

@Composable
fun Facts(vararg l: Pair<String, String>, m: Modifier = Modifier) = Row(m.fillMaxWidth(), Arrangement.spacedBy(14.dp)) { for ((a, b) in l) Column(Modifier.weight(1f)) { Fit(a, Ty.title); Txt(b, Ty.small, pal.dim, lines = 2) } }

val pad = Modifier.padding(horizontal = 20.dp)
fun Modifier.fillH(k: Float) = this.fillMaxHeight(k)
