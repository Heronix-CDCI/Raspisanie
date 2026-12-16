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

    // Какое поле сайт ждёт для преподавателя, неизвестно: берём из страницы и пробуем по очереди
    private val teacherForms = listOf(
        "id_teacher={id}", "teacher_id={id}", "prepod={id}", "id_prepod={id}", "prep={id}", "teacher={id}",
        "id={id}&type=teacher", "id={id}&teacher=1", "id={id}&mode=teacher", "id={id}&prepod=1", "t={id}",
    )

    private fun norm(s: String) = s.lowercase().filter { it.isLetter() }

    private fun looksLikeForm(html: String) =
        html.contains("<select", true) || html.contains("<option", true) || html.contains("<html", true)

    /** Верный ответ: в самом начале стоит имя этого преподавателя (оранжевая полоса на сайте). */
    private fun isOwn(html: String, name: String) = !looksLikeForm(html) && Parser.lines(html).take(5).any { norm(it) == norm(name) }

    fun teacherDay(id: String, name: String, date: LocalDate, store: Store): String {
        val format = store.format ?: formats.first()
        val day = date.format(DateTimeFormatter.ofPattern(format))
        fun body(form: String) = form.replace("{id}", enc(id)) + "&date=${enc(day)}&modal2=true"
        val pageHtml = page() // заодно cookies
        val known = store.teacherForm
        if (known.isNotEmpty()) {
            val html = request(body(known))
            if (isOwn(html, name)) return html
            store.teacherForm = ""
        }
        val dynamic = Parser.teacherSelectNames(pageHtml).flatMap { listOf("$it={id}", "id={id}&$it={id}") }
        val report = StringBuilder()
        val code = Regex("[^\\n]{0,300}modal2[^\\n]{0,300}").findAll(pageHtml).take(4).joinToString("\n")
        for (form in (dynamic + teacherForms).distinct()) {
            Thread.sleep(200)
            val html = request(body(form))
            if (isOwn(html, name)) { store.teacherForm = form; return html }
            report.append("[").append(form).append("] ")
                .append(Parser.lines(html).take(5).joinToString(" | ").take(200)).append("\n")
        }
        store.sample = "Преподаватель $name ($id), $day\nПоля списка: ${Parser.teacherSelectNames(pageHtml)}\n" +
            "Код страницы:\n$code\n\nОтветы:\n$report"
        throw ParseException("Сайт не отдал расписание преподавателя. Нажмите «Скопировать ответ сайта» и пришлите мне.")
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
