package tw.pamogug.manager.ui

import android.content.ActivityNotFoundException
import android.net.ConnectivityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import tw.pamogug.manager.Pages
import tw.pamogug.manager.R
import tw.pamogug.manager.health.Status
import tw.pamogug.manager.install.Installer
import tw.pamogug.manager.microg.MICROG
import tw.pamogug.manager.microg.Microg
import tw.pamogug.manager.microg.MicrogFlow
import tw.pamogug.manager.microg.MicrogState
import tw.pamogug.manager.microg.MicrogStep
import tw.pamogug.manager.microg.Problem
import tw.pamogug.manager.microg.installable
import tw.pamogug.manager.microg.megabytes
import java.io.File

/** What can be done about MicroG as it is: the download with its progress, replacing another one, signing in. [compact] leaves out the way round. */
@Composable
fun ColumnScope.MicrogActions(flow: MicrogFlow, state: MicrogState, installer: Installer, compact: Boolean = false) {
    val context = LocalContext.current
    var metered by rememberSaveable { mutableStateOf(false) }
    var replacing by rememberSaveable { mutableStateOf(false) }
    when (val present = state.present) {
        is Microg.Foreign -> {
            OtherButton(R.string.microg_replace) { replacing = true }
            OtherButton(R.string.microg_settings) { context.openMicrog(present.app.packageName) }
        }
        is Microg.Current -> OtherButton(R.string.microg_settings) { context.openMicrog(present.app.packageName) }
        is Microg.Version8 -> OtherButton(R.string.microg_settings) { context.openMicrog(present.app.packageName) }
        is Microg.Disabled -> OtherButton(R.string.fix_app_info) {
            context.openAppInfo(present.app.packageName)
        }
        else -> {}
    }
    val arrived = when (val step = state.step) {
        is MicrogStep.Idle -> step.arrived
        is MicrogStep.Failed -> step.arrived
        else -> 0
    }
    if (state.present?.installable == true) {
        val step = state.step
        when (step) {
            is MicrogStep.Downloading -> {
                Note(stringResource(R.string.microg_downloading, megabytes(step.arrived), MICROG.megabytes))
                Progress(step.arrived.toFloat() / MICROG.size)
                OtherButton(R.string.cancel) { flow.cancel() }
            }
            MicrogStep.Verifying -> {
                Note(stringResource(R.string.microg_verifying))
                Progress(null)
            }
            is MicrogStep.Failed -> StatusLine(Status.PROBLEM, problemText(step.problem, 2 * MICROG.megabytes))
            else -> {}
        }
        if (step !is MicrogStep.Downloading && step != MicrogStep.Verifying) {
            val label = when {
                step is MicrogStep.Ready || arrived >= MICROG.size -> stringResource(R.string.microg_install)
                arrived > 0 -> stringResource(R.string.microg_resume, megabytes(MICROG.size - arrived))
                else -> stringResource(R.string.microg_download, MICROG.megabytes)
            }
            val start = {
                val network = context.getSystemService(ConnectivityManager::class.java)
                if (arrived < MICROG.size && step !is MicrogStep.Ready && network.isActiveNetworkMetered) metered = true else flow.start()
            }
            // Beside the main button of the screen it is the second in rank.
            if (compact) OtherButton(label, onClick = start) else MainButton(R.drawable.ic_patch, label, onClick = start)
            if (!compact || step is MicrogStep.Failed) OtherButton(R.string.fix_microg) { context.openPage(Pages.MICROG) }
        }
    }
    if (metered) Confirm(
        R.string.microg_metered_title, stringResource(R.string.microg_metered_text, megabytes(MICROG.size - arrived)), R.string.microg_metered_confirm, { metered = false },
    ) { flow.start() }
    if (replacing) Confirm(R.string.microg_replace_title, R.string.microg_replace_text, R.string.microg_replace_confirm, { replacing = false }) {
        context.open(installer.uninstallIntent(MICROG.packageName))
    }
}

/** What went wrong with a download, of MicroG or of this app. */
@Composable
fun problemText(problem: Problem, neededMegabytes: Int) = when (problem) {
    Problem.NO_SPACE -> stringResource(R.string.microg_no_space, neededMegabytes)
    Problem.CONNECTION -> stringResource(R.string.microg_connection)
    Problem.INSECURE -> stringResource(R.string.microg_insecure)
    Problem.REFUSED -> stringResource(R.string.microg_refused)
    Problem.CORRUPT -> stringResource(R.string.microg_corrupt)
    Problem.WRONG_APP -> stringResource(R.string.microg_wrong_app)
    Problem.OFFLINE -> stringResource(R.string.update_offline)
    Problem.LIMITED -> stringResource(R.string.update_limited)
    Problem.ANSWER -> stringResource(R.string.update_answer)
    Problem.SIGNER -> stringResource(R.string.update_signer)
}

/** Opens Android's installer for [apk] once [now] is set, after asking for the permission to install if that is missing. */
@Composable
fun InstallWhen(
    now: Boolean, apk: File?, installer: Installer, starting: () -> Unit, postponed: () -> Unit, missing: () -> Unit = {}, returned: () -> Unit = {},
) {
    val context = LocalContext.current
    var allowing by rememberSaveable { mutableStateOf(false) }
    val result = rememberLauncherForActivityResult(StartActivityForResult()) { returned() }
    val install = {
        val component = installer.systemInstaller()
        if (component == null) missing() else if (apk != null) {
            starting()
            try {
                result.launch(installer.installIntent(installer.uriOf(apk), component, asPlayStore = false))
            } catch (e: ActivityNotFoundException) {
                context.open()
            }
        }
    }
    val permission = rememberLauncherForActivityResult(StartActivityForResult()) { if (installer.allowed()) install() }
    LaunchedEffect(now) {
        if (!now) return@LaunchedEffect
        if (installer.allowed()) install() else {
            postponed()
            allowing = true
        }
    }
    if (allowing) Confirm(R.string.allow_title, R.string.allow_text, R.string.allow_open, { allowing = false }) {
        permission.launch(installer.allowIntent())
    }
}

/** Once per app, not per screen: opens Android's installer when a download is ready, then offers the sign-in. */
@Composable
fun MicrogInstall(flow: MicrogFlow, state: MicrogState, installer: Installer) {
    val context = LocalContext.current
    InstallWhen(state.installNow, (state.step as? MicrogStep.Ready)?.apk, installer, flow::installStarting, flow::installPostponed, returned = flow::refresh)
    if (state.justInstalled) Confirm(R.string.microg_done_title, R.string.microg_done_text, R.string.microg_done_confirm, flow::signInSeen, R.string.microg_done_later) {
        context.openMicrog(MICROG.packageName)
    }
}
