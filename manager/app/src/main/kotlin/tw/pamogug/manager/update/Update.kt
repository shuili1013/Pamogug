package tw.pamogug.manager.update

import org.json.JSONException
import org.json.JSONObject
import tw.pamogug.manager.install.AppRecord
import tw.pamogug.manager.install.Phone
import tw.pamogug.manager.install.sha256
import tw.pamogug.manager.microg.Download
import tw.pamogug.manager.microg.DownloadException
import tw.pamogug.manager.microg.Fetcher
import tw.pamogug.manager.microg.Problem
import tw.pamogug.manager.microg.megabytes
import tw.pamogug.manager.points.TooLargeException
import tw.pamogug.manager.points.upTo
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A version of this app on GitHub. */
data class Update(
    val versionName: String,
    override val size: Long,
    /** Null when GitHub gives none. */
    val sha256: String?,
) : Download {
    /** The only address a release of this app can have, whatever GitHub's answer says. */
    override val url get() = "$DOWNLOADS/v$versionName/${nameOf(versionName)}"
    val megabytes get() = megabytes(size)

    companion object {
        const val DOWNLOADS = "https://github.com/shuili1013/Pamogug/releases/download"
        fun nameOf(versionName: String) = "Pamogug-$versionName.apk"
    }
}

/** Compares as numbers, so that 2.0.10 is newer than 2.0.9 and 2.1 the same as 2.1.0. */
fun compareVersions(a: String, b: String): Int {
    fun numbers(version: String) = version.split('.').map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    val (left, right) = numbers(a) to numbers(b)
    for (i in 0 until maxOf(left.size, right.size)) {
        val order = left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 })
        if (order != 0) return order
    }
    return 0
}

private val TAG = Regex("v(\\d{1,6}(?:\\.\\d{1,6}){1,3})")
private const val MAX_BYTES = 200_000_000L

/** What GitHub's [answer] about the latest release offers, or null when that is no newer than [installed]. */
fun updateIn(answer: String, installed: String): Update? = try {
    val latest = JSONObject(answer)
    val version = TAG.matchEntire(latest.getString("tag_name"))?.groupValues?.get(1) ?: throw DownloadException(Problem.ANSWER)
    if (compareVersions(version, installed) <= 0) null else {
        val assets = latest.getJSONArray("assets")
        val asset = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.getString("name") == Update.nameOf(version) }
        // A kind of digest that is not known here is left out, a damaged one is not.
        val digest = asset?.optString("digest").orEmpty().takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase()
        val update = asset?.let { Update(version, it.getLong("size"), digest) }
        val right = update != null && asset.getString("browser_download_url") == update.url && update.size in 1..MAX_BYTES &&
            (digest == null || Regex("[0-9a-f]{64}").matches(digest))
        if (right) update else throw DownloadException(Problem.ANSWER)
    }
} catch (e: JSONException) {
    throw DownloadException(Problem.ANSWER, e)
}

/** Asks GitHub for the latest release, which leaves out drafts and pre-releases. */
class UpdateCheck(
    timeoutMs: Int = 20_000,
    connect: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) : Fetcher(timeoutMs, connect) {
    /** Null when [installed] is the newest. Runs on the calling thread. */
    fun run(installed: String): Update? {
        val answer = try {
            val connection = follow(LATEST)
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> connection.inputStream.use { it.upTo(MAX_ANSWER) }.decodeToString()
                403, 429 -> throw DownloadException(Problem.LIMITED)
                else -> throw DownloadException(Problem.REFUSED)
            }
        } catch (e: TooLargeException) {
            throw DownloadException(Problem.ANSWER, e)
        } catch (e: IOException) {
            throw DownloadException(Problem.OFFLINE, e)
        } finally {
            disconnect()
        }
        return updateIn(answer, installed)
    }

    companion object {
        const val LATEST = "https://api.github.com/repos/shuili1013/Pamogug/releases/latest"
        private const val MAX_ANSWER = 1_000_000
    }
}

/** What speaks against putting [file], a download of [update], over the [installed] app, or null. */
fun problemOf(file: File, update: Update, installed: AppRecord, phone: Phone): Problem? {
    if (file.length() != update.size || update.sha256 != null && sha256(file) != update.sha256) return Problem.CORRUPT
    val app = phone.archive(file) ?: return Problem.WRONG_APP
    return when {
        app.packageName != installed.packageName || app.versionName != update.versionName || app.versionCode <= installed.versionCode -> Problem.WRONG_APP
        app.signers.isEmpty() || app.signers != installed.signers -> Problem.SIGNER
        else -> null
    }
}
