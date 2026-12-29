package tw.pamogug.manager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tw.pamogug.manager.Pages
import tw.pamogug.manager.R
import tw.pamogug.manager.health.Status
import tw.pamogug.manager.install.Installer
import tw.pamogug.manager.microg.Problem
import tw.pamogug.manager.microg.megabytes
import tw.pamogug.manager.update.UpdateFlow
import tw.pamogug.manager.update.UpdateState
import tw.pamogug.manager.update.UpdateStep

/** The version that is running. One tap looks for a newer one, downloads it and opens Android's installer. */
@Composable
fun UpdateButton(flow: UpdateFlow, state: UpdateState, enabled: Boolean) {
    val busy = state.step == UpdateStep.Checking || state.step is UpdateStep.Downloading || state.step == UpdateStep.Verifying
    SmallButton(R.drawable.ic_refresh, stringResource(R.string.update_check, state.installed.orEmpty()), enabled && !busy) { flow.start() }
}

/** How far the update is, and what can be done about it. */
@Composable
fun UpdateBlock(flow: UpdateFlow, state: UpdateState, withMaps: Boolean, enabled: Boolean) = Block {
    val context = LocalContext.current
    val step = state.step
    val update = state.update
    Column(
        // A screen reader tells the outcome, but not every megabyte.
        Modifier.semantics { if (step !is UpdateStep.Downloading) liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp),
    ) {
        when (step) {
            UpdateStep.Checking -> Working(stringResource(R.string.update_checking), null)
            is UpdateStep.Downloading -> if (update != null) {
                Working(stringResource(R.string.update_downloading, update.versionName, megabytes(step.arrived), update.megabytes), step.arrived.toFloat() / update.size)
                Note(stringResource(R.string.update_closes))
            }
            UpdateStep.Verifying -> Working(stringResource(R.string.microg_verifying), null)
            is UpdateStep.Ready -> Note(stringResource(R.string.update_closes))
            UpdateStep.Newest -> StatusLine(Status.OK, stringResource(R.string.update_newest))
            UpdateStep.Updated -> {
                StatusLine(Status.OK, stringResource(R.string.update_done, state.installed.orEmpty()))
                if (withMaps) Note(stringResource(R.string.update_done_maps))
            }
            is UpdateStep.Failed -> StatusLine(
                Status.PROBLEM, problemText(step.problem, 2 * (update?.megabytes ?: 0)),
                if (step.problem == Problem.SIGNER) stringResource(R.string.update_signer_more) else null,
            )
            UpdateStep.Idle -> {}
        }
    }
    when (step) {
        UpdateStep.Checking, is UpdateStep.Downloading -> OtherButton(R.string.cancel) { flow.cancel() }
        is UpdateStep.Ready -> OtherButton(stringResource(R.string.update_install, update?.versionName.orEmpty()), enabled) { flow.start() }
        is UpdateStep.Failed -> {
            val left = if (update != null && step.arrived > 0) megabytes(update.size - step.arrived) else null
            OtherButton(if (left != null) stringResource(R.string.microg_resume, left) else stringResource(R.string.retry), enabled) { flow.start() }
            OtherButton(R.string.update_page) { context.openPage(Pages.RELEASES) }
        }
        else -> {}
    }
}

@Composable
private fun Working(text: String, part: Float?) {
    Note(text)
    Progress(part)
}

/** Once per app, not per screen. */
@Composable
fun UpdateInstall(flow: UpdateFlow, state: UpdateState, installer: Installer) {
    val context = LocalContext.current
    InstallWhen(
        state.installNow, (state.step as? UpdateStep.Ready)?.apk, installer, flow::installStarting, flow::installPostponed,
        missing = { flow.installPostponed(); context.toast(R.string.install_no_installer) },
    )
}
