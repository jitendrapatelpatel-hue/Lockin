package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

enum class ScheduleStartStatus {
    READY,
    UPCOMING,
    ENDED,
    WRONG_DAY,
    DISABLED,
}

data class StudyScheduleItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val subject: String,
    val startHour: Int,
    val startMinute: Int,
    val durationMinutes: Int,
    val mode: FocusMode = FocusMode.STRICT,
    val repeatDays: Set<Int> = setOf(1, 2, 3, 4, 5), // 0=Sun..6=Sat
    val enabled: Boolean = true,
) {
    fun formattedTime(): String {
        val h12 = when {
            startHour == 0 -> 12
            startHour > 12 -> startHour - 12
            else -> startHour
        }
        val amPm = if (startHour < 12) "AM" else "PM"
        return "%d:%02d %s".format(h12, startMinute, amPm)
    }

    fun repeatSummary(): String {
        if (repeatDays.size == 7) return "Every day"
        if (repeatDays == setOf(1, 2, 3, 4, 5)) return "Weekdays"
        if (repeatDays == setOf(0, 6)) return "Weekends"
        val labels = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        return repeatDays.sorted().mapNotNull { labels.getOrNull(it) }.joinToString(", ")
    }

    fun startStatus(nowMillis: Long = System.currentTimeMillis()): ScheduleStartStatus {
        if (!enabled) return ScheduleStartStatus.DISABLED
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayIdx = (cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
        if (todayIdx !in repeatDays) return ScheduleStartStatus.WRONG_DAY
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startMin = startHour * 60 + startMinute
        val endMin = startMin + durationMinutes.coerceAtLeast(1)
        return when {
            nowMin < startMin -> ScheduleStartStatus.UPCOMING
            nowMin >= endMin -> ScheduleStartStatus.ENDED
            else -> ScheduleStartStatus.READY
        }
    }

    fun minutesUntilStart(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startMin = startHour * 60 + startMinute
        return (startMin - nowMin).coerceAtLeast(0)
    }

    fun lockedStatusLabel(nowMillis: Long = System.currentTimeMillis()): String = when (startStatus(nowMillis)) {
        ScheduleStartStatus.READY -> "Start"
        ScheduleStartStatus.UPCOMING -> {
            val mins = minutesUntilStart(nowMillis)
            if (mins >= 60) "In ${mins / 60}h ${mins % 60}m" else "In ${mins}m"
        }
        ScheduleStartStatus.ENDED -> "Ended"
        ScheduleStartStatus.WRONG_DAY -> "Not Today"
        ScheduleStartStatus.DISABLED -> "Off"
    }
}

object ScheduleStore {
    private const val PREFS = "lockin_schedule_prefs"
    private const val KEY_ITEMS = "schedule_items_json"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): List<StudyScheduleItem> {
        val raw = prefs(context).getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val daysArr = o.optJSONArray("repeatDays") ?: JSONArray()
                    val days = mutableSetOf<Int>()
                    for (j in 0 until daysArr.length()) {
                        days.add(daysArr.getInt(j))
                    }
                    add(
                        StudyScheduleItem(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            title = o.optString("title", "Study Block"),
                            subject = o.optString("subject", "Deep Study"),
                            startHour = o.optInt("startHour", 9),
                            startMinute = o.optInt("startMinute", 0),
                            durationMinutes = o.optInt("durationMinutes", 50),
                            mode = FocusMode.fromRaw(o.optString("mode")),
                            repeatDays = days,
                            enabled = o.optBoolean("enabled", true),
                        )
                    )
                }
            }.sortedWith(compareBy({ it.startHour }, { it.startMinute }))
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, items: List<StudyScheduleItem>) {
        val arr = JSONArray()
        for (item in items) {
            val days = JSONArray()
            item.repeatDays.sorted().forEach { days.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("subject", item.subject)
                    put("startHour", item.startHour)
                    put("startMinute", item.startMinute)
                    put("durationMinutes", item.durationMinutes)
                    put("mode", item.mode.name)
                    put("repeatDays", days)
                    put("enabled", item.enabled)
                }
            )
        }
        prefs(context).edit().putString(KEY_ITEMS, arr.toString()).apply()
    }
}
