@file:OptIn(ExperimentalSharedTransitionApi::class)

package ru.smartsim.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ru.smartsim.app.MainActivity
import ru.smartsim.app.art.rgb
import ru.smartsim.app.core
import ru.smartsim.app.sys.Alarms
import ru.smartsim.app.sys.Phase
import ru.smartsim.app.sys.Sfx
import ru.smartsim.sim.Control

data class Me(val id: Int, val name: String, val color: Long, val logo: String, val custom: Boolean)

private val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }
private val LocalAnim = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Телефон перелетает с экрана на экран: одинаковый ключ на обоих концах. */
fun Modifier.fly(key: String): Modifier = composed {
    val s = LocalShared.current; val a = LocalAnim.current
    if (s == null || a == null || LocalCalm.current) this else with(s) { this@composed.sharedBounds(rememberSharedContentState(key), a, resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(androidx.compose.ui.layout.ContentScale.Fit), boundsTransform = { _, _ -> spring(dampingRatio = .82f, stiffness = 320f) }) }
}

/** Полоска «Отменить» на 10 секунд после действия с телефонами. */
class UndoBar { var id by mutableStateOf(-1); var text by mutableStateOf(""); var until by mutableLongStateOf(0L); fun show(i: Int, t: String) { id = i; text = t; until = core.now() + Control.UNDO_MS } }
val LocalUndo = compositionLocalOf { UndoBar() }

@Composable
fun Root(nav: Nav = remember { Nav() }) {
    val phase by core.phase.collectAsState()
    val sh = remember { Sheets() }; val undo = remember { UndoBar() }
    val me = live(phase, 3) { e -> e.me?.let { Me(it.id, it.name, it.color, it.logo, it.custom) } ?: Me(-1, "", 0x1D6B5C, "", false) }
    val jump by MainActivity.jump.collectAsState()
    LaunchedEffect(jump, phase) { val j = jump ?: return@LaunchedEffect; if (phase == Phase.PLAY) { sh.hide(); follow(nav, j.first, j.second); MainActivity.jump.value = null } }
    Look(rgb(me?.color ?: 0x1D6B5C)) {
        CompositionLocalProvider(LocalNav provides nav, LocalSheets provides sh, LocalUndo provides undo) {
            Box(Modifier.fillMaxSize().background(pal.bg)) {
                when (phase) {
                    Phase.LOADING -> Splash()
                    Phase.START -> { LaunchedEffect(Unit) { nav.home() }; Start() }
                    Phase.PLAY -> Stack(nav)
                }
                Banner(nav); Undo(undo); Message(); SheetHost(sh); SkipOver(sh)
                if (phase == Phase.PLAY) AskNotify()
            }
        }
    }
}

/** Куда ведёт уведомление. */
fun follow(nav: Nav, action: String, arg: Int) = when (action) {
    "goals" -> nav.reset("goals"); "event" -> nav.reset("event", arg); "model" -> nav.reset("model", arg); "os" -> nav.reset("os", arg); "sales" -> nav.reset("stats", 0); "brand" -> nav.reset("brand")
    "fault" -> nav.reset("fault", arg / 100, arg % 100); "rollout", "stop" -> nav.reset("rollout", arg); "present" -> nav.reset("present", arg); "control" -> nav.reset("offed"); else -> nav.home()
}

@Composable
private fun Stack(nav: Nav) {
    val holder = rememberSaveableStateHolder(); val calm = LocalCalm.current
    BackHandler(nav.stack.size > 1) { nav.back() }
    var depth by remember { mutableStateOf(1) }
    SharedTransitionLayout {
        CompositionLocalProvider(LocalShared provides this) {
            AnimatedContent(nav.stack.last(), transitionSpec = {
                val fwd = nav.stack.size >= depth; depth = nav.stack.size
                if (calm) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                else (fadeIn(tween(240, 60)) + scaleIn(tween(320), if (fwd) .95f else 1.03f)) togetherWith (fadeOut(tween(160)) + scaleOut(tween(300), if (fwd) 1.03f else .96f))
            }, label = "screens") { g -> holder.SaveableStateProvider(g.toString()) { CompositionLocalProvider(LocalAnim provides this, LocalScreen provides g) { Show(g) } } }
        }
    }
}

@Composable
private fun Show(g: Go) = when (g.name) {
    "home" -> Home()
    "brands" -> BrandPick(false)
    "newbrand" -> NewBrand()
    "make" -> Make(g.a, g.b)
    "dev" -> Dev(g.a)
    "present" -> Present(g.a)
    "scores" -> Scores(g.a)
    "model" -> ModelPage(g.a)
    "sales" -> Sell(g.a)
    "updates" -> Updates()
    "compose" -> Compose(g.a, g.b, g.s)
    "major" -> Major(g.a)
    "shell" -> ru.smartsim.app.live.ShellEditor()
    "rollout" -> RolloutPage(g.a)
    "module" -> ModulePage(g.a)
    "os" -> OsPage(g.a)
    "oscmp" -> OsCompare(g.a, g.b)
    "osscores" -> OsScores(g.a)
    "control" -> ControlMap(g.a, g.b)
    "offed" -> OffedPage()
    "device" -> DevicePage(g.s)
    "hand" -> ru.smartsim.app.live.Hand(g.s)
    "fault" -> FaultPage(g.a, g.b)
    "stats" -> StatsPage(g.a)
    "stats2" -> RivalPage(g.a)
    "card" -> CardPage()
    "reviews" -> Reviews(g.a)
    "wishes" -> Wishes()
    "news" -> NewsPage()
    "article" -> Article(g.a)
    "event" -> EventPage(g.a)
    "brand" -> BrandPage()
    "factories" -> Factories()
    "goals" -> GoalsPage()
    "museum" -> Museum()
    "money" -> MoneyPage()
    "notices" -> Notices()
    "settings" -> SettingsPage()
    "restart" -> RestartPage()
    "search" -> SearchPage(g.a)
    "compare" -> ComparePage(g.a, g.b)
    else -> Home()
}

@Composable
private fun Splash() = Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
    val k by rememberInfiniteTransition(label = "splash").animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart), label = "k")
    val a = pal.accent; val r = pal.raise
    Canvas(Modifier.size(96.dp)) { for (y in 0..4) for (x in 0..4) { val d = (x + y) / 8f; val v = (1 - kotlin.math.abs(((k * 1.6f - .3f) - d) * 3f)).coerceIn(0f, 1f); drawCircle(mix(r, a, v), size.width * (.045f + .03f * v), Offset(size.width * (.1f + .2f * x), size.height * (.1f + .2f * y))) } }
    Spacer(Modifier.height(26.dp)); val w by core.waking.collectAsState(); Txt("Мир просыпается" + (w?.let { ", ${(it * 100).toInt()}%" } ?: ""), Ty.title); Txt("Считаем, что случилось с телефонами", Ty.small, pal.dim, Modifier.padding(top = 4.dp))
}

@Composable
private fun BoxScope.Banner(nav: Nav) {
    val b by core.banner.collectAsState(); var last by remember { mutableStateOf(b) }; if (b != null) last = b
    LaunchedEffect(b) { if (b != null) { core.sound.play(when { b!!.level >= 3 -> Sfx.BAD; b!!.kind in setOf("record", "goal", "million") -> Sfx.WIN; else -> Sfx.OPEN }); delay(5500); core.banner.value = null } }
    AnimatedVisibility(b != null, Modifier.align(Alignment.TopCenter), slideInVertically(spring(dampingRatio = .75f, stiffness = 400f)) { -it }, slideOutVertically { -it }) {
        val n = last ?: return@AnimatedVisibility; val p = pal
        Row(Modifier.statusBarsPadding().padding(10.dp).widthIn(max = 560.dp).fillMaxWidth().shadow(18.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(p.sheet).tap(Sfx.OPEN) { core.banner.value = null; follow(nav, n.action, n.arg) }.padding(16.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(noticeIcon(n.kind), c = if (n.level >= 3) p.bad else p.accent, s = 26.dp); Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) { Txt(n.title.removePrefix("🔴 "), Ty.head, lines = 2); Txt(n.text, Ty.small, p.dim, lines = 2) }
        }
    }
}
fun noticeIcon(k: String) = when (k) { "record", "million", "rank" -> "trophy"; "goal" -> "flag"; "badupdate", "bug", "defect" -> "wrench"; "event" -> "sos"; "rival" -> "swap"; "os", "ospress", "rollend", "rollstart" -> "update"; "stock" -> "factory"; "quarter" -> "money"; "off" -> "off"; "press" -> "star"; else -> "phone" }

@Composable
private fun BoxScope.Undo(u: UndoBar) {
    var left by remember { mutableStateOf(0f) }
    LaunchedEffect(u.id) { while (u.id >= 0) { left = (u.until - core.now()) / Control.UNDO_MS.toFloat(); if (left <= 0) { u.id = -1; break }; delay(50) } }
    val p = pal
    AnimatedVisibility(u.id >= 0, Modifier.align(Alignment.BottomCenter), slideInVertically { it }, slideOutVertically { it }) {
        Row(Modifier.navigationBarsPadding().padding(14.dp).widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.ink).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(26.dp)) { drawArc(p.bg.copy(alpha = .25f), 0f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(6f)); drawArc(p.bg, -90f, 360 * left.coerceIn(0f, 1f), false, style = androidx.compose.ui.graphics.drawscope.Stroke(6f)) }
            Spacer(Modifier.width(12.dp)); Txt(u.text, Ty.small, p.bg, Modifier.weight(1f), 2)
            Txt("Отменить", Ty.head, if (p.dark) Color(0xFF1C4FD0) else Color(0xFF9DBBFF), Modifier.tap { val i = u.id; u.id = -1; core.go { Control.undo(it, i) } }.padding(12.dp))
        }
    }
}

@Composable
private fun BoxScope.Message() {
    val m by core.message.collectAsState(); var last by remember { mutableStateOf("") }; if (m != null) last = m!!
    LaunchedEffect(m) { if (m != null) { delay(3600); core.message.value = null } }
    AnimatedVisibility(m != null, Modifier.align(Alignment.BottomCenter), fadeIn() + slideInVertically { it / 2 }, fadeOut()) { Box(Modifier.navigationBarsPadding().padding(bottom = 96.dp, start = 24.dp, end = 24.dp).clip(RoundedCornerShape(17.dp)).background(pal.ink).padding(18.dp, 12.dp)) { Txt(last, Ty.small, pal.bg) } }
}
fun say(t: String) { core.message.value = t }

/** Разрешение на уведомления спрашивается один раз, когда уже есть что показать. */
@Composable
private fun AskNotify() {
    if (Build.VERSION.SDK_INT < 33) return
    val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val ready = live(Unit, 5) { e -> e.w.models.any { it.byPlayer && it.brand == e.w.player } || e.w.rollouts.any { it.brand == e.w.player } } ?: false
    LaunchedEffect(ready) { if (ready && !core.prefs.asked && !Alarms.allowed(core.app)) { core.prefs.asked = true; delay(12_000); runCatching { l.launch(Manifest.permission.POST_NOTIFICATIONS) } } }
}
