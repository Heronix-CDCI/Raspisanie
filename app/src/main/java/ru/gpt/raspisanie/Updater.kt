package ru.gpt.raspisanie

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Ищет новую версию в Releases. Сначала через обычный github.com (его и открывает браузер), потом через API. */
object Updater {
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
