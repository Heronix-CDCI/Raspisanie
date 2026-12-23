package ru.gpt.raspisanie

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
private fun Header(title: String, onBack: (() -> Unit)?) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
        Text(title, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GroupScreen(onDone: () -> Unit, onBack: (() -> Unit)?) {
    val context = LocalContext.current
    var groups by remember { mutableStateOf<List<Group>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(attempt) {
        error = null
        try {
            groups = withContext(Dispatchers.IO) { Parser.groups(Site.page()) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = if (e is ParseException) e.message else "Не удалось открыть сайт техникума. Проверьте интернет."
            Store.get(context).error = "$error (${e.javaClass.simpleName}: ${e.message})"
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Header("Выберите группу", onBack)
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Поиск, например ИС-3") }, leadingIcon = { Icon(Icons.Filled.Search, null) })
        val list = groups
        val problem = error
        when {
            problem != null -> Column(Modifier.padding(16.dp)) {
                Text(problem, color = MaterialTheme.colorScheme.error)
                Button(onClick = { attempt++ }, modifier = Modifier.padding(top = 12.dp)) { Text("Повторить") }
            }
            list == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            else -> {
                fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
                LazyColumn(Modifier.padding(top = 8.dp)) {
                    items(list.filter { plain(it.name).contains(plain(query)) }) { group ->
                        Text(group.name, Modifier.fillMaxWidth().clickable {
                            Notes.cancelAll(context)
                            Store.get(context).group = group
                            ScheduleWidget.update(context)
                            onDone()
                        }.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun Block(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
        Text(title.uppercase(), Modifier.padding(start = 10.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, letterSpacing = 1.sp)
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), content = content)
        }
    }
}

@Composable
private fun Item(title: String, subtitle: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
private fun Line() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Choice(options: List<Pair<Int, String>>, value: Int, onPick: (Int) -> Unit) {
    Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) ->
            FilterChip(selected = key == value, onClick = { onPick(key) }, label = { Text(label) })
        }
    }
}

@Composable
private fun ChangeGroup(title: String, items: List<String>) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            items.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhatsNew(onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Что нового", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Версия ${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChangeGroup("Новое в этой версии", listOf(
                "Ленту недели можно листать пальцем",
                "Праздничный режим: снег и гирлянда, с выбором дат",
                "Статистика: список сам прокручивается, когда тянешь предмет к краю",
                "Настройки собраны по разделам, одна кнопка проверки обновлений",
            ))
            Text("Что умеет приложение", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            ChangeGroup("Расписание", listOf(
                "Свайп по дням, календарь по нажатию на дату, кнопка «Сегодня»",
                "Время пар, отсчёт до конца, отметка «изменено»",
                "Заметки к парам, «Поделиться» днём",
            ))
            ChangeGroup("Уведомления", listOf(
                "Новое и изменённое расписание, пока не посмотришь",
                "Проверка в фоне, тихие часы по твоему выбору",
            ))
            ChangeGroup("Статистика", listOf(
                "Пары и часы по предметам: неделя, месяц, весь год",
                "Удержание предмета: копировать, объединить, скрыть",
                "Перетаскивание одного предмета на другой складывает часы",
            ))
            ChangeGroup("Преподаватели", listOf("Пары преподавателя на любой день и группы, у которых он ведёт"))
            ChangeGroup("Оформление", listOf("Два интерфейса, цвета на выбор, чёрный фон, тёмная тема"))
            ChangeGroup("Обновления", listOf("Приложение само сообщает о новой версии и даёт скачать"))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onGroup: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val version by store.version.collectAsState()
    val scope = rememberCoroutineScope()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun askPermission() {
        if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    fun openSettings() {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }
    val colors = MaterialTheme.colorScheme
    val notify = remember(version) { store.notify }
    val interval = remember(version) { store.interval }
    val theme = remember(version) { store.theme }
    val style = remember(version) { store.style }
    val night = remember(version) { store.nightPause }
    val error = remember(version) { store.error }
    val last = remember(version) { store.lastSync }
    val hue = remember(version) { store.hue }
    val black = remember(version) { store.black }
    val holiday = remember(version) { store.holidayMode }
    var checking by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf("") }
    var news by remember { mutableStateOf(false) }
    var diag by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(0) } // 1 начало праздника, 2 конец
    val newer = Updater.newer(store.updateVersion, BuildConfig.VERSION_NAME)

    if (news) WhatsNew { news = false }
    if (pickDate != 0) {
        val initial = if (pickDate == 1) store.holidayFrom else store.holidayTo
        val state = rememberDatePickerState(initialSelectedDateMillis = initial * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { pickDate = 0 },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val day = Math.floorDiv(ms, 86_400_000L)
                        if (pickDate == 1) store.holidayFrom = day else store.holidayTo = day
                    }
                    pickDate = 0
                }) { Text("Выбрать") }
            },
            dismissButton = { TextButton(onClick = { pickDate = 0 }) { Text("Отмена") } },
        ) { DatePicker(state = state) }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp).verticalScroll(rememberScrollState())) {
        Header("Настройки", onBack)

        Surface(Modifier.fillMaxWidth().padding(bottom = 18.dp), shape = RoundedCornerShape(24.dp), color = colors.primaryContainer) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Моя группа", style = MaterialTheme.typography.labelMedium, color = colors.onPrimaryContainer)
                    Text(store.group?.name ?: "", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black,
                        color = colors.onPrimaryContainer)
                }
                FilledTonalButton(onClick = onGroup) { Text("Сменить") }
            }
        }

        Block("Обновления") {
            Item(
                "Приложение ${BuildConfig.VERSION_NAME}",
                when {
                    newer -> "Доступно обновление ${store.updateVersion}"
                    store.lastUpdateCheck > 0 -> "Это последняя версия"
                    else -> "Ещё не проверялось"
                },
            ) { if (newer) Surface(shape = CircleShape, color = colors.error) { Text("NEW", Modifier.padding(horizontal = 10.dp, vertical = 3.dp), color = colors.onError, fontWeight = FontWeight.Bold) } }
            Line()
            Item("Расписание на сайте", "Последняя проверка: " + if (last == 0L) "ещё не было"
                else android.text.format.DateFormat.format("dd.MM HH:mm", last).toString())
            if (report.isNotEmpty()) Text(report, Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.bodyMedium, color = colors.primary)
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !checking, onClick = {
                    scope.launch {
                        checking = true
                        Sync.start(context, manual = true).join()
                        val problem = withContext(Dispatchers.IO) { Updater.check(context, force = true) }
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
                        report = "$schedule. $app"
                        checking = false
                    }
                }) { Text(if (checking) "Проверяю…" else "Проверить обновления") }
                if (newer) FilledTonalButton(onClick = { Updater.act(context) }) {
                    Text("Скачать обновление")
                }
            }
            Line()
            Item("Что нового", "Изменения и возможности приложения", onClick = { news = true }) { Text("›", style = MaterialTheme.typography.titleLarge) }
        }

        Block("Уведомления") {
            Item("Сообщать о новом расписании") {
                Switch(checked = notify, onCheckedChange = {
                    store.notify = it
                    if (it) askPermission() else Notes.cancelAll(context)
                })
            }
            if (notify && !Notes.allowed(context)) {
                Text("Android запретил уведомления этому приложению.", color = colors.error)
                TextButton(onClick = { openSettings() }) { Text("Разрешить в настройках телефона") }
            }
            Line()
            Item("Как часто проверять сайт", "Чаще 15 минут Android не разрешает. Открытое приложение проверяет сразу.")
            Choice(listOf(15 to "15 мин", 30 to "30 мин", 60 to "1 час"), interval) {
                store.interval = it
                Sync.schedule(context)
            }
            Line()
            Item("Не проверять в выбранные часы") { Switch(checked = night, onCheckedChange = { store.nightPause = it }) }
            if (night) {
                fun fmt(v: Int) = "${v / 2 % 24}:${if (v % 2 == 0) "00" else "30"}"
                val from = remember(version) { store.quietFrom }
                val to = remember(version) { store.quietTo }
                Text("С ${fmt(from)} до ${fmt(to)}", fontWeight = FontWeight.SemiBold, color = colors.primary)
                Slider(value = from.toFloat(), onValueChange = { store.quietFrom = it.toInt() }, valueRange = 0f..47f, steps = 46)
                Slider(value = to.toFloat(), onValueChange = { store.quietTo = it.toInt() }, valueRange = 0f..48f, steps = 47)
                Text("Можно через полночь, например с 23:00 до 6:00.", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
            Line()
            Item("Работа в фоне", "Разрешите, чтобы уведомления приходили вовремя", onClick = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                }.onFailure { openSettings() }
            }) { Text("›", style = MaterialTheme.typography.titleLarge) }
            Line()
            Item("Пример уведомления", onClick = {
                askPermission()
                Notes.show(context, LocalDate.now(), Mark.NEW, silent = false, example = true)
            }) { Text("›", style = MaterialTheme.typography.titleLarge) }
        }

        Block("Оформление") {
            Item("Интерфейс")
            Choice(listOf(0 to "Новый", 1 to "Классический"), style) { store.style = it }
            Line()
            Item("Тема")
            Choice(listOf(0 to "Системная", 1 to "Светлая", 2 to "Тёмная"), theme) { store.theme = it }
            Line()
            Item("Цвет")
            Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(232, 270, 325, 0, 28, 145, 185).forEach { value ->
                    val chosen = value == hue
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(accent(value))
                            .border(if (chosen) 3.dp else 0.dp, if (chosen) colors.onSurface else accent(value), CircleShape)
                            .clickable { store.hue = value }
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Brush.horizontalGradient((0..360 step 30).map { accent(it) })))
            Slider(value = hue.toFloat(), onValueChange = { store.hue = it.toInt() }, valueRange = 0f..359f)
            Line()
            Item("Чёрный фон в тёмной теме") { Switch(checked = black, onCheckedChange = { store.black = it }) }
        }

        Block("Праздник") {
            Item("Снег и гирлянда", "Мягкий снег на фоне, гирлянда сверху и праздничные уведомления")
            Choice(listOf(0 to "Выкл", 1 to "Всегда", 2 to "По датам"), holiday) { store.holidayMode = it }
            if (holiday == 2) {
                Line()
                val fmt = { epoch: Long -> LocalDate.ofEpochDay(epoch).text("d MMMM") }
                Item("Включить с", onClick = { pickDate = 1 }) { Text(fmt(store.holidayFrom), color = colors.primary, fontWeight = FontWeight.Bold) }
                Line()
                Item("Выключить после", onClick = { pickDate = 2 }) { Text(fmt(store.holidayTo), color = colors.primary, fontWeight = FontWeight.Bold) }
            }
            Line()
            Item("Новогоднее поздравление", "1 января в 00:00 придёт уведомление. Можно посмотреть заранее.")
            OutlinedButton(modifier = Modifier.padding(bottom = 12.dp), onClick = { NewYear.show(context, LocalDate.now().year + 1) }) { Text("Показать пример") }
        }

        Block("Звонки") {
            Item("Время пар", "По строке на пару. Тогда в расписании видно время и отсчёт до конца.")
            var bells by remember { mutableStateOf(store.bells) }
            OutlinedTextField(bells, { bells = it; store.bells = it }, Modifier.fillMaxWidth(), minLines = 4,
                placeholder = { Text("08:30-10:00\n10:10-11:40") })
            Text("Распознано пар: ${Bells.parse(bells).size}", Modifier.padding(top = 6.dp, bottom = 10.dp),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }

        Block("Для разработчика") {
            Item("Диагностика", if (error.isEmpty()) "Ошибок нет" else error, onClick = { diag = !diag }) {
                Text(if (diag) "˄" else "˅", style = MaterialTheme.typography.titleLarge)
            }
            if (diag) {
                val bg = store.bgLast
                Text("Фоновая проверка: " + if (bg == 0L) "система ещё ни разу её не запускала"
                    else "последний раз ${android.text.format.DateFormat.format("dd.MM HH:mm", bg)}, всего ${store.bgCount}",
                    style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(modifier = Modifier.padding(vertical = 10.dp), onClick = {
                    val text = "Расписание ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}\n" +
                        "Ошибка: ${error.ifEmpty { "нет" }}\nОтвет сайта: ${store.sample}"
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Диагностика", text))
                }) { Text("Скопировать") }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
