package ru.gpt.raspisanie

import java.net.CookieHandler
import java.net.CookieManager
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object Site {
    private const val PAGE = "https://guspoliteh.ru/studentu/raspisanie-zanyatiy/"
    val formats = listOf("dd.MM.yyyy", "yyyy-MM-dd", "dd-MM-yyyy")

    init {
        if (CookieHandler.getDefault() == null) CookieHandler.setDefault(CookieManager())
    }

    /** GET страницы: список групп и cookies. */
    fun page(): String = request(null)

    fun day(groupId: String, date: LocalDate, format: String): String {
        val day = date.format(DateTimeFormatter.ofPattern(format))
        return request("id=${enc(groupId)}&date=${enc(day)}&modal2=true")
    }

    // Какое поле сайт ждёт для преподавателя, мне неизвестно: пробуем по очереди, верный вариант запоминаем
    private val teacherForms = listOf(
        "teacher={id}", "id_teacher={id}", "teacher_id={id}", "prepod={id}", "id_prepod={id}", "prep={id}",
        "id={id}&type=teacher", "id={id}&teacher=1", "id={id}&mode=teacher", "id={id}&prepod=1", "t={id}",
    )
    private var cookiesAt = 0L

    private fun looksLikeForm(html: String) =
        html.contains("<select", true) || html.contains("<option", true) || html.contains("<html", true)

    private fun hasSchedule(html: String) = !looksLikeForm(html) && Parser.lines(html).any {
        Regex("^(первая|вторая|третья|четв[её]ртая|пятая|шестая|седьмая|восьмая)", RegexOption.IGNORE_CASE).containsMatchIn(it)
    }

    fun teacherDay(id: String, name: String, date: LocalDate, store: Store): String {
        val format = store.format ?: formats.first()
        val day = date.format(DateTimeFormatter.ofPattern(format))
        fun body(i: Int) = teacherForms[i].replace("{id}", enc(id)) + "&date=${enc(day)}&modal2=true"
        if (System.currentTimeMillis() - cookiesAt > 10 * 60_000L) { page(); cookiesAt = System.currentTimeMillis() }
        val known = store.teacherVariant
        if (known >= 0) {
            val html = request(body(known))
            if (looksLikeForm(html)) { store.teacherVariant = -1 } else return html
        }
        val report = StringBuilder()
        var empty: String? = null
        for (i in teacherForms.indices) {
            Thread.sleep(200)
            val html = request(body(i))
            report.append("[").append(teacherForms[i]).append("] ")
                .append(Parser.lines(html).take(6).joinToString(" | ").take(220)).append("\n")
            if (hasSchedule(html)) { store.teacherVariant = i; return html }
            if (empty == null && !looksLikeForm(html) && html.contains("нет данных", true)) empty = html
        }
        store.sample = "Преподаватель $name ($id), $day\n$report"
        // «Нет данных» подходит всем вариантам одинаково, поэтому способ не запоминаем
        empty?.let { return it }
        throw ParseException("Сайт не отдал расписание преподавателя. Выберите другой день или скопируйте диагностику.")
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Три попытки: на пробуждении телефона интернет и DNS часто появляются не сразу. */
    private fun request(body: String?): String {
        var last: java.io.IOException? = null
        repeat(3) { attempt ->
            try {
                return requestOnce(body)
            } catch (e: java.io.IOException) {
                last = e
                if (attempt < 2) Thread.sleep(2000L * (attempt + 1))
            }
        }
        throw last!!
    }

    private fun requestOnce(body: String?): String {
        val c = URL(PAGE).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Raspisanie/${BuildConfig.VERSION_NAME}")
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                c.setRequestProperty("X-Requested-With", "XMLHttpRequest")
                c.setRequestProperty("Referer", PAGE)
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            if (c.responseCode != 200) throw java.io.IOException("Сайт ответил кодом ${c.responseCode}")
            val cyrillic = c.contentType?.contains("1251") == true
            return c.inputStream.use { it.readBytes() }.toString(charset(if (cyrillic) "windows-1251" else "UTF-8"))
        } finally {
            c.disconnect()
        }
    }
}
