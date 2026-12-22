package ru.gpt.raspisanie

import androidx.activity.compose.BackHandler
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TeacherDayView(id: String, name: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val scope = rememberCoroutineScope()
    val baseDay = rememberSaveable { monday(startDay()).toEpochDay() }
    val base = LocalDate.ofEpochDay(baseDay)
    val pager = rememberPagerState(initialPage = pageOf(base, startDay())) { PAGES }
    val selected = dateOf(base, pager.currentPage)
    val start = monday(selected)
    val cache = remember(id) { mutableStateMapOf<LocalDate, Any>() } // String: ошибка, TeacherSchedule: данные
    val today = LocalDate.now()

    fun go(date: LocalDate, smooth: Boolean = true) {
        scope.launch {
            val page = pageOf(base, date)
            if (smooth) pager.animateScrollToPage(page) else pager.scrollToPage(page)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        ExtraHeader(name, onBack)
        Row(Modifier.fillMaxWidth().height(64.dp).weekSwipe(selected.toEpochDay(), { go(selected.minusWeeks(1), false) }, { go(selected.plusWeeks(1), false) }), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(24.dp).fillMaxHeight().clickable { go(selected.minusWeeks(1), false) }, Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Прошлая неделя")
            }
            for (i in 0L..5L) {
                val date = start.plusDays(i)
                val chosen = date == selected
                val colors = MaterialTheme.colorScheme
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(horizontal = 2.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (chosen) colors.primary else if (date == today) colors.primaryContainer else Color.Transparent)
                        .clickable { go(date) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(date.text("EE").uppercase(), fontSize = 11.sp, color = if (chosen) colors.onPrimary else colors.onSurfaceVariant)
                    Text(date.dayOfMonth.toString(), fontSize = 19.sp, fontWeight = FontWeight.Bold,
                        color = if (chosen) colors.onPrimary else colors.onSurface)
                }
            }
            Box(Modifier.width(24.dp).fillMaxHeight().clickable { go(selected.plusWeeks(1), false) }, Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Следующая неделя")
            }
        }
        Row(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(selected.text("d MMMM"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(selected.text("EEEE").replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected != startDay()) TextButton(onClick = { go(startDay(), false) }) { Text("Сегодня") }
        }

        HorizontalPager(state = pager, modifier = Modifier.weight(1f), pageSpacing = 16.dp) { page ->
            val date = dateOf(base, page)
            var progress by remember(date) { mutableStateOf("") }
            LaunchedEffect(date, id) {
                if (cache[date] == null) {
                    cache[date] = withContext(Dispatchers.IO) {
                        try {
                            TeacherScan.load(store, name, date) { progress = it }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (e is ParseException) (e.message ?: "Ошибка") else "Не удалось загрузить: ${e.message ?: e.javaClass.simpleName}"
                        }
                    }
                }
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (val s = cache[date]) {
                    null -> Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text(progress, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is String -> {
                        Text(s, color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText("Диагностика", store.sample))
                        }) { Text("Скопировать ответ сайта") }
                        OutlinedButton(onClick = { cache.remove(date) }) { Text("Повторить") }
                    }
                    is TeacherSchedule -> if (s.pairs.isNotEmpty()) {
                        s.pairs.forEach { pair -> TeacherPairCard(pair) }
                    } else {
                        Box(Modifier.fillMaxWidth().padding(top = 48.dp), Alignment.Center) {
                            Text("В этот день пар нет", style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Расписание преподавателя собирается из расписаний групп (запрос по преподавателю сайт не принимает).
 * Один проход по группам даёт расписание сразу ВСЕХ преподавателей на этот день, поэтому смена преподавателя мгновенна.
 */
object TeacherScan {
    private val mutex = kotlinx.coroutines.sync.Mutex()
    private val cache = HashMap<LocalDate, Pair<Long, Map<String, List<TeacherPair>>>>()
    private var groups: List<Group>? = null

    private fun norm(s: String) = s.lowercase().filter { it.isLetter() }

    suspend fun load(store: Store, name: String, date: LocalDate, progress: (String) -> Unit): TeacherSchedule = mutex.withLock {
        val now = System.currentTimeMillis()
        val hit = cache[date]?.takeIf { date < LocalDate.now() || now - it.first < 30 * 60_000L }
        val index = hit?.second ?: scan(store, date, progress).also { cache[date] = now to it }
        TeacherSchedule(index[norm(name)].orEmpty(), emptyList())
    }

    private suspend fun scan(store: Store, date: LocalDate, progress: (String) -> Unit): Map<String, List<TeacherPair>> =
        withContext(Dispatchers.IO) {
            val list = groups ?: Parser.groups(Site.page()).also { groups = it }
            val format = store.format ?: Site.formats.first()
            val gate = kotlinx.coroutines.sync.Semaphore(4)
            val done = java.util.concurrent.atomic.AtomicInteger()
            val failed = java.util.concurrent.atomic.AtomicInteger()
            val results = kotlinx.coroutines.coroutineScope {
                list.map { group ->
                    async {
                        gate.withPermit {
                            val pairs = try {
                                Parser.day(Site.day(group.id, date, format))
                            } catch (e: ParseException) {
                                emptyList() // у группы нет данных на этот день
                            } catch (e: java.io.IOException) {
                                if (failed.incrementAndGet() > 5) throw e
                                emptyList()
                            }
                            progress("Ищу по группам: ${done.incrementAndGet()} из ${list.size}")
                            kotlinx.coroutines.delay(100)
                            group.name to pairs
                        }
                    }
                }.awaitAll()
            }
            val byTeacher = HashMap<String, LinkedHashMap<Triple<Int, String, String>, MutableList<String>>>()
            for ((groupName, pairs) in results) for (para in pairs) for (lesson in para.lessons) {
                val key = norm(lesson.teacher)
                if (key.isEmpty()) continue
                byTeacher.getOrPut(key) { LinkedHashMap() }
                    .getOrPut(Triple(para.number, lesson.subject, lesson.room)) { mutableListOf() }.add(groupName)
            }
            byTeacher.mapValues { (_, found) ->
                found.entries.groupBy { it.key.first }.toSortedMap().map { (number, items) ->
                    TeacherPair(number, items.map { TeacherEntry(it.key.second, it.key.third, it.value.distinct()) })
                }
            }
        }
}

@Composable
private fun TeacherPairCard(pair: TeacherPair) {
    val colors = MaterialTheme.colorScheme
    val dark = isDark()
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer) {
        Row(Modifier.height(IntrinsicSize.Min).padding(14.dp)) {
            Box(Modifier.fillMaxHeight().width(4.dp).background(subjectColor(pair.entries.first().subject, dark), CircleShape))
            Text(pair.number.toString(), Modifier.width(44.dp).padding(start = 10.dp),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = colors.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.entries.forEach { e ->
                    Column {
                        Row(verticalAlignment = Alignment.Top) {
                            Text(e.subject, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (e.room.isNotEmpty()) {
                                Surface(Modifier.padding(start = 8.dp), shape = RoundedCornerShape(8.dp), color = colors.surfaceVariant) {
                                    Text(e.room, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        if (e.groups.isNotEmpty()) {
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                e.groups.forEach { g ->
                                    Surface(shape = CircleShape, color = colors.primaryContainer) {
                                        Text(g, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelLarge,
                                            color = colors.onPrimaryContainer)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Статистика ----------------

private fun norm(s: String) = s.lowercase().replace("3д", "3d").filter { it.isLetterOrDigit() }

/** Правило «А + Б»: оба названия считаются одним предметом (один предмет, разделённый на подгруппы). */
private fun mergeName(subject: String, rules: List<List<String>>): String {
    val n = norm(subject)
    for (parts in rules) if (parts.any { n.contains(norm(it)) }) return parts.joinToString(" + ")
    return subject
}

private fun resolve(name: String, aliases: Map<String, String>): String {
    var x = name
    repeat(6) { x = aliases[x] ?: return x }
    return x
}

private data class Stats(val rows: List<Pair<String, Int>>, val days: Int, val missing: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val version by store.version.collectAsState()
    val busy by Sync.busy.collectAsState()
    var range by rememberSaveable { mutableStateOf(0) } // 0 эта неделя, 1 прошлая неделя, 2 месяц

    val today = LocalDate.now()
    val from = when (range) {
        0 -> monday(today)
        1 -> monday(today).minusWeeks(1)
        2 -> today.withDayOfMonth(1)
        else -> LocalDate.of(if (today.monthValue >= 9) today.year else today.year - 1, 9, 1) // начало учебного года
    }
    val to = if (range == 1) monday(today).minusDays(1) else today
    LaunchedEffect(range) { Sync.startHistory(context, from) }

    val stats = remember(version, range) {
        val counts = linkedMapOf<String, Int>()
        val aliases = store.aliases()
        val hiddenSet = store.hiddenStats()
        val rules = store.mergeRules.lines().map { line -> line.split('+').map { it.trim() }.filter { it.isNotEmpty() } }.filter { it.size >= 2 }
        var days = 0; var missing = 0
        var day = from
        while (!day.isAfter(to)) {
            if (day.dayOfWeek != DayOfWeek.SUNDAY) {
                val item = store.day(day)
                if (item == null) missing++
                else if (item.published) {
                    days++
                    item.pairs.forEach { pair ->
                        pair.lessons.map { resolve(mergeName(it.subject.trim(), rules), aliases) }.filter { it.isNotEmpty() && it !in hiddenSet }.toSet().forEach { name ->
                            counts[name] = (counts[name] ?: 0) + 1
                        }
                    }
                }
            }
            day = day.plusDays(1)
        }
        Stats(counts.entries.sortedByDescending { it.value }.map { it.key to it.value }, days, missing)
    }
    val colors = MaterialTheme.colorScheme
    val dark = isDark()
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    val scroll = rememberScrollState()
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val density = LocalDensity.current
    var dragName by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var overName by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var pickFor by remember { mutableStateOf<String?>(null) }
    var mergePair by remember { mutableStateOf<Pair<String, String>?>(null) }
    val total = stats.rows.sumOf { it.second }
    val top = stats.rows.maxOfOrNull { it.second } ?: 1


    // Тянем карточку к верхнему или нижнему краю: список сначала едет медленно, потом всё быстрее
    LaunchedEffect(dragName) {
        if (dragName == null) return@LaunchedEffect
        val zone = with(density) { 110.dp.toPx() }
        var held = 0f
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val ms = (now - last) / 1_000_000f
            last = now
            val top = viewport.top + zone
            val bottom = viewport.bottom - zone
            val dir = if (pointer.y < top) -1 else if (pointer.y > bottom) 1 else 0
            if (dir == 0) {
                held = 0f
            } else {
                held += ms
                val depth = (if (dir < 0) (top - pointer.y) else (pointer.y - bottom)) / zone
                val ramp = (held / 1400f).coerceIn(0f, 1f)
                val speed = (3f + 34f * ramp * ramp) * (0.4f + 0.6f * depth.coerceIn(0f, 1f))
                val consumed = scroll.scrollBy(dir * speed * ms / 16f)
                dragOffset += Offset(0f, consumed) // карточка остаётся под пальцем
                val current = dragName
                overName = bounds.entries.firstOrNull { it.key != current && it.value.contains(pointer) }?.key
            }
        }
    }

    menuFor?.let { name ->
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text(name) },
            text = {
                Column {
                    listOf("Копировать название", "Объединить с…", "Скрыть из статистики").forEachIndexed { i, label ->
                        Text(label, Modifier.fillMaxWidth().clickable {
                            menuFor = null
                            when (i) {
                                0 -> {
                                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Предмет", name))
                                    android.widget.Toast.makeText(context, "Скопировано", android.widget.Toast.LENGTH_SHORT).show()
                                }
                                1 -> pickFor = name
                                else -> store.hideStat(name)
                            }
                        }.padding(vertical = 14.dp), style = MaterialTheme.typography.titleMedium,
                            color = if (i == 2) colors.error else colors.onSurface)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menuFor = null }) { Text("Закрыть") } },
        )
    }
    pickFor?.let { from ->
        AlertDialog(
            onDismissRequest = { pickFor = null },
            title = { Text("Объединить «$from» с…") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    stats.rows.map { it.first }.filter { it != from }.forEach { other ->
                        Text(other, Modifier.fillMaxWidth().clickable { pickFor = null; mergePair = from to other }.padding(vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge)
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickFor = null }) { Text("Отмена") } },
        )
    }
    mergePair?.let { (a, b) ->
        var choice by remember(a, b) { mutableStateOf(b) }
        var custom by remember(a, b) { mutableStateOf("") }
        val sum = (stats.rows.find { it.first == a }?.second ?: 0) + (stats.rows.find { it.first == b }?.second ?: 0)
        AlertDialog(
            onDismissRequest = { mergePair = null },
            title = { Text("Сложить часы: $sum п. · ${sum * 2} ч") },
            text = {
                Column {
                    Text("Какое название оставить?", color = colors.onSurfaceVariant)
                    listOf(b, a).forEach { option ->
                        Row(Modifier.fillMaxWidth().clickable { choice = option }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = choice == option, onClick = { choice = option })
                            Text(option, Modifier.weight(1f))
                        }
                    }
                    Row(Modifier.fillMaxWidth().clickable { choice = "" }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = choice == "", onClick = { choice = "" })
                        Text("Своё название")
                    }
                    if (choice == "") {
                        OutlinedTextField(custom, { custom = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Например: Практика") })
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = choice != "" || custom.isNotBlank(), onClick = {
                    store.mergeStats(a, b, if (choice == "") custom.trim() else choice)
                    mergePair = null
                }) { Text("Объединить") }
            },
            dismissButton = { TextButton(onClick = { mergePair = null }) { Text("Отмена") } },
        )
    }

    Column(Modifier.fillMaxSize().onGloballyPositioned { viewport = it.boundsInRoot() }.padding(horizontal = 12.dp).verticalScroll(scroll)) {
        ExtraHeader("Статистика", onBack)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Неделя", 1 to "Прошлая", 2 to "Месяц", 3 to "Весь год").forEach { (key, label) ->
                FilterChip(selected = range == key, onClick = { range = key }, label = { Text(label) })
            }
        }
        Text("${from.text("d MMMM")} – ${to.text("d MMMM")}", Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant)
        if (busy) Text(if (range == 3) "Подгружаю прошедшие дни учебного года, это разовая загрузка на пару минут…" else "Подгружаю прошедшие недели…", Modifier.padding(top = 4.dp), color = colors.primary)

        // Две крупные плитки разного цвета: пары и часы не сливаются
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(22.dp), color = colors.primary) {
                Column(Modifier.padding(16.dp)) {
                    Text(total.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, color = colors.onPrimary)
                    Text("пар", color = colors.onPrimary)
                }
            }
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(22.dp), color = colors.inverseSurface) {
                Column(Modifier.padding(16.dp)) {
                    Text((total * 2).toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, color = colors.inverseOnSurface)
                    Text("академических часов", color = colors.inverseOnSurface)
                }
            }
        }

        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (stats.rows.isEmpty()) Text("Нет данных за этот период", color = colors.onSurfaceVariant)
            stats.rows.forEach { (name, pairs) ->
                val tint = subjectColor(name, dark)
                val dragging = dragName == name
                Surface(
                    modifier = Modifier.fillMaxWidth()
                        .onGloballyPositioned { bounds[name] = it.boundsInRoot() }
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            if (dragging) { translationX = dragOffset.x; translationY = dragOffset.y; scaleX = 1.03f; scaleY = 1.03f; alpha = 0.92f }
                        }
                        .pointerInput(name) {
                            var moved = 0f
                            detectDragGesturesAfterLongPress(
                                onDragStart = { start ->
                                    dragName = name; dragOffset = Offset.Zero; moved = 0f
                                    pointer = (bounds[name]?.topLeft ?: Offset.Zero) + start
                                },
                                onDrag = { change, delta ->
                                    change.consume()
                                    dragOffset += delta; pointer += delta; moved += delta.getDistance()
                                    overName = bounds.entries.firstOrNull { it.key != name && it.value.contains(pointer) }?.key
                                },
                                onDragEnd = {
                                    val target = overName
                                    if (target != null) mergePair = name to target else if (moved < 16f) menuFor = name
                                    dragName = null; dragOffset = Offset.Zero; overName = null
                                },
                                onDragCancel = { dragName = null; dragOffset = Offset.Zero; overName = null },
                            )
                        },
                    shape = RoundedCornerShape(18.dp), color = colors.surfaceContainer,
                    border = if (overName == name) BorderStroke(3.dp, colors.primary) else null,
                    shadowElevation = if (dragging) 12.dp else 0.dp,
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(pairs.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = colors.primary)
                            Text(" п", Modifier.padding(end = 10.dp), color = colors.primary)
                            Surface(shape = RoundedCornerShape(10.dp), color = colors.inverseSurface) {
                                Text("${pairs * 2} ч", Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    fontWeight = FontWeight.Bold, color = colors.inverseOnSurface)
                            }
                        }
                        LinearProgressIndicator(progress = { pairs.toFloat() / top }, Modifier.fillMaxWidth().padding(top = 10.dp).height(6.dp),
                            color = tint, trackColor = colors.surfaceVariant)
                    }
                }
            }
        }
        if (stats.rows.isNotEmpty()) {
            Text("Удерживайте предмет: меню (копировать, объединить, скрыть). Перетащите его на другой, чтобы сложить часы.",
                Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (store.hiddenStats().isNotEmpty() || store.aliases().isNotEmpty()) {
            TextButton(onClick = { store.resetStatEdits() }) {
                Text("Скрыто: ${store.hiddenStats().size}, объединено: ${store.aliases().size}. Сбросить всё")
            }
        }
        Text("Пара = 2 академических часа. Дней с расписанием: ${stats.days}." +
            (if (stats.missing > 0) " Не загружено дней: ${stats.missing}." else "") +
            " Если пару отменили или заменили, а на сайте расписание не поправили, здесь это не видно.",
            Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}
