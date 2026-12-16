package ru.gpt.raspisanie

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Проверяет раздел Releases на GitHub. Работает, пока репозиторий открытый. */
object Updater {
    private const val API = "https://api.github.com/repos/Heronix-CDCI/Raspisanie/releases/latest"

    private fun parts(v: String) = v.trim().removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }

    fun newer(remote: String, local: String): Boolean {
        val a = parts(remote); val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Раз в 6 часов. Любая ошибка молча игнорируется. */
    fun check(context: Context) {
        val store = Store.get(context)
        val now = System.currentTimeMillis()
        if (now - store.lastUpdateCheck in 0 until 6 * 3_600_000L) return
        runCatching {
            val c = URL(API).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10000; c.readTimeout = 10000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                if (c.responseCode != 200) return@runCatching
                val json = JSONObject(c.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8))
                val assets = json.getJSONArray("assets")
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.getString("name").endsWith(".apk") } ?: return@runCatching
                store.updateVersion = json.getString("tag_name").removePrefix("v")
                store.updateUrl = apk.getString("browser_download_url")
                store.lastUpdateCheck = now
            } finally {
                c.disconnect()
            }
        }
    }
}
