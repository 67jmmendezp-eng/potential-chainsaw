package es.vidacontigo

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object Alarms {
    const val CH = "alarmas"
    private val HHMM = DateTimeFormatter.ofPattern("HH:mm")

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.deleteNotificationChannel("avisos") }
        val sound = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val ringtone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        nm.createNotificationChannel(
            NotificationChannel(CH, "Alarmas", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Medicación, citas y recordatorios"
                if (ringtone != null) setSound(ringtone, sound)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 350, 600)
            }
        )
    }

    fun medIds(m: Med): List<String> = m.times.map { "m${m.id}$it" }
    fun remIds(r: Reminder): List<String> = listOf("r${r.id}", "r${r.id}_p20", "r${r.id}_d1")

    private fun intent(c: Context) = Intent(c, AlarmReceiver::class.java)

    @SuppressLint("ScheduleExactAlarm")
    private fun set(c: Context, id: String, at: LocalDateTime, title: String, body: String, key: String?, isPreAlert: Boolean = false) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            c,
            id.hashCode(),
            intent(c)
                .putExtra("t", title)
                .putExtra("b", body)
                .putExtra("k", key)
                .putExtra("pre", isPreAlert),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            val show = PendingIntent.getActivity(c, id.hashCode(), Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            am.setAlarmClock(AlarmManager.AlarmClockInfo(ms, show), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    fun cancel(c: Context, vararg ids: String) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        ids.forEach { id ->
            PendingIntent.getBroadcast(c, id.hashCode(), intent(c), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                ?.let { am.cancel(it); it.cancel() }
        }
    }

    /** Busca directamente la próxima fecha de un aviso en O(1) para optimizar móviles de gama baja. */
    private fun nextReminderDate(r: Reminder, start: LocalDate, time: LocalTime, now: LocalDateTime): LocalDate? {
        if (r.repeat.isBlank()) {
            val d = r.date
            return d.takeIf { !it.isBefore(start) && !Store.isDone(r, it) && LocalDateTime.of(it, time).isAfter(now) }
        }
        var candidate = if (start.isAfter(r.date)) start else r.date
        when (r.repeat) {
            "d" -> Unit
            "w" -> {
                val elapsed = ChronoUnit.DAYS.between(r.date, candidate)
                candidate = candidate.plusDays((7 - (elapsed % 7)).rem(7))
            }
            "m" -> {
                var month = YearMonth.from(candidate)
                while (r.date.dayOfMonth > month.lengthOfMonth()) month = month.plusMonths(1)
                candidate = month.atDay(r.date.dayOfMonth)
            }
            "y" -> {
                var year = candidate.year
                while (true) {
                    val possible = runCatching { LocalDate.of(year, r.date.month, r.date.dayOfMonth) }.getOrNull()
                    if (possible != null) { candidate = possible; break }
                    year++
                }
            }
            else -> return null
        }
        repeat(400) {
            if (!candidate.isBefore(start) && !Store.isDone(r, candidate) && LocalDateTime.of(candidate, time).isAfter(now)) {
                return candidate
            }
            candidate = when (r.repeat) {
                "d" -> candidate.plusDays(1)
                "w" -> candidate.plusWeeks(1)
                "m" -> {
                    var month = YearMonth.from(candidate).plusMonths(1)
                    while (r.date.dayOfMonth > month.lengthOfMonth()) month = month.plusMonths(1)
                    month.atDay(r.date.dayOfMonth)
                }
                "y" -> {
                    var year = candidate.year + 1
                    var next: LocalDate? = null
                    while (next == null) {
                        next = runCatching { LocalDate.of(year, r.date.month, r.date.dayOfMonth) }.getOrNull()
                        year++
                    }
                    next
                }
                else -> return null
            }
        }
        return null
    }

    /** Programa cada toma y aviso: alarma principal, aviso 20 min antes y recordatorio el día anterior si falta >= 2 días. */
    fun scheduleAll(c: Context) {
        val now = LocalDateTime.now()
        val start = now.toLocalDate()

        Store.meds.forEach { m ->
            m.times.forEach { t ->
                val d = generateSequence(start) { it.plusDays(1) }.take(8).firstOrNull {
                    (m.days.isEmpty() || it.dayOfWeek.value in m.days) && LocalDateTime.of(it, t).isAfter(now)
                }
                if (d != null) {
                    set(c, "m${m.id}$t", LocalDateTime.of(d, t), "Toca tu medicación", "${m.name} (${m.dose})", Store.key(d, m, t))
                } else {
                    cancel(c, "m${m.id}$t")
                }
            }
        }

        Store.rems.forEach { r ->
            val t = r.time ?: return@forEach
            val d = nextReminderDate(r, start, t, now)
            if (d == null) {
                cancel(c, *remIds(r).toTypedArray())
                return@forEach
            }
            val at = LocalDateTime.of(d, t)
            val tStr = t.format(HHMM)
            val label = r.title.trim()

            // 1) Alarma principal a la hora exacta
            val mainTitle = if (label.isBlank()) "Alarma · $tStr" else label
            val mainBody = if (label.isBlank()) "Es la hora de tu alarma ($tStr)" else "Aviso programado para las $tStr"
            set(c, "r${r.id}", at, mainTitle, mainBody, null, isPreAlert = false)

            // 2) Aviso previo 20 minutos antes para que le dé tiempo a enterarse
            val pre20 = at.minusMinutes(20)
            if (pre20.isAfter(now)) {
                val pTitle = "En 20 minutos ($tStr)"
                val pBody = if (label.isBlank()) "Tienes una alarma a las $tStr" else "$label · a las $tStr"
                set(c, "r${r.id}_p20", pre20, pTitle, pBody, null, isPreAlert = true)
            } else {
                cancel(c, "r${r.id}_p20")
            }

            // 3) Si el evento es dentro de 2 o más días, recordar el día de antes
            val daysAhead = ChronoUnit.DAYS.between(start, d)
            val dayBefore = at.minusDays(1)
            if (daysAhead >= 2 && dayBefore.isAfter(now)) {
                val dTitle = "Mañana tienes un aviso"
                val dBody = if (label.isBlank()) "Alarma mañana a las $tStr" else "$label · mañana a las $tStr"
                set(c, "r${r.id}_d1", dayBefore, dTitle, dBody, null, isPreAlert = true)
            } else {
                cancel(c, "r${r.id}_d1")
            }
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        if (i.action == "TAKEN") {
            i.getStringExtra("k")?.let { Store.log[it] = "T"; Store.save() }
            NotificationManagerCompat.from(c).cancel(i.getIntExtra("n", 0))
            return
        }
        Alarms.channel(c)
        val n = (System.currentTimeMillis() % 100000).toInt()
        val key = i.getStringExtra("k")
        val isPre = i.getBooleanExtra("pre", false)
        val title = i.getStringExtra("t") ?: "Aviso"
        val body = i.getStringExtra("b") ?: ""

        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val full = PendingIntent.getActivity(
            c,
            n,
            Intent(c, AlarmActivity::class.java)
                .putExtra("t", title)
                .putExtra("b", body)
                .putExtra("k", key)
                .putExtra("n", n)
                .putExtra("pre", isPre)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val b = NotificationCompat.Builder(c, Alarms.CH)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (isPre) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setTimeoutAfter(if (isPre) 45_000 else 90_000)
            .setFullScreenIntent(full, true)

        if (key != null) {
            val take = PendingIntent.getBroadcast(
                c,
                n,
                Intent(c, AlarmReceiver::class.java).setAction("TAKEN").putExtra("k", key).putExtra("n", n),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            b.addAction(0, "Ya la tomé", take)
        }

        if (NotificationManagerCompat.from(c).areNotificationsEnabled()) {
            val nt = b.build()
            if (!isPre) {
                nt.flags = nt.flags or Notification.FLAG_INSISTENT
            }
            NotificationManagerCompat.from(c).notify(n, nt)
        }
        Alarms.scheduleAll(c)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        Alarms.channel(c)
        Alarms.scheduleAll(c)
    }
}
