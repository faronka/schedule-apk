package ru.mirsmpc.schedulewidget

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class LessonItem(
    val pair: Int,
    val timeRange: String,
    val subject: String,
    val room: String,
    val teacher: String
)

data class DaySchedule(
    val group: String,
    val dateLabel: String,
    val updated: String,
    val lessons: List<LessonItem>,
    val error: String? = null
)

object ScheduleParser {
    private const val SCHEDULE_URL = "https://rasp.mirsmpc.ru/cg201.htm"
    private const val SWITCH_HOUR = 18

    private val bellsWeekday = mapOf(
        1 to "08:30–09:50",
        2 to "10:00–11:20",
        3 to "12:10–13:30",
        4 to "13:40–15:00",
        5 to "15:20–16:40",
        6 to "16:50–18:10"
    )

    private val bellsSaturday = mapOf(
        1 to "08:30–09:30",
        2 to "09:40–10:40",
        3 to "10:50–11:50",
        4 to "12:00–13:00",
        5 to "13:10–14:10",
        6 to "14:20–15:20"
    )

    private val daysRu = arrayOf("Вс", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб")
    private val monthsRu = arrayOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )

    fun fetchAndSave(context: Context): DaySchedule {
        val prefs = context.getSharedPreferences("schedule_cache", Context.MODE_PRIVATE)
        val html = try {
            downloadHtml(SCHEDULE_URL).also {
                prefs.edit().putString("last_html", it).apply()
            }
        } catch (e: Exception) {
            prefs.getString("last_html", null) ?: return DaySchedule(
                group = "НИС 2-25",
                dateLabel = "⚠️ Нет сети",
                updated = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Calendar.getInstance().time),
                lessons = emptyList(),
                error = "Проверьте интернет и нажмите 🔄"
            )
        }
        return parseForNow(html)
    }

    private fun downloadHtml(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 16)")
        }
        val bytes = conn.inputStream.use { it.readBytes() }
        val utf = String(bytes, Charsets.UTF_8)
        return if (Regex("[а-яА-ЯёЁ]").containsMatchIn(utf)) utf
        else String(bytes, Charset.forName("windows-1251"))
    }

    fun parseForNow(html: String): DaySchedule {
        val now = Calendar.getInstance()
        val isTomorrow = now.get(Calendar.HOUR_OF_DAY) >= SWITCH_HOUR
        val target = (now.clone() as Calendar).apply {
            if (isTomorrow) add(Calendar.DAY_OF_MONTH, 1)
        }

        val targetKey = SimpleDateFormat("dd.MM.yyyy", Locale.US).format(target.time)
        val dow = target.get(Calendar.DAY_OF_WEEK)
        val dayStr = daysRu[dow - 1]
        val monStr = monthsRu[target.get(Calendar.MONTH)]
        val dateLabel = if (isTomorrow) {
            "🌙 Завтра, $dayStr, ${target.get(Calendar.DAY_OF_MONTH)} $monStr"
        } else {
            "📅 $dayStr, ${target.get(Calendar.DAY_OF_MONTH)} $monStr"
        }

        val groupMatch = Regex("Группа:\s*([^<\n\r]+)", RegexOption.IGNORE_CASE).find(html)
        val group = decodeEntities(groupMatch?.groupValues?.get(1) ?: "НИС 2-25").trim()

        val bells = if (dow == Calendar.SATURDAY) bellsSaturday else bellsWeekday
        val lessons = mutableListOf<LessonItem>()

        val trRegex = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val tdRegex = Regex("<t[dh][^>]*>(.*?)</t[dh]>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        var currentDate: String? = null
        for (tr in trRegex.findAll(html)) {
            val cells = tdRegex.findAll(tr.groupValues[1]).map { it.groupValues[1] }.toList()
            if (cells.size < 2) continue

            var idx = 0
            val firstText = stripTags(cells[0])
            val dateMatch = Regex("(\d{2}\.\d{2}\.\d{4})").find(firstText)
            if (dateMatch != null) {
                currentDate = dateMatch.groupValues[1]
                idx = 1
            }

            if (currentDate != targetKey || idx >= cells.size) continue
            val pairText = stripTags(cells[idx]).replace("\s+".toRegex(), "")
            if (!pairText.matches(Regex("[1-6]"))) continue
            val pairNum = pairText.toInt()

            val subLessons = cells.drop(idx + 1).mapNotNull { parseCell(it) }
            if (subLessons.isEmpty()) continue

            val unique = subLessons.distinctBy { "${it.first}|${it.second}|${it.third}" }
            val subj = unique[0].first
            val rooms = unique.mapNotNull { it.second.ifBlank { null } }.joinToString("/")
            val teachers = unique.mapNotNull { it.third.ifBlank { null } }.joinToString(" / ")

            lessons.add(
                LessonItem(
                    pair = pairNum,
                    timeRange = bells[pairNum] ?: "--:--",
                    subject = subj,
                    room = rooms,
                    teacher = teachers
                )
            )
        }

        val updated = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now.time)
        return DaySchedule(group, dateLabel, updated, lessons)
    }

    private fun parseCell(cellHtml: String): Triple<String, String, String>? {
        val withBreaks = cellHtml
            .replace(Regex("<br\s*/?>", RegexOption.IGNORE_CASE), "
")
            .replace(Regex("</(p|div|a)>", RegexOption.IGNORE_CASE), "
")
        val lines = decodeEntities(withBreaks.replace(Regex("<[^>]+>"), " "))
            .lines()
            .map { it.replace(Regex("[ \t]+"), " ").trim() }
            .filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        var first = lines[0]
        var teacher = lines.drop(1).joinToString(" ").trim()
        if (teacher.isEmpty() && first.contains("·")) {
            val parts = first.split("·").map { it.trim() }
            first = parts[0]
            teacher = parts.drop(1).joinToString(" ").trim()
        }

        var subject = first
        var room = ""
        val roomMatch = Regex("\s+((?:\d+/\d+[а-яА-Яa-zA-Z]?)|(?:М\s*с/з)|(?:М\d+)|(?:с/з))$").find(first)
        if (roomMatch != null) {
            room = roomMatch.groupValues[1].trim()
            subject = first.substring(0, roomMatch.range.first).trim()
        }

        if (teacher.isNotEmpty()) {
            teacher = Regex("([А-ЯЁ][а-яё-]+)\s+([А-ЯЁ])[а-яё-]+\s+([А-ЯЁ])[а-яё-]+")
                .replace(teacher, "$1 $2.$3.")
        }

        return Triple(subject, room, teacher)
    }

    private fun stripTags(html: String): String =
        decodeEntities(html.replace(Regex("<[^>]+>"), " ")).replace(Regex("\s+"), " ").trim()

    private fun decodeEntities(s: String): String = s
        .replace("&nbsp;", " ", true)
        .replace("&middot;", "·", true)
        .replace("&quot;", """, true)
        .replace("&amp;", "&", true)
}
