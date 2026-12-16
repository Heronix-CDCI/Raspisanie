package ru.gpt.raspisanie

// Разбор страниц сайта техникума. Здесь нет ничего Android-специфичного.

data class Lesson(val subject: String, val room: String, val teacher: String)
data class Para(val number: Int, val lessons: List<Lesson>)
/** «Разговоры о важном» не пара: они вырезаются из расписания везде. */
fun isTalk(subject: String) = subject.lowercase().let { "разговор" in it && "важн" in it }

fun countedPairs(pairs: List<Para>) = pairs.count { it.lessons.isNotEmpty() }

data class TeacherEntry(val subject: String, val room: String, val groups: List<String>)
data class TeacherPair(val number: Int, val entries: List<TeacherEntry>)
/** raw: очищенный текст ответа сайта, показывается, если разобрать структуру не удалось. */
data class TeacherSchedule(val pairs: List<TeacherPair>, val raw: List<String>)

data class Group(val name: String, val id: String)

class ParseException(message: String) : Exception(message)

object Parser {
    private val ci = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    private val selectRx = Regex("<select[^>]*>(.*?)</select>", ci)
    private val optionRx = Regex("<option([^>]*)>([^<]*)", ci)
    private val valueRx = Regex("value\\s*=\\s*[\"']?([^\"'>\\s]*)", ci)
    private val groupNameRx = Regex("^[А-ЯЁ]{1,4}-\\d/\\d{2}.*")
    private val pairRx = Regex("^(первая|вторая|третья|четв[её]ртая|пятая|шестая|седьмая|восьмая)(\\s+пара)?\\s*:?$", RegexOption.IGNORE_CASE)
    private val pairWords = listOf("пер", "вто", "тре", "чет", "пят", "шес", "сед", "вос")
    private const val TEACHER = "[А-ЯЁ][А-Яа-яЁё\\- ]*?\\s(?:[А-ЯЁ]\\.|\\.)\\s?(?:[А-ЯЁ]\\.|\\.)"
    private val teacherRx = Regex("^$TEACHER$")
    private val subjectAndTeacherRx = Regex("^(.*\\([^()]*\\))\\s*($TEACHER)$")
    private val roomRx = Regex("\\(([^()]*)\\)\\s*$")
    private val junk = setOf("закрыть", "×", "x", "просмотр", "нет данных")

    fun decode(s: String) = s.replace("&nbsp;", " ").replace('\u00a0', ' ')
        .replace("&quot;", "\"").replace("&laquo;", "«").replace("&raquo;", "»")
        .replace("&ndash;", "–").replace("&mdash;", "—").replace("&#039;", "'").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    fun groups(html: String): List<Group> {
        val lists = selectRx.findAll(html).map { select ->
            optionRx.findAll(select.groupValues[1]).mapNotNull { o ->
                val name = decode(o.groupValues[2]).trim()
                val id = valueRx.find(o.groupValues[1])?.groupValues?.get(1) ?: name
                if (name.any { it.isDigit() } && id.isNotBlank() && id != "0") Group(name, id) else null
            }.toList()
        }.toList()
        val best = lists.maxByOrNull { list -> list.count { groupNameRx.matches(it.name) } }
        if (best == null || best.none { groupNameRx.matches(it.name) }) {
            throw ParseException("На странице сайта не найден список групп")
        }
        return best
    }

    private val teacherNameRx = Regex("^[А-ЯЁ][А-Яа-яЁё\\- ]+\\s(?:[А-ЯЁ]\\.|\\.)\\s?(?:[А-ЯЁ]\\.|\\.)$")
    private val shortGroupRx = Regex("^\\d{2}-[А-ЯЁ]+$")

    fun teachers(html: String): List<Group> {
        val lists = selectRx.findAll(html).map { select ->
            optionRx.findAll(select.groupValues[1]).mapNotNull { o ->
                val name = decode(o.groupValues[2]).trim()
                val id = valueRx.find(o.groupValues[1])?.groupValues?.get(1) ?: ""
                if (id.isNotBlank() && id != "0" && teacherNameRx.matches(name) && !name.contains("практика", true)) Group(name, id) else null
            }.toList()
        }.toList()
        val best = lists.maxByOrNull { it.size }
        if (best == null || best.isEmpty()) throw ParseException("На странице сайта не найден список преподавателей")
        return best
    }

    /** Строка «ИС-4/24 (306М)» это группа и кабинет, строка под ней: предмет. */
    fun teacherDay(html: String): TeacherSchedule {
        if (html.contains("<html", ignoreCase = true)) throw ParseException("Сайт вернул целую страницу вместо расписания")
        val raw = lines(html).filter { it.lowercase() !in junk }
        val pairs = sortedMapOf<Int, MutableList<TeacherEntry>>()
        var number = 0
        var groups = emptyList<String>()
        var room = ""
        var subject = ""
        var open = false
        fun flush() {
            if (number > 0 && open && (groups.isNotEmpty() || subject.isNotEmpty())) {
                pairs.getOrPut(number) { mutableListOf() }.add(TeacherEntry(subject.trim(), room, groups))
            }
            groups = emptyList(); room = ""; subject = ""; open = false
        }
        for (line in raw) {
            if (pairRx.matches(line)) {
                flush()
                number = pairWords.indexOf(line.lowercase().take(3)) + 1
                continue
            }
            if (number == 0) continue // дата и имя преподавателя
            val roomMatch = roomRx.find(line)
            val rest = (if (roomMatch != null) line.substring(0, roomMatch.range.first) else line).trim()
            val tokens = rest.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
            val onlyGroups = tokens.isNotEmpty() && tokens.all { groupNameRx.matches(it) || shortGroupRx.matches(it) }
            when {
                onlyGroups -> {
                    flush()
                    groups = tokens; room = roomMatch?.groupValues?.get(1)?.trim() ?: ""; open = true
                }
                rest.isEmpty() -> {} // только кабинет без группы: пары нет
                open && subject.isEmpty() -> subject = rest
                open -> subject += " $rest"
                else -> { flush(); subject = rest; room = roomMatch?.groupValues?.get(1)?.trim() ?: ""; open = true }
            }
        }
        flush()
        return TeacherSchedule(pairs.filter { it.value.isNotEmpty() }.map { TeacherPair(it.key, it.value) }, raw)
    }

    private val selectFullRx = Regex("<select([^>]*)>(.*?)</select>", ci)

    /** Атрибуты name и id списка преподавателей: по ним угадывается имя поля запроса. */
    fun teacherSelectNames(html: String): List<String> {
        val block = selectFullRx.findAll(html).maxByOrNull { m ->
            optionRx.findAll(m.groupValues[2]).count { teacherNameRx.matches(decode(it.groupValues[2]).trim()) }
        } ?: return emptyList()
        return listOf("name", "id").mapNotNull {
            Regex("\\b$it\\s*=\\s*[\"']([^\"']+)", RegexOption.IGNORE_CASE).find(block.groupValues[1])?.groupValues?.get(1)
        }.distinct()
    }

    fun lines(html: String): List<String> {
        val text = html
            .replace(Regex("<(script|style)[^>]*>.*?</\\1>", ci), " ")
            .replace(Regex("<!--.*?-->", ci), " ")
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .replace(Regex("</?(b|strong|i|em|u|font|small|sup|sub)(\\s[^>]*)?>", ci), "")
            .replace(Regex("<[^>]+>"), "\n")
        val result = mutableListOf<String>()
        for (raw in decode(text).split('\n')) {
            val line = raw.replace(Regex(" {2,}"), " ").trim()
            if (line.isEmpty()) continue
            // Кабинет мог оказаться в отдельном теге: склеиваем, пока скобка не закрыта
            val last = result.lastOrNull()
            if (last != null && last.count { it == '(' } > last.count { it == ')' }) {
                val space = if (last.endsWith("(") || line.startsWith(")")) "" else " "
                result[result.lastIndex] = last + space + line
            } else {
                result.add(line)
            }
        }
        return result
    }

    /** Пустой список: на этот день расписания нет. Номера пар без занятий сохраняются. */
    fun day(html: String): List<Para> {
        if (html.contains("<html", ignoreCase = true)) {
            throw ParseException("Сайт вернул целую страницу вместо расписания")
        }
        val pairs = sortedMapOf<Int, MutableList<Lesson>>()
        var current: MutableList<Lesson>? = null
        var subject: String? = null

        fun add(name: String, teacher: String) {
            val room = roomRx.find(name)
            val title = if (room != null) name.substring(0, room.range.first).trim() else name
            current?.add(Lesson(title, room?.groupValues?.get(1)?.trim() ?: "", teacher))
        }
        fun flush() {
            subject?.let { add(it, "") }
            subject = null
        }

        val all = lines(html)
        for (line in all) {
            if (pairRx.matches(line)) {
                flush()
                val number = pairWords.indexOf(line.lowercase().take(3)) + 1
                current = pairs.getOrPut(number) { mutableListOf() }
                continue
            }
            val target = current ?: continue
            if (line.lowercase() in junk || line.all { !it.isLetterOrDigit() }) continue
            val both = subjectAndTeacherRx.find(line)
            val pending = subject
            when {
                both != null -> {
                    flush()
                    add(both.groupValues[1], both.groupValues[2])
                }
                teacherRx.matches(line) -> when {
                    pending != null -> { add(pending, line); subject = null }
                    target.isNotEmpty() && target.last().teacher.isEmpty() ->
                        target[target.lastIndex] = target.last().copy(teacher = line)
                    else -> add(line.trimEnd('.', ' '), "")
                }
                line.startsWith("(") && line.endsWith(")") && pending != null -> subject = "$pending $line"
                else -> { flush(); subject = line }
            }
        }
        flush()
        if (pairs.isEmpty() && all.none { it.contains("нет данных", ignoreCase = true) }) {
            throw ParseException("Не удалось разобрать ответ сайта: возможно, изменился формат")
        }
        val clean = pairs.map { Para(it.key, it.value.filterNot { lesson -> isTalk(lesson.subject) }) }
        if (clean.all { it.lessons.isEmpty() }) return emptyList()
        return clean
    }
}
