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
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Choice(options: List<Pair<Int, String>>, value: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) ->
            FilterChip(selected = key == value, onClick = { onPick(key) }, label = { Text(label) })
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onGroup: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Store.get(context) }
    val version by store.version.collectAsState()
    val busy by Sync.busy.collectAsState()
    val scope = rememberCoroutineScope()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun askPermission() {
        if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    fun openSettings() {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }
    val notify = remember(version) { store.notify }
    val interval = remember(version) { store.interval }
    val theme = remember(version) { store.theme }
    val style = remember(version) { store.style }
    val night = remember(version) { store.nightPause }
    val error = remember(version) { store.error }
    val last = remember(version) { store.lastSync }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).verticalScroll(rememberScrollState())) {
        Header("Настройки", onBack)
        Section("Группа") {
            OutlinedButton(onClick = onGroup) { Text("${store.group?.name} — сменить") }
        }
        Section("Уведомления") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Сообщать о новом расписании", Modifier.weight(1f))
                Switch(checked = notify, onCheckedChange = {
                    store.notify = it
                    if (it) askPermission() else Notes.cancelAll(context)
                })
            }
            if (notify && !Notes.allowed(context)) {
                Text("Android запретил уведомления этому приложению.", color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = { openSettings() }) { Text("Разрешить в настройках телефона") }
            }
            Text("Как часто проверять сайт")
            Choice(listOf(15 to "15 мин", 30 to "30 мин", 60 to "1 час"), interval) {
                store.interval = it
                Sync.schedule(context)
            }
            Text("Чаще 15 минут Android не разрешает. Когда открываете приложение, оно проверяет сайт сразу.",
                style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Не проверять в выбранные часы", Modifier.weight(1f))
                Switch(checked = night, onCheckedChange = { store.nightPause = it })
            }
            if (night) {
                fun fmt(v: Int) = "${v / 2 % 24}:${if (v % 2 == 0) "00" else "30"}"
                val from = remember(version) { store.quietFrom }
                val to = remember(version) { store.quietTo }
                Text("Не проверять с ${fmt(from)} до ${fmt(to)}", fontWeight = FontWeight.SemiBold)
                Text("С какого времени", style = MaterialTheme.typography.bodySmall)
                Slider(value = from.toFloat(), onValueChange = { store.quietFrom = it.toInt() }, valueRange = 0f..47f, steps = 46)
                Text("До какого времени", style = MaterialTheme.typography.bodySmall)
                Slider(value = to.toFloat(), onValueChange = { store.quietTo = it.toInt() }, valueRange = 0f..48f, steps = 47)
                Text("Можно через полночь, например с 23:00 до 6:00. Когда приложение открыто, оно всё равно проверяет сайт.",
                    style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = {
                askPermission()
                Notes.show(context, LocalDate.now(), Mark.NEW, silent = false, example = true)
            }) { Text("Показать пример уведомления") }
            Text("Если уведомления опаздывают, в настройках приложения разрешите ему работу в фоне (раздел «Батарея»).",
                style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { openSettings() }) { Text("Открыть настройки приложения") }
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                }.onFailure { openSettings() }
            }) { Text("Не ограничивать в фоне (рекомендуется)") }
        }
        Section("Цвет") {
            val hue = remember(version) { store.hue }
            val wallpaper = remember(version) { store.wallpaperColors }
            val black = remember(version) { store.black }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(232, 270, 325, 0, 28, 145, 185).forEach { value ->
                    val chosen = !wallpaper && value == hue
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(accent(value))
                            .border(if (chosen) 3.dp else 0.dp, if (chosen) MaterialTheme.colorScheme.onSurface else accent(value), CircleShape)
                            .clickable { store.wallpaperColors = false; store.hue = value }
                    )
                }
            }
            Text("Свой цвет: двигайте ползунок")
            Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape)
                .background(Brush.horizontalGradient((0..360 step 30).map { accent(it) })))
            Slider(value = hue.toFloat(), onValueChange = { store.wallpaperColors = false; store.hue = it.toInt() }, valueRange = 0f..359f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Чёрный фон в тёмной теме", Modifier.weight(1f))
                Switch(checked = black, onCheckedChange = { store.black = it })
            }
        }
        Section("Интерфейс") {
            Choice(listOf(0 to "Новый", 1 to "Классический"), style) { store.style = it }
        }
        Section("Звонки") {
            Text("Впишите время пар, по строке на пару. Тогда в расписании появится время и отсчёт до конца пары.",
                style = MaterialTheme.typography.bodySmall)
            var bells by remember { mutableStateOf(store.bells) }
            OutlinedTextField(bells, { bells = it; store.bells = it }, Modifier.fillMaxWidth(), minLines = 4,
                placeholder = { Text("08:30-10:00\n10:10-11:40") })
            Text("Распознано пар: ${Bells.parse(bells).size}", style = MaterialTheme.typography.bodySmall)
        }
        Section("Тема") {
            Choice(listOf(0 to "Системная", 1 to "Светлая", 2 to "Тёмная"), theme) { store.theme = it }
        }
        Section("Проверка") {
            Button(onClick = { Sync.start(context, manual = true) }, enabled = !busy) {
                Text(if (busy) "Проверяем…" else "Проверить сейчас")
            }
            val time = if (last == 0L) "ещё не было"
            else android.text.format.DateFormat.format("dd.MM HH:mm", last).toString()
            Text("Последняя успешная проверка: $time")
            Text("Потяните расписание вниз: проверятся и расписание, и новая версия приложения.", style = MaterialTheme.typography.bodySmall)
            var checking by remember { mutableStateOf(false) }
            var message by remember { mutableStateOf("") }
            OutlinedButton(enabled = !checking, onClick = {
                scope.launch {
                    checking = true
                    val problem = withContext(Dispatchers.IO) { Updater.check(context, force = true) }
                    message = when {
                        problem != null -> "Не удалось проверить: $problem"
                        Updater.newer(store.updateVersion, BuildConfig.VERSION_NAME) -> "Есть версия ${store.updateVersion}"
                        else -> "У вас последняя версия ${BuildConfig.VERSION_NAME}"
                    }
                    checking = false
                }
            }) { Text(if (checking) "Проверяю…" else "Проверить обновление приложения") }
            if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
            if (Updater.newer(store.updateVersion, BuildConfig.VERSION_NAME)) {
                Button(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(store.updateUrl))) }) {
                    Text("Скачать версию ${store.updateVersion}")
                }
            }
        }
        Section("Диагностика") {
            Text(error.ifEmpty { "Ошибок нет" })
            val bg = store.bgLast
            Text("Фоновая проверка: " + if (bg == 0L) "ещё ни разу не запускалась системой"
                else "последний раз ${android.text.format.DateFormat.format("dd.MM HH:mm", bg)}, всего ${store.bgCount}")
            OutlinedButton(onClick = {
                val report = "Расписание ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}\n" +
                    "Ошибка: ${error.ifEmpty { "нет" }}\nОтвет сайта: ${store.sample}"
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Диагностика", report))
            }) { Text("Скопировать") }
        }
        Section("Что нового") {
            listOf(
                "0.6.0" to "Статистика: удерживайте предмет (копировать, объединить, скрыть), перетаскивание для объединения",
                "0.5.7" to "Календарь по нажатию на дату",
                "0.5.6" to "Вкладка «Весь год», одно сообщение после обновления",
                "0.5.5" to "Статистика за весь учебный год",
                "0.5.4" to "Быстрые преподаватели",
                "0.5.3" to "Преподаватели из расписаний групп, итог проверки после «потянуть вниз»",
                "0.5.2" to "Проверка обновлений через github.com",
                "0.5.0" to "Статистика, преподаватели, умная проверка",
                "0.4.0" to "Подсказка о новой версии внутри приложения",
                "0.3.x" to "Цвета, заметки к парам, надёжнее фоновая проверка",
                "0.2.0" to "Новый интерфейс, свайп по дням",
            ).forEach { (v, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(v, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Text("Версия ${BuildConfig.VERSION_NAME}", Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
    }
}
