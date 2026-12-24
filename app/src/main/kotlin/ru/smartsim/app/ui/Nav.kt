package ru.smartsim.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateListOf

/** Экран: имя и аргументы. Одинаковые экраны с разными аргументами живут отдельно. */
data class Go(val name: String, val a: Int = -1, val b: Int = -1, val s: String = "")

class Nav {
    val stack = mutableStateListOf(Go("home"))
    fun go(name: String, a: Int = -1, b: Int = -1, s: String = "") { val g = Go(name, a, b, s); if (stack.last() != g) stack += g }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Заменить текущий экран: назад в пройденный шаг уже не вернуться. */
    fun swap(name: String, a: Int = -1, b: Int = -1, s: String = "") { stack[stack.lastIndex] = Go(name, a, b, s) }
    /** Уйти на главный и сразу открыть экран. */
    fun reset(name: String, a: Int = -1, b: Int = -1, s: String = "") { home(); if (name != "home") go(name, a, b, s) }
}
val LocalNav = compositionLocalOf { Nav() }
val nav: Nav @Composable get() = LocalNav.current
