package ru.smartsim.app

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.smartsim.app.art.PhoneArt
import ru.smartsim.app.art.PhoneArt.back
import ru.smartsim.app.art.PhoneArt.front
import ru.smartsim.app.art.PhoneArt.side
import ru.smartsim.app.art.rgb
import ru.smartsim.app.sys.Core
import ru.smartsim.sim.Catalog
import java.io.File

/** Рисует витрину реальных моделей в картинку, чтобы оценить узнаваемость. */
@RunWith(RobolectricTestRunner::class)
class ArtShots {
    @Test fun sheet() {
        core = Core(ApplicationProvider.getApplicationContext())
        val names = listOf("Galaxy S26 Ultra", "Galaxy A36", "iPhone 18 Pro", "iPhone 16", "Google Pixel 11", "Xiaomi 17 Ultra", "Nothing Phone (3)", "Galaxy Z Flip8", "Galaxy Z Fold8 Ultra", "Huawei Pura 80 Pro", "OnePlus 13", "Huawei Mate 90 Pro", "Google Pixel 8", "Redmi Note 14", "Sony Xperia 1 VII", "Ulefone Armor 28 Ultra")
        val l = names.map { n -> Catalog.models.firstOrNull { it.name == n } ?: Catalog.models.first { n.split(' ').take(3).joinToString(" ").dropLast(1) in it.name } }
        val w = 1760; val h = 1720; val b = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat())) {
            drawRect(Color(0xFFEFF2F2)); drawRect(Color(0xFF0B1012), Offset(0f, h / 2f), Size(w.toFloat(), h / 2f))
            l.forEachIndexed { i, m ->
                val s = m.spec; val x = (i % 8) * 220f; val y = (i / 8) * 860f; val body = rgb(s.colors[i % s.colors.size.coerceAtMost(3)])
                val r = PhoneArt.fitRect(s, Size(210f, 400f), 6f).translate(x, y + 15); back(s, body, Catalog.brands.first { it.id == m.brand }.name, r)
                val f = PhoneArt.fitRect(s, Size(190f, 390f), 6f).translate(x, y + 435); front(s, body, f, i, rgb(Catalog.brands.first { it.id == m.brand }.color)); side(s, body, Rect(f.right + 4, f.top, f.right + 24, f.bottom))
            }
        }
        File("/tmp/shots").mkdirs(); File("/tmp/shots/art.png").outputStream().use { b.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    /** «Собрать за меня»: по строке на идею, цена растёт слева направо. */
    @Test fun prices() {
        core = Core(ApplicationProvider.getApplicationContext())
        val e = ru.smartsim.sim.Game.newWorld(7, ru.smartsim.sim.Engine.create(7).w.t + 3 * 86_400_000L); ru.smartsim.sim.Game.takeBrand(e, 0)
        val ideas = listOf(0, 2, 3, 6); val prices = listOf(119.0, 179.0, 299.0, 399.0, 599.0, 799.0, 1199.0, 1599.0); val w = 1760; val h = 1720; val b = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat())) {
            drawRect(Color(0xFFEFF2F2)); drawRect(Color(0xFF0B1012), Offset(0f, h / 2f), Size(w.toFloat(), h / 2f))
            for ((y, i) in ideas.withIndex()) for ((x, p) in prices.withIndex()) { val s = ru.smartsim.sim.Studio.auto(e.w, i, p); back(s, rgb(s.colors[0]), "Samsung", PhoneArt.fitRect(s, Size(210f, 400f), 6f).translate(x * 220f, y * 430f + 15)) }
        }
        File("/tmp/shots").mkdirs(); File("/tmp/shots/prices.png").outputStream().use { b.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
