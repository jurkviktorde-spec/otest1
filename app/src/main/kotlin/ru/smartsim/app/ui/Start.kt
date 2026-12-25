package ru.smartsim.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.smartsim.app.art.Pic
import ru.smartsim.app.art.Thumb
import ru.smartsim.app.art.Turntable
import ru.smartsim.app.art.picOf
import ru.smartsim.app.art.rgb
import ru.smartsim.app.core
import ru.smartsim.app.sys.Phase
import ru.smartsim.app.sys.Sfx
import ru.smartsim.sim.Catalog
import ru.smartsim.sim.Engine
import ru.smartsim.sim.Fmt
import ru.smartsim.sim.Game
import ru.smartsim.sim.PhoneSpec

data class BrandLine(val id: Int, val name: String, val color: Long, val country: String, val founded: Int, val active: Long, val share: Double, val strength: String, val exited: Boolean, val pics: List<Pic>, val mine: Boolean, val visited: Boolean)

fun brandLines(e: Engine): List<BrandLine> {
    val sh = ru.smartsim.sim.Stats.marketShare(e, 30).toMap()
    return e.w.brands.filter { it.key != "other" }.map { b ->
        val ms = e.w.models.filter { it.brand == b.id && !it.old }.sortedByDescending { if (it.onSale) it.price * .3 + e.active(it.id) / 2e4 else it.release / 1e12 }.take(3)
        BrandLine(b.id, b.name, b.color, Catalog.countries.firstOrNull { it.code == b.home }?.name ?: b.home, b.founded, e.brandActive(b.id), sh[b.id] ?: 0.0, b.strength, b.exited, ms.map { picOf(b, it, it.id % it.spec.colors.size.coerceAtLeast(1)) }, b.id == e.w.player, b.visited)
    }.sortedWith(compareByDescending<BrandLine> { it.mine }.thenBy { it.exited }.thenByDescending { it.active })
}

@Composable
fun Start() {
    var make by remember { mutableStateOf(false) }
    if (make) { androidx.activity.compose.BackHandler { make = false }; NewBrandBody({ make = false }) } else BrandPick(true) { make = true }
}

/** Выбор марки: каждая строка показывает настоящие телефоны бренда. */
@Composable
fun BrandPick(first: Boolean, onNew: () -> Unit = {}) {
    val l = live(Unit, 30) { brandLines(it) }; val sc = rememberCoroutineScope(); val nav = nav; val sh = sheets
    val wake by core.waking.collectAsState()
    fun take(b: BrandLine) { if (first) core.begin { Game.takeBrand(it, b.id) } else sc.launch { core.act { Game.takeBrand(it, b.id) }; core.sound.play(Sfx.WIN); core.play(); nav.home() } }
    Page(if (first) "Чей ты директор?" else "Сменить марку", if (first) "Выбери марку или создай свою" else "Прежней будет управлять ИИ, прогресс не пропадёт", back = !first, main = { MainButton("Создать свою марку", ico = "plus") { if (first) onNew() else nav.go("newbrand") } }) {
        wake?.let { x -> if (first) item { Column(pad.padding(bottom = 10.dp)) { Txt("Мир догоняет сегодняшний день: ${(x * 100).toInt()}%. Выбирать можно уже сейчас.", Ty.small, pal.dim); Spacer(Modifier.height(8.dp)); Bar(x, h = 4.dp) } } }
        if (l == null) item { Wait() } else items(l, { it.id }) { b ->
            Row(Modifier.fillMaxWidth().tap(null, scale = .985f) {
                if (first) take(b) else if (b.mine) nav.home() else sh.show {
                    Txt("Перейти в ${b.name}?", Ty.title); Spacer(Modifier.height(8.dp)); Txt("Нынешней маркой займётся ИИ. Вернуться можно в любой момент: все телефоны, отзывы и рекорды останутся.", c = pal.dim)
                    Spacer(Modifier.height(20.dp)); MainButton("Перейти") { sh.hide(); take(b) }
                }
            }.padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(b.name, Ty.brand, if (b.exited) pal.faint else fit(rgb(b.color), pal.bg), lines = 1)
                    Txt(if (b.exited) "Ушла с рынка, можно возродить" else "${b.country}, ${b.founded} · ${b.strength}", Ty.small, pal.dim, lines = 2)
                    Txt("${Fmt.short(b.active)} телефонов" + if (b.share > .0005) " · ${Fmt.pct(b.share)} продаж" else "", Ty.tiny, pal.faint, Modifier.padding(top = 3.dp), 1)
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.width(118.dp).height(92.dp)) { b.pics.forEachIndexed { i, p -> if (p.spec.w < 100) Thumb(p, (92 - i * 9).dp, Modifier.align(Alignment.BottomStart).offset(x = (34 * i).dp), label = b.name) else if (i == 0) Thumb(p, 62.dp, Modifier.align(Alignment.Center), label = b.name) } }
            }
            Rule(pad)
        }
    }
}

private val palette = listOf(0x2B5BD7L, 0x0F8A5FL, 0xE2562BL, 0x7A3FE0L, 0xD6336CL, 0x0E9AA7L, 0xB88A00L, 0x3C4A52L, 0xC4302BL, 0x5A7D2AL)

@Composable fun NewBrand() { val nav = nav; NewBrandBody { nav.back() } }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewBrandBody(onBack: () -> Unit) {
    var name by remember { mutableStateOf("") }; var color by remember { mutableStateOf(palette[0]) }; var country by remember { mutableStateOf("DE") }
    val nav = nav; val sh = sheets
    val shown = name.trim().ifEmpty { "Моя марка" }; val c = Catalog.countries.first { it.code == country }
    Look(rgb(color)) {
        Box(Modifier.background(pal.bg)) {
            Page("Своя марка", back = false, actions = { IcoBtn("close", "Закрыть") { onBack() } }, main = { MainButton("Открыть компанию", sound = null) { core.begin { Game.createBrand(it, shown, color, country) }; nav.home() } }) {
                item {
                    Box(Modifier.fillMaxWidth().height(330.dp).background(pal.stage), Alignment.Center) { Turntable(Pic(PhoneSpec(cam = "pill3", colors = listOf(color), uwMp = 12, teleMp = 50, teleX = 3f), shown, 0, 3, color), Modifier.fillMaxWidth().height(330.dp)) }
                    Column(pad.padding(top = 22.dp)) {
                        Field(name, "Название", max = 18) { name = it }
                        Txt("Цвет", Ty.head, m = Modifier.padding(top = 22.dp, bottom = 10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { for (x in palette) Box(Modifier.size(46.dp).tap(label = "Цвет") { color = x }.border(3.dp, if (x == color) pal.ink else pal.bg, CircleShape).padding(5.dp).background(rgb(x), CircleShape)) }
                        Spacer(Modifier.height(14.dp))
                        Line("Страна", c.name, ico = "globe", onClick = { sh.show { Txt("Где родилась марка?", Ty.title); Txt("Дома тебя узнают быстрее", Ty.small, pal.dim, Modifier.padding(bottom = 8.dp)); for (x in Catalog.countries.filter { !it.aggregate }) Line(x.name, x.region, end = { if (x.code == country) Icon("check", c = pal.accent) }, onClick = { country = x.code; sh.hide() }) } })
                        Txt("Своя марка начинает с нуля телефонов. Денег бесконечно, заводы уже ждут.", Ty.small, pal.dim, Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}
