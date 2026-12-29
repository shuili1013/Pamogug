package tw.pamogug.manager

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import tw.pamogug.manager.install.AppRecord
import tw.pamogug.manager.install.InstallSource
import tw.pamogug.manager.install.Phone
import tw.pamogug.manager.install.sha256
import tw.pamogug.manager.microg.DownloadException
import tw.pamogug.manager.microg.Downloader
import tw.pamogug.manager.microg.Problem
import tw.pamogug.manager.update.Update
import tw.pamogug.manager.update.UpdateCheck
import tw.pamogug.manager.update.UpdateFlow
import tw.pamogug.manager.update.UpdateState
import tw.pamogug.manager.update.UpdateStep
import tw.pamogug.manager.update.compareVersions
import tw.pamogug.manager.update.updateIn
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val APP = "tw.pamogug.manager"

private class OwnPhone : Phone {
    var self = AppRecord(APP, "2.0.1", 20001, setOf("us"))
    var archive: AppRecord? = AppRecord(APP, "2.0.2", 20002, setOf("us"))
    override fun installed(packageName: String) = self.takeIf { it.packageName == packageName }
    override fun installSource(packageName: String): InstallSource? = null
    override fun archive(apk: File) = archive
}

@RunWith(RobolectricTestRunner::class)
class UpdateFlowTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val dir = context.filesDir.resolve("update")
    private val server = Server()
    private val content = Random(2).nextBytes(300_000)
    private val phone = OwnPhone()
    private val visited = Collections.synchronizedList(mutableListOf<String>())
    private val job = Job()
    private var offline = false

    private val part = dir.resolve("2.0.2.part")
    private val apk = dir.resolve("2.0.2.apk")
    private val page = "https://github.com/shuili1013/Pamogug/releases/download/v2.0.2/Pamogug-2.0.2.apk"

    /** GitHub's answer, shortened to what is read, with one thing changed. */
    private fun answer(version: String = "2.0.2", change: (latest: JSONObject, asset: JSONObject) -> Unit = { _, _ -> }): String {
        val asset = JSONObject().put("name", "Pamogug-$version.apk").put("size", content.size).put("digest", "sha256:" + sha256(content))
            .put("browser_download_url", "https://github.com/shuili1013/Pamogug/releases/download/v$version/Pamogug-$version.apk")
        val latest = JSONObject().put("tag_name", "v$version").put("body", "…").put("assets", JSONArray().put(JSONObject().put("name", "notes.txt")).put(asset))
        change(latest, asset)
        return latest.toString()
    }

    private fun said(answer: String = answer()) = Reply(body = answer.toByteArray())

    /** Every HTTPS address leads to the local server, which speaks plain HTTP. */
    private fun connect(url: URL): HttpURLConnection {
        if (offline) throw IOException("No network")
        visited += url.toString()
        return URL("http://127.0.0.1:${server.port}${url.path}").openConnection() as HttpURLConnection
    }

    private fun process(job: Job = this.job) = UpdateFlow(
        dir, context.getSharedPreferences("u", Context.MODE_PRIVATE), phone, APP, CoroutineScope(job + Dispatchers.Default), Dispatchers.IO,
        { UpdateCheck(2000, ::connect) }, { update, part -> Downloader(update, part, retryDelayMs = 1, timeoutMs = 2000, ::connect) },
    )

    private fun replies(vararg replies: Reply) = server.replies.run { clear(); addAll(replies) }

    private fun UpdateFlow.until(test: (UpdateState) -> Boolean) = runBlocking { withTimeout(20_000) { state.first(test) } }
    private fun UpdateFlow.outcome() = until { it.step is UpdateStep.Ready || it.step is UpdateStep.Failed || it.step == UpdateStep.Newest }

    private fun assertRefused(problem: Problem) {
        val state = process().apply { start() }.outcome()
        assertEquals(UpdateStep.Failed(problem), state.step)
        assertNull(state.update)
        assertFalse(state.installNow)
        assertFalse(part.exists() || apk.exists())
    }

    @After fun close() {
        job.cancel()
        server.close()
    }

    // ---- what GitHub says ----------------------------------------------------------------

    @Test fun `versions are compared as numbers`() {
        for ((older, newer) in listOf("2.0.1" to "2.0.2", "2.0.9" to "2.0.10", "1.0.3" to "2.0.0", "2.0.1" to "2.1", "2.9.9" to "10.0")) {
            assertTrue(compareVersions(older, newer) < 0, "$older $newer")
            assertTrue(compareVersions(newer, older) > 0, "$older $newer")
        }
        assertEquals(0, compareVersions("2.0", "2.0.0"))
        assertEquals(0, compareVersions("2.0.1", "2.0.1"))
    }

    @Test fun `a newer release is offered, the same or an older one is not`() {
        assertEquals(Update("2.0.2", content.size.toLong(), sha256(content)), updateIn(answer(), "2.0.1"))
        assertEquals(page, updateIn(answer(), "2.0.1")!!.url)
        for (installed in listOf("2.0.2", "2.0.3", "2.0.10", "3.0")) assertNull(updateIn(answer(), installed), installed)
        // The releases before 2.0.0 had other files.
        assertNull(updateIn(answer("1.0.3") { latest, _ -> latest.put("assets", JSONArray()) }, "2.0.1"))
    }

    @Test fun `without a digest, or with one of another kind, the signature has to do`() {
        assertNull(updateIn(answer { _, asset -> asset.remove("digest") }, "2.0.1")!!.sha256)
        assertNull(updateIn(answer { _, asset -> asset.put("digest", JSONObject.NULL) }, "2.0.1")!!.sha256)
        assertNull(updateIn(answer { _, asset -> asset.put("digest", "sha512:00") }, "2.0.1")!!.sha256)
    }

    @Test fun `an answer that is not a release of this app is refused`() {
        val download = "https://github.com/shuili1013/Pamogug/releases/download"
        fun address(url: String) = answer { _, asset -> asset.put("browser_download_url", url) }
        val wrong = listOf(
            "", "<html>", "[]", "{}", answer().dropLast(20),
            answer { latest, _ -> latest.put("tag_name", "2.0.2") },
            answer { latest, _ -> latest.put("tag_name", "v2.0.2/../x") },
            answer { latest, _ -> latest.put("tag_name", "v99999999999.0") },
            answer { latest, _ -> latest.remove("assets") },
            answer { latest, _ -> latest.put("assets", JSONArray()) },
            answer { _, asset -> asset.put("name", "Pamogug.apk") },
            answer { _, asset -> asset.put("size", 0) },
            answer { _, asset -> asset.put("size", -1) },
            answer { _, asset -> asset.put("size", 3_000_000_000L) },
            answer { _, asset -> asset.remove("size") },
            answer { _, asset -> asset.put("digest", "sha256:12") },
            address("https://example.test/Pamogug-2.0.2.apk"),
            address(page.replace("https:", "http:")),
            address(page.replace("shuili1013", "somebody")),
            address(page.replace("github.com", "github.com.example.test")),
            address("$download/v2.0.1/Pamogug-2.0.1.apk"),
            address("$download/../../../other/x/releases/download/v2.0.2/Pamogug-2.0.2.apk"),
        )
        for (one in wrong) assertEquals(Problem.ANSWER, assertFailsWith<DownloadException>(one) { updateIn(one, "2.0.1") }.problem, one)
    }

    // ---- the whole way -------------------------------------------------------------------

    @Test fun `nothing is asked before the user does`() {
        replies(said())
        assertEquals("2.0.1", process().until { it.installed != null }.installed)
        Thread.sleep(100)
        assertEquals(emptyList(), visited)
    }

    @Test fun `one tap asks, downloads, checks and opens the installer`() {
        replies(said(), Reply(302, location = "https://files.example.test/b.apk"), Reply(body = content))
        val flow = process().apply { start() }
        val state = flow.outcome()
        assertEquals(UpdateStep.Ready(apk), state.step)
        assertEquals("2.0.2", state.update?.versionName)
        assertTrue(state.installNow)
        assertContentEquals(content, apk.readBytes())
        assertEquals(listOf(UpdateCheck.LATEST, page, "https://files.example.test/b.apk"), visited)
        for (request in server.requests) {
            assertTrue("user-agent: mozilla/5.0 (linux; android 10; k)" in request)
            assertEquals(emptySet(), request.drop(1).map { it.substringBefore(':') }.toSet() - setOf("user-agent", "accept-encoding", "host", "connection", "accept"))
        }
    }

    @Test fun `after the update the file is gone and the user is told once`() {
        replies(said(), Reply(body = content))
        val old = Job(job)
        process(old).apply { start(); outcome(); installStarting() }
        old.cancel()
        // The user said no in Android's dialog: still the old version, and the file is of use.
        assertEquals(UpdateStep.Idle, process().until { it.installed != null }.step)
        assertTrue(apk.exists())

        phone.self = phone.self.copy(versionName = "2.0.2", versionCode = 20002)
        assertEquals(UpdateStep.Updated, process().until { it.installed == "2.0.2" }.step)
        assertFalse(apk.exists())
        assertEquals(UpdateStep.Idle, process().until { it.installed == "2.0.2" }.step)
    }

    @Test fun `the newest version is installed`() {
        for (version in listOf("2.0.1", "2.0.0", "1.0.3")) {
            replies(said(answer(version)))
            val state = process().apply { start() }.outcome()
            assertEquals(UpdateStep.Newest, state.step)
            assertNull(state.update)
        }
        assertEquals(listOf(UpdateCheck.LATEST), visited.distinct())
    }

    @Test fun `no network`() {
        offline = true
        assertRefused(Problem.OFFLINE)
        offline = false
        replies(said().copy(cutAt = 40))
        assertRefused(Problem.OFFLINE)
    }

    @Test fun `GitHub refuses`() {
        for ((code, problem) in listOf(403 to Problem.LIMITED, 429 to Problem.LIMITED, 404 to Problem.REFUSED, 500 to Problem.REFUSED)) {
            visited.clear()
            replies(Reply(code))
            assertRefused(problem)
            assertEquals(1, visited.size, "$code")
        }
    }

    @Test fun `an answer without end, or no answer to the question`() {
        for (body in listOf("{\"a\":\"" + "x".repeat(1_100_000), "<html>", answer { latest, _ -> latest.put("assets", JSONArray()) })) {
            replies(Reply(body = body.toByteArray()))
            assertRefused(Problem.ANSWER)
        }
        assertEquals(listOf(UpdateCheck.LATEST), visited.distinct())
    }

    @Test fun `redirects to http are not followed`() {
        replies(Reply(302, location = "http://api.github.com/x"), said())
        assertRefused(Problem.INSECURE)
        replies(said(), Reply(302, location = "http://example.test/b.apk"), Reply(body = content))
        assertRefused(Problem.INSECURE)
        assertEquals(3, server.requests.size)
    }

    @Test fun `another file than GitHub's digest or size says`() {
        replies(said(), Reply(body = content.clone().also { it[5] = (it[5] + 1).toByte() }))
        assertRefused(Problem.CORRUPT)
        replies(said(answer { _, asset -> asset.remove("digest") }), Reply(body = content + 1))
        assertRefused(Problem.CORRUPT)
    }

    @Test fun `only this app, newer, in the version that was promised`() {
        val right = phone.archive!!
        for (wrong in listOf(right.copy(packageName = "other"), right.copy(versionCode = 20001), right.copy(versionCode = 20000), right.copy(versionName = "2.0.3"), null)) {
            phone.archive = wrong
            replies(said(answer { _, asset -> asset.remove("digest") }), Reply(body = content))
            assertRefused(Problem.WRONG_APP)
        }
    }

    @Test fun `only from the signer of the app that is running`() {
        val right = phone.archive!!
        for (wrong in listOf(setOf("them"), setOf("us", "them"), emptySet())) {
            phone.archive = right.copy(signers = wrong)
            replies(said(), Reply(body = content))
            assertRefused(Problem.SIGNER)
        }
        // Neither of them readable is not the same signer.
        phone.self = phone.self.copy(signers = emptySet())
        replies(said(), Reply(body = content))
        assertRefused(Problem.SIGNER)
    }

    @Test fun `a broken download goes on, in the same process and in the next`() {
        replies(said(), Reply(body = content, cutAt = 100_000), Reply(503))
        val flow = process().apply { start() }
        val state = flow.outcome()
        val step = assertIs<UpdateStep.Failed>(state.step)
        assertEquals(Problem.CONNECTION, step.problem)
        assertEquals(part.length(), step.arrived)
        assertTrue(step.arrived > 0)
        assertEquals("2.0.2", state.update?.versionName)

        // The question is answered already.
        replies(Reply(body = content, cutAt = 50_000), Reply(503))
        visited.clear()
        flow.start()
        flow.until { (it.step as? UpdateStep.Failed)?.arrived ?: 0 > step.arrived }
        assertEquals(setOf(page), visited.toSet())

        val had = part.length()
        replies(said(), Reply(body = content))
        val again = process()
        again.until { it.installed != null }
        assertEquals(had, part.length())
        again.start()
        assertIs<UpdateStep.Ready>(again.outcome().step)
        assertTrue("range: bytes=$had-" in server.requests.last())
        assertContentEquals(content, apk.readBytes())
    }

    @Test fun `a check without a network leaves what has arrived`() {
        dir.mkdirs()
        part.writeBytes(content.copyOf(1000))
        offline = true
        assertEquals(UpdateStep.Failed(Problem.OFFLINE), process().apply { start() }.outcome().step)
        assertEquals(1000, part.length())
    }

    @Test fun `a file changed after its check is caught before the next install`() {
        replies(said(), Reply(body = content))
        val flow = process().apply { start() }
        flow.outcome()
        flow.installStarting()
        apk.writeBytes(content.reversedArray())
        flow.start()
        assertEquals(UpdateStep.Failed(Problem.CORRUPT), flow.until { it.step is UpdateStep.Failed }.step)
        assertFalse(apk.exists())
    }

    @Test fun `cancelling ends the question`() {
        replies(said().copy(cutAt = 40, stall = true))
        val flow = process().apply { start() }
        runBlocking { withTimeout(5000) { while (server.requests.isEmpty()) Thread.sleep(10) } }
        flow.cancel()
        flow.until { it.step == UpdateStep.Idle }
        Thread.sleep(100)
        assertEquals(UpdateStep.Idle, flow.state.value.step)
        assertEquals(1, server.requests.size)
    }

    @Test fun `cancelling a download removes the file, and a new tap starts over`() {
        replies(said(), Reply(body = content, cutAt = 100_000, stall = true))
        val flow = process().apply { start() }
        flow.until { (it.step as? UpdateStep.Downloading)?.arrived ?: 0 > 0 }
        flow.cancel()
        val state = flow.until { it.step == UpdateStep.Idle }
        assertNull(state.update)
        assertFalse(part.exists())
        assertEquals(2, server.requests.size)

        replies(said(), Reply(body = content))
        flow.start()
        assertIs<UpdateStep.Ready>(flow.outcome().step)
        assertFalse(server.requests.last().any { it.startsWith("range") })
        assertContentEquals(content, apk.readBytes())
    }
}
