package ru.gpt.raspisanie

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
private fun ExtraHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
        Text(title, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}

// ---------------- Преподаватели ----------------

@Composable
fun TeacherScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var teachers by remember { mutableStateOf<List<Group>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var chosenId by rememberSaveable { mutableStateOf("") }
    var chosenName by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(attempt) {
        error = null
        try {
            teachers = withContext(Dispatchers.IO) { Parser.teachers(Site.page()) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = if (e is ParseException) e.message else "Не удалось открыть сайт техникума. Проверьте интернет."
        }
    }
    BackHandler(chosenId.isNotEmpty()) { chosenId = "" }

    if (chosenId.isNotEmpty()) {
        TeacherDayView(chosenId, chosenName) { chosenId = "" }
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        ExtraHeader("Преподаватели", onBack)
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Фамилия") }, leadingIcon = { Icon(Icons.Filled.Search, null) })
        val list = teachers
        val problem = error
        when {
            problem != null -> Column(Modifier.padding(16.dp)) {
                Text(problem, color = MaterialTheme.colorScheme.error)
                Button(onClick = { attempt++ }, modifier = Modifier.padding(top = 12.dp)) { Text("Повторить") }
            }
            list == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            else -> LazyColumn(Modifier.padding(top = 8.dp)) {
                items(list.filter { it.name.lowercase().contains(query.lowercase().trim()) }) { teacher ->
                    Text(teacher.name, Modifier.fillMaxWidth().clickable {
                        chosenId = teacher.id; chosenName = teacher.name
                    }.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun TeacherDayView(id: String, name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    var epoch by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    val date = LocalDate.ofEpochDay(epoch)
    var state by remember { mutableStateOf<Any?>(null) } // null: грузим, String: ошибка, TeacherSchedule: данные

    LaunchedEffect(epoch) {
        state = null
        state = withContext(Dispatchers.IO) {
            try {
                Parser.teacherDay(Site.teacherDay(id, name, date, store))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is ParseException) (e.message ?: "Ошибка") else "Не удалось загрузить: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        ExtraHeader(name, onBack)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { epoch -= 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Раньше") }
            Column(Modifier.weight(1f)) {
                Text(date.text("d MMMM"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(date.text("EEEE").replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { epoch += 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Позже") }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (val s = state) {
                null -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
                is String -> Text(s, color = MaterialTheme.colorScheme.error)
                is TeacherSchedule -> if (s.pairs.isNotEmpty()) {
                    s.pairs.forEach { pair ->
                        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                            Row(Modifier.padding(14.dp)) {
                                Text(pair.number.toString(), Modifier.width(36.dp), style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.entries.forEach { e ->
                                        Column {
                                            Text(e.subject + if (e.room.isNotEmpty()) " (${e.room})" else "",
                                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            if (e.groups.isNotEmpty()) {
                                                Text(e.groups.joinToString(", "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (s.raw.any { it.contains("нет данных", ignoreCase = true) } || s.raw.isEmpty()) {
                    Text("В этот день у преподавателя пар нет", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Не удалось разложить ответ сайта по парам, вот он как есть:", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(s.raw.joinToString("\n"))
                }
            }
        }
    }
}

// ---------------- Статистика ----------------

private data class Stats(val rows: List<Pair<String, Int>>, val talks: Int, val days: Int, val missing: Int)

private fun isTalk(subject: String) = subject.lowercase().let { "разговор" in it && "важн" in it }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val version by store.version.collectAsState()
    val busy by Sync.busy.collectAsState()
    var range by rememberSaveable { mutableStateOf(0) } // 0 эта неделя, 1 прошлая неделя, 2 месяц

    LaunchedEffect(Unit) { Sync.startHistory(context) }

    val today = LocalDate.now()
    val from = when (range) {
        0 -> monday(today)
        1 -> monday(today).minusWeeks(1)
        else -> today.withDayOfMonth(1)
    }
    val to = if (range == 1) monday(today).minusDays(1) else today

    val stats = remember(version, range) {
        val counts = linkedMapOf<String, Int>()
        var talks = 0; var days = 0; var missing = 0
        var day = from
        while (!day.isAfter(to)) {
            if (day.dayOfWeek != DayOfWeek.SUNDAY) {
                val item = store.day(day)
                if (item == null) missing++
                else if (item.published) {
                    days++
                    item.pairs.forEach { pair ->
                        pair.lessons.map { it.subject.trim() }.filter { it.isNotEmpty() }.toSet().forEach { name ->
                            if (isTalk(name)) talks++ else counts[name] = (counts[name] ?: 0) + 1
                        }
                    }
                }
            }
            day = day.plusDays(1)
        }
        Stats(counts.entries.sortedByDescending { it.value }.map { it.key to it.value }, talks, days, missing)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).verticalScroll(rememberScrollState())) {
        ExtraHeader("Статистика", onBack)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Неделя", 1 to "Прошлая", 2 to "Месяц").forEach { (key, label) ->
                FilterChip(selected = range == key, onClick = { range = key }, label = { Text(label) })
            }
        }
        Text("${from.text("d MMMM")} – ${to.text("d MMMM")}", Modifier.padding(top = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (busy) Text("Подгружаю прошедшие недели…", Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.primary)

        Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (stats.rows.isEmpty()) Text("Нет данных за этот период")
                stats.rows.forEach { (name, pairs) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("$pairs п. · ${pairs * 2} ч", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
                if (stats.rows.isNotEmpty()) {
                    HorizontalDivider()
                    val total = stats.rows.sumOf { it.second }
                    Row {
                        Text("Всего", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text("$total п. · ${total * 2} ч", fontWeight = FontWeight.Bold)
                    }
                }
                if (stats.talks > 0) {
                    Text("Разговоры о важном (не входят в итог): ${stats.talks}", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text("Одна пара считается как 2 академических часа. Учтены дни с расписанием на сайте: ${stats.days}." +
            (if (stats.missing > 0) " Не загружено дней: ${stats.missing}." else "") +
            " Если пару отменили или заменили, а на сайте расписание не поправили, здесь это не видно.",
            Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
