package ru.gpt.raspisanie

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

fun monday(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())

object Sync {
    private val mutex = Mutex()
    val busy = MutableStateFlow(false)

    /** Итог последней проверки, для сообщения после «потянуть вниз». */
    val changes = mutableListOf<String>()
    @Volatile var skipped = false

    // Загрузка с экрана не должна обрываться, если свернуть приложение
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    fun start(context: Context, manual: Boolean = false): Job {
        val app = context.applicationContext
        return scope.launch { run(app, manual) }
    }
    fun startWeek(context: Context, monday: LocalDate) {
        val app = context.applicationContext
        scope.launch { week(app, monday) }
    }

    fun startHistory(context: Context, since: LocalDate) {
        val app = context.applicationContext
        scope.launch { history(app, since) }
    }

    /** Один раз подгружает прошедшие 35 дней для статистики (прошлое не меняется). */
    suspend fun history(context: Context, since: LocalDate) = locked(context) { store ->
        val today = LocalDate.now()
        val days = ChronoUnit.DAYS.between(since, today).coerceIn(1L, 400L)
        val dates = (1L..days).map { today.minusDays(it) }.filter { it.dayOfWeek != DayOfWeek.SUNDAY && needsPast(store, it) }
        if (dates.isNotEmpty()) load(context, store, dates, false)
    }

    /** Если завтрашний учебный день уже опубликован, ищем только правки, и достаточно проверять реже. */
    fun smartPause(store: Store): Int {
        var next = LocalDate.now().plusDays(1)
        if (next.dayOfWeek == DayOfWeek.SUNDAY) next = next.plusDays(1)
        return if (store.day(next)?.published == true) 55 else 10
    }

    fun schedule(context: Context) {
        val minutes = Store.get(context).interval.toLong()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<SyncWorker>(minutes, TimeUnit.MINUTES).setConstraints(constraints).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /**
     * Обычная проверка смотрит только ближайшие 4 дня (мало трафика и батареи).
     * Полная (14 дней и прошлая неделя) идёт раз в час или по кнопке.
     */
    suspend fun run(context: Context, manual: Boolean = false, pauseMinutes: Int = 5, background: Boolean = false) = locked(context) { store ->
        val now = System.currentTimeMillis()
        val pause = if (manual) 30_000L else pauseMinutes * 60_000L
        changes.clear(); skipped = false
        if (now - store.lastAttempt in 0 until pause) { skipped = true; return@locked }
        store.lastAttempt = now

        val full = manual || !store.initialized || now - store.lastFull !in 0 until 60 * 60_000L
        val today = LocalDate.now()
        val past = if (!full) emptyList() else
            generateSequence(monday(today).minusWeeks(1)) { it.plusDays(1) }.takeWhile { it < today }
                .filter { needsPast(store, it) }.toList()
        val ahead = (0L..(if (full) 14L else 3L)).map { today.plusDays(it) }
        val dates = (past + ahead).filter { it.dayOfWeek != DayOfWeek.SUNDAY }
        if (load(context, store, dates, store.initialized, background)) {
            if (full) {
                store.initialized = true
                store.lastFull = System.currentTimeMillis()
            }
            store.lastSync = System.currentTimeMillis()
        }
    }

    /** Подгрузка недели, которую открыли стрелками. Без уведомлений. */
    suspend fun week(context: Context, start: LocalDate) = locked(context) { store ->
        val today = LocalDate.now()
        val dates = (0L..5L).map { start.plusDays(it) }.filter {
            if (it < today) needsPast(store, it) else store.day(it) == null
        }
        if (dates.isNotEmpty()) load(context, store, dates, false)
    }

    // Прошедший день не меняется: запрашиваем, только если не видели его в тот день или позже
    private fun needsPast(store: Store, date: LocalDate) = store.day(date)?.let { it.fetched < date } ?: true

    private suspend fun locked(context: Context, block: suspend (Store) -> Unit): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val store = Store.get(context)
            if (store.group != null) {
                busy.value = true
                try {
                    block(store)
                } finally {
                    busy.value = false
                    Notes.repost(context)
                    ScheduleWidget.update(context)
                }
            }
        }
    }

    private suspend fun load(context: Context, store: Store, dates: List<LocalDate>, notify: Boolean, background: Boolean = false): Boolean {
        val group = store.group ?: return false
        var probes = 3
        try {
            Site.page() // cookies
            for (date in dates) {
                delay(200)
                var format = store.format ?: Site.formats.first()
                var html = Site.day(group.id, date, format)
                store.sample = "$date ($format)\n" + html.take(3000)
                var pairs = Parser.day(html)
                // Пока формат даты не подтверждён, пробуем запасные
                if (store.format == null && pairs.isEmpty() && probes > 0) {
                    probes--
                    for (other in Site.formats.drop(1)) {
                        delay(200)
                        html = Site.day(group.id, date, other)
                        val result = runCatching { Parser.day(html) }.getOrDefault(emptyList())
                        if (result.isNotEmpty()) {
                            pairs = result
                            format = other
                            break
                        }
                    }
                }
                if (store.group?.id != group.id) return false // группу успели сменить
                if (pairs.isNotEmpty()) store.format = format
                save(context, store, date, pairs, notify)
            }
            store.error = ""
            store.failStreak = 0
            return true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val network = e is java.io.IOException
            store.failStreak++
            // Одиночный сбой сети в фоне не показываем: телефон часто просыпается раньше, чем интернет
            if (network && background && store.failStreak < 4) return false
            store.error = when (e) {
                is ParseException -> e.message ?: "Ошибка разбора"
                is java.net.UnknownHostException -> "Нет связи с сайтом. Проверьте интернет."
                else -> "Не удалось загрузить: ${e.message ?: e.javaClass.simpleName}"
            }
            return false
        }
    }

    private fun save(context: Context, store: Store, date: LocalDate, pairs: List<Para>, notify: Boolean) {
        val old = store.day(date)
        val today = LocalDate.now()
        var day = Day(pairs, old?.mark ?: Mark.NONE, today)
        val event = when {
            !notify || date < today -> Mark.NONE
            old?.published != true && day.published -> Mark.NEW
            old?.published == true && old.pairs != pairs -> Mark.CHANGED
            else -> Mark.NONE
        }
        if (event != Mark.NONE) {
            // Непросмотренный новый день остаётся новым
            day = day.copy(mark = if (old?.mark == Mark.NEW) Mark.NEW else event)
        }
        val differs = old != null && old.pairs != pairs
        val changed = when {
            event == Mark.CHANGED && old != null -> {
                val numbers = (old.pairs + pairs).map { it.number }.toSet().filter { n ->
                    old.pairs.find { it.number == n }?.lessons.orEmpty() != pairs.find { it.number == n }?.lessons.orEmpty()
                }.toSet()
                if (old.mark != Mark.NONE) old.changed + numbers else numbers
            }
            differs -> emptySet()
            else -> old?.changed ?: emptySet()
        }
        store.put(date, day.copy(changed = changed))
        if (event != Mark.NONE) {
            changes.add((if (event == Mark.NEW) "новое " else "изменено ") + date.text("d MMM"))
            Notes.show(context, date, day.mark, silent = false)
        }
    }

    fun seen(context: Context, date: LocalDate) {
        val store = Store.get(context)
        val day = store.day(date) ?: return
        if (day.mark == Mark.NONE) return
        store.put(date, day.copy(mark = Mark.NONE))
        Notes.cancel(context, date)
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        NewYear.schedule(applicationContext)
        Store.get(applicationContext).let { it.bgLast = System.currentTimeMillis(); it.bgCount = it.bgCount + 1 }
        if (!Store.get(applicationContext).quietNow()) Sync.run(applicationContext, pauseMinutes = Sync.smartPause(Store.get(applicationContext)), background = true)
        return Result.success()
    }
}
