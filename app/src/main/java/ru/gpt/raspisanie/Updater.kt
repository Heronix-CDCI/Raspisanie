package ru.gpt.raspisanie

import kotlinx.coroutines.launch
import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Ищет новую версию в Releases. Сначала через обычный github.com (его и открывает браузер), потом через API. */
data class UpdateUi(val phase: Int = 0, val progress: Int = 0) // 0 ничего, 1 скачивается, 2 скачано, 3 ошибка

object Updater {
    val ui = kotlinx.coroutines.flow.MutableStateFlow(UpdateUi())
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    fun readyFile(context: Context): java.io.File? {
        val store = Store.get(context)
        val file = java.io.File(context.cacheDir, "updates/raspisanie-update.apk")
        return file.takeIf { it.exists() && it.length() > 100_000 && store.downloadedVersion == store.updateVersion }
    }

    /** Нажатие на плашку: скачать, а если уже скачано, установить. */
    fun act(context: Context) {
        val app = context.applicationContext
        when {
            ui.value.phase == 1 -> {}
            readyFile(app) != null -> install(app)
            else -> download(app)
        }
    }

    @Volatile private var cancelled = false

    /** Крестик на плашке: останавливает скачивание и убирает недокачанный файл. */
    fun cancel(context: Context) {
        cancelled = true
        ui.value = UpdateUi(0, 0)
        java.io.File(context.cacheDir, "updates").listFiles()?.forEach { it.delete() }
    }

    private fun download(context: Context) {
        cancelled = false
        val store = Store.get(context)
        val version = store.updateVersion
        ui.value = UpdateUi(1, 0)
        scope.launch {
            try {
                val dir = java.io.File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                val file = java.io.File(dir, "raspisanie-update.apk")
                val c = URL(store.updateUrl).openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 20000; c.readTimeout = 30000
                    c.setRequestProperty("User-Agent", "Raspisanie/${BuildConfig.VERSION_NAME}")
                    if (c.responseCode != 200) throw java.io.IOException("Ответ ${c.responseCode}")
                    val total = c.contentLengthLong.coerceAtLeast(1)
                    var done = 0L
                    var shown = -1
                    c.inputStream.use { input ->
                        file.outputStream().use { out ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                if (cancelled) throw java.util.concurrent.CancellationException()
                                out.write(buffer, 0, n)
                                done += n
                                val percent = (done * 100 / total).toInt().coerceIn(0, 99)
                                if (percent != shown) { shown = percent; ui.value = UpdateUi(1, percent) }
                            }
                        }
                    }
                } finally {
                    c.disconnect()
                }
                if (file.length() < 100_000) throw java.io.IOException("Файл повреждён")
                store.downloadedVersion = version
                ui.value = UpdateUi(2, 100)
                install(context)
            } catch (e: java.util.concurrent.CancellationException) {
                ui.value = UpdateUi(0, 0)
            } catch (e: Exception) {
                store.updateError = "Скачивание: ${e.javaClass.simpleName}: ${e.message}"
                ui.value = UpdateUi(3, 0)
            }
        }
    }

    private fun install(context: Context) {
        val file = readyFile(context) ?: return
        if (android.os.Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            // Один раз нужно разрешить установку из этого приложения, потом нажать на плашку ещё раз
            context.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${context.packageName}"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private const val REPO = "https://github.com/Heronix-CDCI/Raspisanie"
    private const val API = "https://api.github.com/repos/Heronix-CDCI/Raspisanie/releases/latest"

    private fun parts(v: String) = v.trim().removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }

    fun newer(remote: String, local: String): Boolean {
        if (remote.isBlank()) return false
        val a = parts(remote); val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun viaRedirect(): String? {
        val c = URL("$REPO/releases/latest").openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000; c.readTimeout = 15000
            c.setRequestProperty("User-Agent", "Raspisanie/${BuildConfig.VERSION_NAME}")
            val location = c.getHeaderField("Location") ?: return null
            return Regex("/tag/v?([0-9][0-9.]*)").find(location)?.groupValues?.get(1)
        } finally {
            c.disconnect()
        }
    }

    private fun viaApi(): String? {
        val c = URL(API).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000; c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "Raspisanie/${BuildConfig.VERSION_NAME}")
            if (c.responseCode != 200) throw java.io.IOException("GitHub API ответил ${c.responseCode}")
            return JSONObject(c.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)).getString("tag_name").removePrefix("v")
        } finally {
            c.disconnect()
        }
    }

    /** Возвращает null при успехе или текст ошибки. Без force проверяет не чаще раза в 3 часа. */
    fun check(context: Context, force: Boolean = false): String? {
        val store = Store.get(context)
        val now = System.currentTimeMillis()
        if (!force && now - store.lastUpdateCheck in 0 until 3 * 3_600_000L) return null
        var error = ""
        for (attempt in 0..1) {
            try {
                val tag = runCatching { viaRedirect() }.getOrNull() ?: viaApi() ?: throw java.io.IOException("пустой ответ")
                store.updateVersion = tag
                store.updateUrl = "$REPO/releases/download/v$tag/raspisanie-$tag.apk"
                store.lastUpdateCheck = now
                store.updateError = ""
                return null
            } catch (e: Exception) {
                error = "${e.javaClass.simpleName}: ${e.message}"
                if (attempt == 0) Thread.sleep(1500)
            }
        }
        store.updateError = error
        return error
    }
}
