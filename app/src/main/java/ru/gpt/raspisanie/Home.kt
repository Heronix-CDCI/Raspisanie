package ru.gpt.raspisanie

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.min

private fun today() = LocalDate.now()

fun epoch0(d: LocalDate) = d.toEpochDay()

// В воскресенье открываем следующий понедельник: полоса дней идёт Пн-Сб
fun startDay() = today().let { if (it.dayOfWeek == DayOfWeek.SUNDAY) it.plusDays(1) else it }

// Листание свайпом: одна страница на день, воскресенья пропускаются
const val PAGES = 6000
const val CENTER = 3000

fun dateOf(base: LocalDate, page: Int): LocalDate =
    base.plusWeeks(Math.floorDiv(page - CENTER, 6).toLong()).plusDays(Math.floorMod(page - CENTER, 6).toLong())

fun pageOf(base: LocalDate, date: LocalDate): Int =
    (CENTER + ChronoUnit.WEEKS.between(base, monday(date)) * 6 + min(date.dayOfWeek.value - 1, 5)).toInt()
        .coerceIn(0, PAGES - 1)

private fun pairsWord(n: Int) = when {
    n % 10 == 1 && n % 100 != 11 -> "пара"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "пары"
    else -> "пар"
}

private fun weekend(date: LocalDate) = date.dayOfWeek >= DayOfWeek.SATURDAY

private fun status(date: LocalDate, day: Day?) = when {
    day == null -> "…"
    day.published -> "${day.count} ${pairsWord(day.count)}"
    weekend(date) || date < today() -> "выходной"
    else -> "ждём распи­сание"
}

@Composable
private fun isResumed(): Boolean {
    val owner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { source, _ ->
            resumed = source.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return resumed
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(requested: LocalDate?, onRequestedShown: () -> Unit, onGroup: () -> Unit, onSettings: () -> Unit, onTeachers: () -> Unit, onStats: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val version by store.version.collectAsState()
    val busy by Sync.busy.collectAsState()
    val scope = rememberCoroutineScope()
    val baseDay = rememberSaveable { monday(startDay()).toEpochDay() }
    val base = LocalDate.ofEpochDay(baseDay)
    val pager = rememberPagerState(initialPage = pageOf(base, startDay())) { PAGES }
    val selected = dateOf(base, pager.currentPage)
    val start = monday(selected)
    val group = remember(version) { store.group }
    val classic = remember(version) { store.style == 1 }
    val holiday = remember(version) { store.holidayActive() }
    val bells = remember(version) { Bells.parse(store.bells) }
    val day = remember(version, selected) { store.day(selected) }
    val settled = dateOf(base, pager.settledPage)
    val settledMark = remember(version, settled) { store.day(settled)?.mark }
    val visible = isResumed()
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var refreshing by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var dateW by remember { mutableStateOf(0) }
    var toast by remember { mutableStateOf<android.widget.Toast?>(null) }

    fun go(date: LocalDate, smooth: Boolean = true) {
        scope.launch {
            val page = pageOf(base, date)
            if (smooth) pager.animateScrollToPage(page) else pager.scrollToPage(page)
        }
    }

    LaunchedEffect(requested) {
        if (requested != null) {
            pager.scrollToPage(pageOf(base, requested))
            onRequestedShown()
        }
    }
    LaunchedEffect(visible) {
        while (visible) {
            now = LocalDateTime.now()
            delay(20_000)
        }
    }
    LaunchedEffect(visible, group?.id) { if (visible) Sync.start(context) }
    LaunchedEffect(visible) {
        if (visible) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Updater.check(context) }
    }
    LaunchedEffect(start, group?.id) { Sync.startWeek(context, start) }
    LaunchedEffect(visible, settled, settledMark, requested) {
        if (visible && requested == null && settledMark != null && settledMark != Mark.NONE) {
            delay(1500) // чтобы успеть увидеть метку
            Sync.seen(context, settled)
        }
    }

    if (picker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = selected.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { go(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate(), false) }
                    picker = false
                }) { Text("Выбрать") }
            },
            dismissButton = { TextButton(onClick = { picker = false }) { Text("Отмена") } },
        ) { DatePicker(state = state) }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = if (classic) 12.dp else 16.dp)) {
        if (classic) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onGroup).padding(8.dp)) {
                    Text(group?.name ?: "", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("нажмите, чтобы сменить группу", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                MoreMenu(onSettings, onTeachers, onStats)
            }
        } else {
            NewHeader(group?.name ?: "", busy, onGroup, onSettings, onTeachers, onStats)
        }

        // Крупный системный шрифт не должен ломать узкую полосу дней
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, min(density.fontScale, 1.1f))) {
            if (classic) {
                Row(Modifier.fillMaxWidth().height(96.dp).weekSwipe(epoch0(selected), { go(selected.minusWeeks(1), false) }, { go(selected.plusWeeks(1), false) }), verticalAlignment = Alignment.CenterVertically) {
                    Arrow(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Прошлая неделя") { go(selected.minusWeeks(1), false) }
                    for (i in 0L..5L) {
                        val date = start.plusDays(i)
                        val item = remember(version, date) { store.day(date) }
                        DayChip(date, item, date == selected, Modifier.weight(1f)) { go(date) }
                    }
                    Arrow(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Следующая неделя") { go(selected.plusWeeks(1), false) }
                }
                if (holiday) Garland(Modifier)
            } else {
                Surface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(76.dp).weekSwipe(epoch0(selected), { go(selected.minusWeeks(1), false) }, { go(selected.plusWeeks(1), false) }), verticalAlignment = Alignment.CenterVertically) {
                    Arrow(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Прошлая неделя") { go(selected.minusWeeks(1), false) }
                    for (i in 0L..5L) {
                        val date = start.plusDays(i)
                        val item = remember(version, date) { store.day(date) }
                        NewDayChip(date, item, date == selected, Modifier.weight(1f)) { go(date) }
                    }
                    Arrow(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Следующая неделя") { go(selected.plusWeeks(1), false) }
                }
                }
                if (holiday) Garland(Modifier)
            }
        }

        Box {
        Row(Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { picker = true }) {
                Text(selected.text("d MMMM") + " ▾",
                    style = if (classic) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, onTextLayout = { dateW = it.size.width })
                val name = selected.text("EEEE").replaceFirstChar { it.uppercase() }
                val summary = if (!classic && day?.published == true) " · ${day.count} ${pairsWord(day.count)}" else ""
                Text(name + summary, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (day != null && day.mark != Mark.NONE) Badge(day.mark)
            if (selected != startDay()) TextButton(onClick = { go(startDay(), false) }) { Text("Сегодня") }
            if (day?.published == true) {
                IconButton(onClick = { share(context, group?.name ?: "", selected, day, bells) }) {
                    Icon(Icons.Filled.Share, "Поделиться")
                }
            }
        }
        if (holiday && dateW > 0) Tinsel(Modifier.padding(start = 4.dp, top = 12.dp).width(with(LocalDensity.current) { dateW.toDp() }).height(52.dp))
        }

        val error = remember(version) { store.error }
        if (error.isNotEmpty()) {
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().clickable { Sync.start(context, manual = true) }.padding(4.dp))
        }

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                if (!refreshing) scope.launch {
                    refreshing = true
                    Sync.start(context, manual = true).join()
                    val problem = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Updater.check(context, force = true) }
                    delay(300)
                    refreshing = false
                    val schedule = when {
                        store.error.isNotEmpty() -> "Не удалось связаться с сайтом техникума"
                        Sync.changes.isNotEmpty() -> "Расписание изменилось: " + Sync.changes.joinToString(", ")
                        Sync.skipped -> "Расписание только что обновлено"
                        else -> "Расписание без изменений"
                    }
                    val app = when {
                        Updater.newer(store.updateVersion, BuildConfig.VERSION_NAME) -> "Доступно обновление ${store.updateVersion}"
                        problem != null -> "Не удалось проверить обновления"
                        else -> "У вас последняя версия"
                    }
                    toast?.cancel() // одно сообщение вместо очереди
                    toast = android.widget.Toast.makeText(context, "$schedule. $app", android.widget.Toast.LENGTH_SHORT).also { it.show() }
                }
            },
            modifier = Modifier.weight(1f),
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), pageSpacing = 16.dp) { page ->
                val date = dateOf(base, page)
                val value = remember(version, date) { store.day(date) }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val height = maxHeight
                    // Прокрутка нужна и для жеста "потянуть вниз"
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        val full = Modifier.fillMaxWidth().height(height).padding(bottom = 12.dp)
                        when {
                            value == null -> Box(full) { Message(if (busy) "Загружаем…" else "Ещё не загружено") }
                            !value.published && (weekend(date) || date < today()) ->
                                Box(full) { EmptyDay("Выходной", date, bells) { go(it, false) } }
                            !value.published -> Box(full) { EmptyDay("Расписание скоро поставят", date, bells) { go(it, false) } }
                            classic -> Box(full) { Pairs(value.pairs) }
                            else -> NewPairs(date, value, bells, now)
                        }
                    }
                }
            }
        }
        UpdateBanner()
    }
}

private fun share(context: Context, group: String, date: LocalDate, day: Day, bells: Map<Int, Bell>) {
    val lines = day.pairs.filter { it.lessons.isNotEmpty() }.joinToString("\n") { pair ->
        val time = bells[pair.number]?.let { " (${it.label})" } ?: ""
        "${pair.number}$time. " + pair.lessons.joinToString(" / ") { lesson ->
            listOf(lesson.subject, if (lesson.room.isEmpty()) "" else "каб. ${lesson.room}", lesson.teacher)
                .filter { it.isNotEmpty() }.joinToString(", ")
        }
    }
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, "$group, ${date.text("EEEE, d MMMM")}\n$lines")
    context.startActivity(Intent.createChooser(send, "Поделиться расписанием"))
}

@Composable
private fun UpdateBanner() {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val version by store.version.collectAsState()
    val ui by Updater.ui.collectAsState()
    val remote = remember(version) { store.updateVersion }
    if (!Updater.newer(remote, BuildConfig.VERSION_NAME)) return
    val ready = ui.phase == 2 || Updater.readyFile(context) != null
    val title = when {
        ui.phase == 1 -> "Обновление скачивается · ${ui.progress}%"
        ui.phase == 3 -> "Не получилось скачать обновление. Нажмите, чтобы попробовать ещё раз"
        ready -> "Обновление $remote готово. Нажмите, чтобы установить"
        else -> "Доступно обновление $remote. Нажмите, чтобы скачать"
    }
    Surface(
        onClick = { Updater.act(context) },
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        shape = RoundedCornerShape(18.dp), color = Color(0xFF2E7D32), contentColor = Color.White,
    ) {
        Row(Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                if (ui.phase == 1) {
                    LinearProgressIndicator(progress = { ui.progress / 100f }, Modifier.fillMaxWidth().padding(top = 8.dp),
                        color = Color.White, trackColor = Color(0x55FFFFFF))
                }
            }
            if (ui.phase == 1) {
                IconButton(onClick = { Updater.cancel(context) }, Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Отменить скачивание", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** Лента недели листается пальцем: влево это следующая неделя, вправо предыдущая. */
fun Modifier.weekSwipe(key: Any?, onPrev: () -> Unit, onNext: () -> Unit): Modifier = pointerInput(key) {
    var total = 0f
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onHorizontalDrag = { change, dx -> change.consume(); total += dx },
        onDragEnd = { if (total > 80f) onPrev() else if (total < -80f) onNext() },
    )
}

@Composable
private fun MoreMenu(onSettings: () -> Unit, onTeachers: () -> Unit, onStats: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.Menu, "Меню") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Статистика") }, onClick = { open = false; onStats() })
            DropdownMenuItem(text = { Text("Преподаватели") }, onClick = { open = false; onTeachers() })
            DropdownMenuItem(text = { Text("Настройки") }, onClick = { open = false; onSettings() })
        }
    }
}

@Composable
private fun Arrow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.width(24.dp).fillMaxHeight().clickable(onClick = onClick), Alignment.Center) { Icon(icon, label) }
}

@Composable
private fun DayChip(date: LocalDate, day: Day?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isToday = date == today()
    Surface(
        modifier = modifier.fillMaxHeight().padding(horizontal = 1.5.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.primary else if (isToday) todayFill() else colors.surfaceContainer,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
        border = if (isToday) BorderStroke(if (isDark()) 2.5.dp else 2.dp, todayColor()) else null,
    ) {
        Column(Modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (isToday) Text("СЕГОДНЯ", fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text(date.dayOfMonth.toString(), fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
            Text(date.text("EE").replaceFirstChar { it.uppercase() }, fontSize = 11.sp, lineHeight = 13.sp)
            Text(status(date, day), fontSize = 8.sp, lineHeight = 9.sp, textAlign = TextAlign.Center, maxLines = 2)
            if (day != null && day.mark != Mark.NONE) {
                Box(Modifier.padding(top = 2.dp).size(7.dp).background(if (selected) colors.onPrimary else colors.error, CircleShape))
            }
        }
    }
}

@Composable
private fun Badge(mark: Mark) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
        Text(if (mark == Mark.NEW) "НОВОЕ" else "ИЗМЕНЕНО", Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Pairs(pairs: List<Para>) {
    val busy = pairs.filter { it.lessons.isNotEmpty() }
    val first = busy.first().number
    val last = busy.last().number
    val rows = (1..maxOf(4, last)).map { n -> pairs.find { it.number == n } ?: Para(n, emptyList()) }
    Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            rows.forEachIndexed { index, pair ->
                if (index > 0) {
                    val same = pair.lessons.isNotEmpty() && pair.lessons == rows[index - 1].lessons
                    HorizontalDivider(
                        Modifier.padding(start = if (same) 36.dp else 0.dp).alpha(if (same) 0.45f else 1f),
                        thickness = if (same) 0.5.dp else 2.dp,
                    )
                }
                Row(Modifier.weight(maxOf(1f, pair.lessons.size * 0.8f)).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(pair.number.toString(), Modifier.width(36.dp), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    if (pair.lessons.isEmpty()) {
                        Text(if (pair.number in first..last) "Окно" else "Нет пары", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val compact = pair.lessons.size > 1 || rows.size > 5
                        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)) {
                            pair.lessons.forEach { LessonText(it, compact) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonText(lesson: Lesson, compact: Boolean) {
    val type = MaterialTheme.typography
    Column {
        SubjectLine(lesson, if (compact) type.bodyMedium else type.titleMedium, if (compact) 1 else 2)
        if (lesson.teacher.isNotEmpty()) {
            Text(lesson.teacher, style = if (compact) type.bodySmall else type.bodyMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SubjectLine(lesson: Lesson, style: TextStyle, maxLines: Int) {
    Row(verticalAlignment = Alignment.Top) {
        Text(lesson.subject, Modifier.weight(1f), style = style, fontWeight = FontWeight.SemiBold,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        if (lesson.room.isNotEmpty()) {
            Surface(Modifier.padding(start = 8.dp), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(lesson.room, Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
fun isDark() = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
private fun todayColor() = MaterialTheme.colorScheme.primary.let { if (isDark()) lerp(it, Color.White, 0.4f) else it }

@Composable
private fun todayFill() = MaterialTheme.colorScheme.let {
    if (isDark()) lerp(it.surfaceContainer, it.primaryContainer, 0.45f) else it.surfaceContainer
}

@Composable
private fun NewHeader(group: String, busy: Boolean, onGroup: () -> Unit, onSettings: () -> Unit, onTeachers: () -> Unit, onStats: () -> Unit) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(onClick = onGroup, shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Text("$group  ▾", Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.weight(1f))
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        MoreMenu(onSettings, onTeachers, onStats)
    }
}

/** День недели, число и количество пар. Красная точка: новое или изменённое. */
@Composable
private fun NewDayChip(date: LocalDate, day: Day?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isToday = date == today()
    val content = if (selected) colors.onPrimary else colors.onSurface
    val soft = if (selected) colors.onPrimary else colors.onSurfaceVariant
    Box(
        modifier.fillMaxHeight().padding(horizontal = 2.dp).clip(RoundedCornerShape(18.dp))
            .background(if (selected) colors.primary else if (isToday) todayFill() else Color.Transparent)
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(if (isToday) "СЕГОДНЯ" else date.text("EE").uppercase(), fontSize = if (isToday) 8.sp else 11.sp,
                lineHeight = 13.sp, fontWeight = if (isToday) FontWeight.Black else FontWeight.Normal, maxLines = 1,
                color = if (selected) content else if (isToday) todayColor() else soft)
            Text(date.dayOfMonth.toString(), fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = content)
            val label = when {
                day == null -> "…"
                day.published -> "${day.count} ${pairsWord(day.count)}"
                weekend(date) || date < today() -> "выходной"
                else -> "ждём"
            }
            Text(label, fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1, color = soft)
        }
        if (day != null && day.mark != Mark.NONE) {
            Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(7.dp)
                .background(if (selected) content else colors.error, CircleShape))
        }
    }
}

/** У одного предмета всегда один и тот же цвет полоски. */
fun subjectColor(subject: String, dark: Boolean) =
    hsl(Math.floorMod(subject.lowercase().hashCode() * 47, 360), 0.65f, if (dark) 0.68f else 0.48f)

@Composable
private fun TimeColumn(number: Int, bell: Bell?, stripe: Color) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.width(50.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (bell != null) {
            Text(bell.start.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Box(Modifier.weight(1f).padding(vertical = 4.dp).width(4.dp).heightIn(min = 14.dp).background(stripe, CircleShape))
        if (bell != null) {
            Text(bell.end.toString(), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
        } else {
            Text(number.toString(), style = MaterialTheme.typography.titleMedium, color = colors.primary)
        }
    }
}

/** Каждая пара — отдельная карточка; пустые пары в конце не показываются. */
@Composable
private fun NewPairs(date: LocalDate, day: Day, bells: Map<Int, Bell>, now: LocalDateTime) {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val version by store.version.collectAsState()
    val colors = MaterialTheme.colorScheme
    val dark = isDark()
    val last = day.pairs.filter { it.lessons.isNotEmpty() }.maxOf { it.number }
    val first = day.pairs.filter { it.lessons.isNotEmpty() }.minOf { it.number }
    val isToday = date == now.toLocalDate()
    val time = now.toLocalTime()
    val next = day.pairs.firstOrNull { p -> p.lessons.isNotEmpty() && bells[p.number]?.start?.isAfter(time) == true }?.number
    var editing by rememberSaveable { mutableStateOf(0) } // номер пары, к которой пишем заметку

    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (number in first..last) {
            val lessons = day.pairs.find { it.number == number }?.lessons.orEmpty()
            val bell = bells[number]
            val changed = number in day.changed
            val current = isToday && bell != null && time >= bell.start && time < bell.end
            val past = isToday && bell != null && time >= bell.end
            if (lessons.isEmpty()) {
                Text("$number пара · Окно" + (bell?.let { "  ${it.label}" } ?: "") + (if (changed) "  · изменено" else ""),
                    Modifier.padding(start = 16.dp, top = 2.dp, bottom = 2.dp), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
                continue
            }
            val note = remember(version, date, number) { store.note(date, number) }
            Surface(
                onClick = { editing = number },
                modifier = Modifier.fillMaxWidth().alpha(if (past) 0.55f else 1f),
                shape = RoundedCornerShape(20.dp),
                color = if (current) colors.primaryContainer else colors.surfaceContainer,
            ) {
                Row(Modifier.height(IntrinsicSize.Min).padding(14.dp)) {
                    TimeColumn(number, bell, subjectColor(lessons.first().subject, dark))
                    Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val status = when {
                            current -> "идёт, ещё ${ChronoUnit.MINUTES.between(time, bell!!.end) + 1} мин"
                            isToday && number == next && bell != null ->
                                ChronoUnit.MINUTES.between(time, bell.start).let { if (it < 60) "через ${it + 1} мин" else "" }
                            else -> ""
                        }
                        Text(listOf("$number пара", status, if (changed) "изменено" else "").filter { it.isNotEmpty() }.joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                            color = if (changed) colors.error else if (status.isNotEmpty()) colors.primary else colors.onSurfaceVariant)
                        lessons.forEach { lesson ->
                            Column {
                                SubjectLine(lesson, MaterialTheme.typography.titleMedium, 3)
                                if (lesson.teacher.isNotEmpty()) {
                                    Text(lesson.teacher, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                        if (current) {
                            val total = ChronoUnit.SECONDS.between(bell!!.start, bell.end).coerceAtLeast(1)
                            val done = ChronoUnit.SECONDS.between(bell.start, time).toFloat() / total
                            LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth())
                        }
                        if (note.isNotEmpty()) {
                            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = colors.surfaceVariant) {
                                Text(note, Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
        Text("Нажмите на пару, чтобы записать домашку", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }

    if (editing > 0) {
        val number = editing
        var text by rememberSaveable(number) { mutableStateOf(store.note(date, number)) }
        AlertDialog(
            onDismissRequest = { editing = 0 },
            title = { Text("Заметка к $number паре") },
            text = { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 3,
                placeholder = { Text("Например: сделать лабораторную") }) },
            confirmButton = { TextButton(onClick = { store.setNote(date, number, text); editing = 0 }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { editing = 0 }) { Text("Отмена") } },
        )
    }
}

/** Подсказка на пустом дне: когда учиться в следующий раз. */
@Composable
private fun EmptyDay(title: String, date: LocalDate, bells: Map<Int, Bell>, onOpen: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val version by store.version.collectAsState()
    val next = remember(version, date) {
        (1L..14L).map { date.plusDays(it) }.firstOrNull { store.day(it)?.published == true }
    }
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (next != null && date >= today()) {
            val start = store.day(next)?.pairs?.firstOrNull { it.lessons.isNotEmpty() }?.let { bells[it.number]?.start }
            FilledTonalButton(onClick = { onOpen(next) }, modifier = Modifier.padding(top = 16.dp)) {
                Text("Дальше: ${next.text("EEEE, d MMMM")}" + (start?.let { ", с $it" } ?: ""), textAlign = TextAlign.Center)
            }
        }
    }
}
