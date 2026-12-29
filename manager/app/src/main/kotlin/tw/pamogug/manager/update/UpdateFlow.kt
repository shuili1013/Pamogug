package tw.pamogug.manager.update

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tw.pamogug.manager.install.Phone
import tw.pamogug.manager.microg.DownloadException
import tw.pamogug.manager.microg.Downloader
import tw.pamogug.manager.microg.Fetcher
import tw.pamogug.manager.microg.Problem
import java.io.File

sealed interface UpdateStep {
    data object Idle : UpdateStep
    data object Checking : UpdateStep
    /** GitHub has nothing newer. */
    data object Newest : UpdateStep
    data class Downloading(val arrived: Long) : UpdateStep
    data object Verifying : UpdateStep
    /** [apk] passed every check. */
    data class Ready(val apk: File) : UpdateStep
    data class Failed(val problem: Problem, val arrived: Long = 0) : UpdateStep
    /** This is the first start after an update. */
    data object Updated : UpdateStep
}

data class UpdateState(
    /** The version that is running, null until the phone has been asked. */
    val installed: String? = null,
    val step: UpdateStep = UpdateStep.Idle,
    /** What was found, as long as it can still be installed or downloaded further. */
    val update: Update? = null,
    /** [UpdateStep.Ready] was just reached and Android's installer should open. */
    val installNow: Boolean = false,
)

/**
 * Updates this app from its releases on GitHub. Nothing is asked before [start]. Android ends the process when it
 * installs the update, so what is left to do happens at the next start. Call it on the main thread.
 */
class UpdateFlow(
    private val dir: File,
    private val saved: SharedPreferences,
    private val phone: Phone,
    private val packageName: String,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val check: () -> UpdateCheck = { UpdateCheck() },
    private val downloader: (Update, File) -> Downloader = { update, part -> Downloader(update, part) },
) {
    private val current = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = current.asStateFlow()
    private var job: Job? = null
    @Volatile private var active: Fetcher? = null

    init {
        scope.launch {
            val version = withContext(io) { me().versionName.also(::tidy) }
            val fresh = saved.getString(INSTALLING, null) == version
            if (fresh) saved.edit { remove(INSTALLING) }
            current.update { it.copy(installed = version, step = if (fresh && it.step == UpdateStep.Idle) UpdateStep.Updated else it.step) }
        }
    }

    private fun me() = checkNotNull(phone.installed(packageName))

    /** Only what is newer than [installed] can still be of use. */
    private fun tidy(installed: String) {
        dir.listFiles()?.filter { compareVersions(it.nameWithoutExtension, installed) <= 0 }?.forEach { it.delete() }
    }

    /** Looks for a newer version, downloads and checks it and asks for its installation. Goes on with one found before. */
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            val step = withContext(io) { fetch() }
            current.update { it.copy(step = step, installNow = step is UpdateStep.Ready) }
        }
    }

    private suspend fun fetch(): UpdateStep = try {
        val update = current.value.update ?: look()
        if (update == null) UpdateStep.Newest else UpdateStep.Ready(download(update))
    } catch (e: DownloadException) {
        val update = current.value.update
        val more = e.problem == Problem.CONNECTION || e.problem == Problem.NO_SPACE
        if (update != null && !more) {
            delete()
            current.update { it.copy(update = null) }
        }
        UpdateStep.Failed(e.problem, if (update != null && more) partOf(update).length() else 0)
    }

    private fun look(): Update? {
        current.update { it.copy(step = UpdateStep.Checking) }
        val found = check().also { active = it }.run(me().versionName)
        current.update { it.copy(update = found) }
        return found
    }

    private suspend fun download(update: Update): File {
        val part = partOf(update)
        val apk = File(dir, "${update.versionName}.apk")
        dir.mkdirs()
        dir.listFiles()?.filter { it != part && it != apk }?.forEach { it.delete() }
        if (!apk.isFile) {
            // Once for the file and once for Android's copy while it installs.
            if (dir.usableSpace < 2 * update.size - part.length()) throw DownloadException(Problem.NO_SPACE)
            current.update { it.copy(step = UpdateStep.Downloading(part.length())) }
            val from = downloader(update, part).also { active = it }
            from.run { arrived -> current.update { it.copy(step = UpdateStep.Downloading(arrived)) } }
        }
        current.update { it.copy(step = UpdateStep.Verifying) }
        val file = if (apk.isFile) apk else part
        problemOf(file, update, me(), phone)?.let { throw DownloadException(it) }
        if (file == part && !part.renameTo(apk)) throw DownloadException(Problem.NO_SPACE)
        return apk
    }

    /** Stops and throws away what has arrived. */
    fun cancel() {
        val running = job ?: return
        scope.launch {
            // First the job, or it would take the closed connection for a broken one and try again.
            running.cancel()
            withContext(io) { active?.close() }
            running.join()
            withContext(io) { delete() }
            current.update { it.copy(step = UpdateStep.Idle, update = null, installNow = false) }
        }
    }

    /** To be called just before Android's installer opens. */
    fun installStarting() {
        saved.edit(commit = true) { putString(INSTALLING, current.value.update?.versionName) }
        current.update { it.copy(installNow = false) }
    }

    /** The installation was not started after all. */
    fun installPostponed() = current.update { it.copy(installNow = false) }

    private fun partOf(update: Update) = File(dir, "${update.versionName}.part")

    private fun delete() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private companion object {
        const val INSTALLING = "update_installing"
    }
}
