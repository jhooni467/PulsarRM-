package com.pulsarrm.nativeplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class NativeReleaseInfo(
    val tag: String,
    val title: String,
    val pageUrl: String,
    val notes: String,
    val isNewer: Boolean
)

object NativeUpdateChecker {
    private const val RELEASE_URL = "https://api.github.com/repos/jhooni467/PulsarRM-Native/releases/latest"

    suspend fun check(currentVersion: String): NativeReleaseInfo = withContext(Dispatchers.IO) {
        val connection = (URL(RELEASE_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "PulsarRM-Native-Android")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error(tr("GitHub respondió HTTP {0}.", code))
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val release = JSONObject(body)
            if (release.optBoolean("draft", false) || release.optBoolean("prerelease", false)) {
                error(tr("La última publicación disponible todavía no es una versión estable."))
            }
            val tag = release.optString("tag_name").trim()
            require(tag.isNotBlank()) { tr("GitHub no devolvió una etiqueta de versión válida.") }
            NativeReleaseInfo(
                tag = tag,
                title = release.optString("name").ifBlank { tag },
                pageUrl = release.optString("html_url"),
                notes = release.optString("body").take(700),
                isNewer = compareVersions(tag, currentVersion) > 0
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun compareVersions(left: String, right: String): Int {
        fun parts(value: String): List<Int> =
            Regex("\\d+").findAll(value).take(4).mapNotNull { it.value.toIntOrNull() }.toList()

        val a = parts(left)
        val b = parts(right)
        for (index in 0 until maxOf(a.size, b.size)) {
            val av = a.getOrElse(index) { 0 }
            val bv = b.getOrElse(index) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }
}
