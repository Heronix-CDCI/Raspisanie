package ru.gpt.raspisanie

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.min

private fun today() = LocalDate.now()

// В воскресенье открываем следующий понедельник: полоса дней идёт Пн-Сб
private fun startDay() = today().let { if (it.dayOfWeek == DayOfWeek.SUNDAY) it.plusDays(1) else it }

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

@Composable
fun HomeScreen(requested: LocalDate?, onRequestedShown: () -> Unit, onGroup: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val version by store.version.collectAsState()
    val busy by Sync.busy.collectAsState()
    var epoch by rememberSaveable { mutableStateOf(startDay().toEpochDay()) }
    val selected = LocalDate.ofEpochDay(epoch)
    val start = monday(selected)
    val group = remember(version) { store.group }
    val day = remember(version, epoch) { store.day(selected) }
    val visible = isResumed()

    LaunchedEffect(requested) {
        if (requested != null) {
            epoch = requested.toEpochDay()
            onRequestedShown()
        }
    }
    LaunchedEffect(visible, group?.id) { if (visible) Sync.start(context) }
    LaunchedEffect(start, group?.id) { Sync.startWeek(context, start) }
    LaunchedEffect(visible, epoch, day?.mark, requested) {
        if (visible && requested == null && day != null && day.mark != Mark.NONE) {
            delay(1500) // чтобы успеть увидеть метку
            Sync.seen(context, selected)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onGroup).padding(8.dp)) {
                Text(group?.name ?: "", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("нажмите, чтобы сменить группу", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Настройки") }
        }

        // Крупный системный шрифт не должен ломать узкую полосу дней
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, min(density.fontScale, 1.1f))) {
            Row(Modifier.fillMaxWidth().height(96.dp), verticalAlignment = Alignment.CenterVertically) {
                Arrow(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Прошлая неделя") { epoch = selected.minusWeeks(1).toEpochDay() }
                for (i in 0L..5L) {
                    val date = start.plusDays(i)
                    val item = remember(version, date) { store.day(date) }
                    DayChip(date, item, date == selected, Modifier.weight(1f)) { epoch = date.toEpochDay() }
                }
                Arrow(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Следующая неделя") { epoch = selected.plusWeeks(1).toEpochDay() }
            }
        }

        Row(Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(selected.text("d MMMM"), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text(selected.text("EEEE").replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (day != null && day.mark != Mark.NONE) Badge(day.mark)
        }

        val error = remember(version) { store.error }
        if (error.isNotEmpty()) {
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().clickable { Sync.start(context, manual = true) }.padding(4.dp))
        }

        Crossfade(selected to day, Modifier.weight(1f).padding(bottom = 12.dp), label = "day") { (date, value) ->
            when {
                value == null -> Message(if (busy) "Загружаем…" else "Ещё не загружено")
                value.published -> Pairs(value.pairs)
                weekend(date) || date < today() -> Message("Выходной")
                else -> Message("Расписание скоро поставят")
            }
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
        color = if (selected) colors.primary else colors.surfaceContainer,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
        border = if (isToday) BorderStroke(2.dp, colors.primary) else null,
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
        Text(lesson.subject, style = if (compact) type.bodyMedium else type.titleMedium, fontWeight = FontWeight.SemiBold,
            maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
        val details = listOf(if (lesson.room.isEmpty()) "" else "каб. ${lesson.room}", lesson.teacher)
            .filter { it.isNotEmpty() }.joinToString(" · ")
        if (details.isNotEmpty()) {
            Text(details, style = if (compact) type.bodySmall else type.bodyMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
