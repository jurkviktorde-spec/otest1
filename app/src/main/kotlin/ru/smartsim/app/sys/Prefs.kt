package ru.smartsim.app.sys

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Настройки самой игры: звук, тема, уведомления. Они переживают «Начать с нуля». */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    private fun int(key: String, def: Int) = object : ReadWriteProperty<Any, Int> {
        private var v by mutableStateOf(sp.getInt(key, def))
        override fun getValue(thisRef: Any, property: KProperty<*>) = v
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Int) { v = value; sp.edit { putInt(key, value) } }
    }
    private fun bool(key: String, def: Boolean) = object : ReadWriteProperty<Any, Boolean> {
        private var v by mutableStateOf(sp.getBoolean(key, def))
        override fun getValue(thisRef: Any, property: KProperty<*>) = v
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Boolean) { v = value; sp.edit { putBoolean(key, value) } }
    }

    /** 0 как в системе, 1 светлая, 2 тёмная */
    var theme by int("theme", 0)
    var sfx by int("sfx", 70)
    var music by int("music", 35)
    var haptic by bool("haptic", true)
    var calm by bool("calm", false)
    var hints by bool("hints", true)
    var pro by bool("pro", false)
    var notify by bool("notify", true)
    var perDay by int("perDay", 5)
    var quietFrom by int("quietFrom", 22)
    var quietTo by int("quietTo", 8)
    var minor by bool("minor", false)
    var asked by bool("asked", false)

    /** Подсказки, которые игрок уже закрыл. */
    fun hintSeen(k: String) = sp.getBoolean("hint_$k", false)
    fun closeHint(k: String) = sp.edit { putBoolean("hint_$k", true) }

    // Запланированные уведомления: переживают перезагрузку телефона
    var plan: String
        get() = sp.getString("plan", "").orEmpty()
        set(v) = sp.edit(commit = true) { putString("plan", v) }
    var shown: String
        get() = sp.getString("shown", "").orEmpty()
        set(v) = sp.edit(commit = true) { putString("shown", v) }
    var lastShown: Long
        get() = sp.getLong("lastShown", 0)
        set(v) = sp.edit(commit = true) { putLong("lastShown", v) }
}
