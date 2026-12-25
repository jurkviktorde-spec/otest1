package ru.smartsim.app.sys

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ru.smartsim.app.MainActivity
import ru.smartsim.app.R
import ru.smartsim.app.core
import ru.smartsim.sim.Fmt
import ru.smartsim.sim.Notice
import ru.smartsim.sim.Software
import java.time.Instant
import java.time.ZoneId

/** Уведомления о мире, который живёт при закрытой игре. Будущее посчитано заранее и лежит в настройках, поэтому переживает перезагрузку. */
object Alarms {
    private const val MAIN = "world"; private const val CALM = "calm"
    const val FIRE = "ru.smartsim.app.FIRE"; const val LATE = "ru.smartsim.app.LATE"; const val STOP = "ru.smartsim.app.STOP"; const val REPLAN = "ru.smartsim.app.REPLAN"
    private const val HORIZON = 48

    data class Item(val id: Int, val t: Long, val level: Int, val title: String, val text: String, val action: String, val arg: Int, val kind: String) {
        fun line() = listOf(id, t, level, title.clean(), text.clean(), action, arg, kind).joinToString("\t")
        private fun String.clean() = replace('\t', ' ').replace('\n', ' ')
    }
    fun parse(s: String): List<Item> = s.lineSequence().mapNotNull { l -> val p = l.split('\t'); if (p.size < 8) null else Item(p[0].toInt(), p[1].toLong(), p[2].toInt(), p[3], p[4], p[5], p[6].toInt(), p[7]) }.toList()

    /** Отбор: тихие часы, не больше заданного числа в день, сначала самое важное. Чистая функция, проверяется тестом. */
    fun choose(all: List<Notice>, now: Long, zone: ZoneId, perDay: Int, quietFrom: Int, quietTo: Int, minor: Boolean, shownToday: Int): List<Item> {
        fun day(t: Long) = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        fun loud(t: Long): Long {
            if (quietFrom == quietTo) return t
            val z = Instant.ofEpochMilli(t).atZone(zone); val h = z.hour
            val quiet = if (quietFrom > quietTo) h >= quietFrom || h < quietTo else h in quietFrom until quietTo
            if (!quiet) return t
            val end = z.withHour(quietTo).withMinute(0).withSecond(0).withNano(0)
            return (if (end.isAfter(z)) end else end.plusDays(1)).toInstant().toEpochMilli()
        }
        return all.filter { it.t > now && it.level >= if (minor) 0 else 1 }
            .map { Item(it.id, loud(it.t), it.level, it.title, it.text, it.action, it.arg, it.kind) }
            .groupBy { day(it.t) }.flatMap { (d, l) -> l.sortedWith(compareByDescending<Item> { it.level }.thenBy { it.t }).take(maxOf(0, perDay - if (d == day(now)) shownToday else 0)) }
            .sortedBy { it.t }
    }

    suspend fun plan(c: Core) {
        if (!c.prefs.notify) { wipe(c); return }
        val now = c.real(); val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString()
        val shown = c.prefs.shown.split('|').let { if (it.size == 2 && it[0] == today) it[1].toIntOrNull() ?: 0 else 0 }
        val l = choose(c.future(HORIZON).map { it.copy(t = it.t - c.ahead) }, now, zone, c.prefs.perDay, c.prefs.quietFrom, c.prefs.quietTo, c.prefs.minor, shown)
        if (c.visible) return // игру успели открыть снова
        c.prefs.plan = l.joinToString("\n") { it.line() }
        arm(c.app, c.prefs)
        // Через полтора дня план продлевается, даже если игру не открывали
        manager(c.app).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + 36 * 3_600_000L, pending(c.app, REPLAN))
    }

    private fun manager(x: Context) = x.getSystemService(AlarmManager::class.java)
    private fun pending(x: Context, action: String) = PendingIntent.getBroadcast(x, action.hashCode(), Intent(x, WorldReceiver::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun stop(x: Context) { manager(x).cancel(pending(x, FIRE)); manager(x).cancel(pending(x, LATE)) }

    /** Поставить будильник на ближайшее событие из записанного плана. */
    fun arm(x: Context, p: Prefs) {
        val next = parse(p.plan).firstOrNull() ?: return stop(x)
        // Первый приходит в пределах десяти минут. Второй страхует: в глубоком сне Android первый может придержать.
        manager(x).setWindow(AlarmManager.RTC_WAKEUP, next.t, 10 * 60_000L, pending(x, FIRE))
        manager(x).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.t + 10 * 60_000L, pending(x, LATE))
    }

    /** Игра открыта: всё важное видно в ней самой. */
    fun clear(c: Core) { c.prefs.plan = ""; stop(c.app); manager(c.app).cancel(pending(c.app, REPLAN)) }
    fun wipe(c: Core) { clear(c); c.app.getSystemService(NotificationManager::class.java).cancelAll() }

    /** Показать всё, чему пришло время, и завести следующий. */
    fun fire(x: Context, p: Prefs, now: Long) {
        val (due, later) = parse(p.plan).partition { it.t <= now + 30_000 }
        p.plan = later.joinToString("\n") { it.line() }
        for (i in due.takeLast(3)) show(x, p, i)
        arm(x, p)
    }

    fun allowed(x: Context) = Build.VERSION.SDK_INT < 33 || x.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun channels(x: Context) {
        val m = x.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel(MAIN, "Важное в мире", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Массовые поломки, остановка раздачи, события" })
        m.createNotificationChannel(NotificationChannel(CALM, "Новости бренда", NotificationManager.IMPORTANCE_LOW).apply { description = "Рекорды, оценки, отчёты" })
    }

    fun open(x: Context, action: String, arg: Int): PendingIntent = PendingIntent.getActivity(x, (action + arg).hashCode(), Intent(x, MainActivity::class.java).putExtra("open", action).putExtra("arg", arg).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun show(x: Context, p: Prefs, i: Item, result: Boolean = false) {
        if (!allowed(x) || !p.notify) return
        val b = NotificationCompat.Builder(x, if (i.level >= 2) MAIN else CALM).setSmallIcon(R.drawable.ic_note).setContentTitle(i.title).setContentText(i.text).setStyle(NotificationCompat.BigTextStyle().bigText(i.text))
            .setContentIntent(open(x, if (i.action == "stop") "rollout" else i.action, i.arg)).setAutoCancel(true).setOnlyAlertOnce(true).setWhen(i.t).setShowWhen(true).setColor(0xFF2B5BD7.toInt())
        if (i.action == "stop") {
            b.addAction(0, "Остановить раздачу", PendingIntent.getBroadcast(x, i.id, Intent(x, WorldReceiver::class.java).setAction(STOP).putExtra("arg", i.arg).putExtra("note", i.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            b.addAction(0, "Подробнее", open(x, "rollout", i.arg))
        } else if (!result) b.addAction(0, "Подробнее", open(x, i.action, i.arg))
        x.getSystemService(NotificationManager::class.java).notify(i.id, b.build())
        if (!result) { val d = Instant.now().atZone(ZoneId.systemDefault()).toLocalDate().toString(); val n = p.shown.split('|').let { if (it.size == 2 && it[0] == d) it[1].toIntOrNull() ?: 0 else 0 }; p.shown = "$d|${n + 1}" }
    }
}

class WorldReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = core
        when (intent.action) {
            Alarms.FIRE, Alarms.LATE -> if (!c.visible) Alarms.fire(c.app, c.prefs, c.real())
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Alarms.REPLAN -> if (!c.visible) {
                Alarms.arm(c.app, c.prefs) // записанный план заводится сразу, новый посчитает фоновая работа
                PlanJob.ask(c.app)
            }
            Alarms.STOP -> {
                val id = intent.getIntExtra("arg", -1); val note = intent.getIntExtra("note", 0); val r = goAsync()
                c.scope.launch {
                    try {
                        val text = c.act { e ->
                            val o = e.w.rollouts.firstOrNull { it.id == id }
                            when {
                                o == null -> "Этой раздачи уже нет."
                                o.state == Software.RUN -> { Software.pause(e, o, "Остановлена тобой из уведомления"); "Раздача остановлена. Обновление успели поставить ${Fmt.short(o.done)} телефонов, остальные его не получат." }
                                o.state == Software.PAUSED -> "Раздача уже стояла. Обновление успели поставить ${Fmt.short(o.done)} телефонов."
                                o.state == Software.ROLLED -> "Обновление уже отозвано."
                                else -> "Раздача уже закончилась. Помочь может срочное исправление."
                            }
                        }
                        c.flush()
                        Alarms.show(c.app, c.prefs, Alarms.Item(note, c.real(), 2, "Готово", text, "rollout", id, "done"), result = true)
                        if (!c.visible) PlanJob.ask(c.app)
                    } finally { r.finish() }
                }
            }
        }
    }
}

/** Доводит мир до сегодняшнего дня и строит план уведомлений. Приёмнику событий Android даёт секунды, фоновой работе минуты. */
class PlanJob : JobService() {
    private var work: Job? = null
    override fun onStartJob(p: JobParameters): Boolean {
        val c = core
        work = c.scope.launch { try { if (!c.visible) { c.act { }; c.flush(); Alarms.plan(c) } } finally { jobFinished(p, false) } }
        return true
    }
    override fun onStopJob(p: JobParameters): Boolean { work?.cancel(); return !core.visible }

    companion object {
        fun ask(x: Context) { x.getSystemService(JobScheduler::class.java).schedule(JobInfo.Builder(1, ComponentName(x, PlanJob::class.java)).setOverrideDeadline(0).build()) }
    }
}
