package tw.pamogug.manager.report

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tw.pamogug.manager.BuildConfig
import tw.pamogug.manager.R
import tw.pamogug.manager.map.ITEMS
import tw.pamogug.manager.map.PositionPicker
import tw.pamogug.manager.map.Whereabouts
import tw.pamogug.manager.map.heading
import tw.pamogug.manager.map.laneOnly
import tw.pamogug.manager.map.limits
import tw.pamogug.manager.map.title
import tw.pamogug.manager.ui.Block
import tw.pamogug.manager.ui.MainButton
import tw.pamogug.manager.ui.Note
import tw.pamogug.manager.ui.OtherButton
import tw.pamogug.manager.ui.Page
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private const val MAX_NOTE = 200

/** The form for the report that was begun. [done] leaves it. */
@Composable
fun ReportScreen(desk: ReportDesk, done: () -> Unit) {
    val start = desk.start
    if (start == null) {
        // Android had ended the app in between.
        LaunchedEffect(Unit) { done() }
        return
    }
    val scope = rememberCoroutineScope()
    val point = start.point
    var id by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var type by rememberSaveable { mutableStateOf(if (point == null) ReportType.MISSING else null) }
    var lat by rememberSaveable { mutableStateOf(start.lat) }
    var lng by rememberSaveable { mutableStateOf(start.lng) }
    var accuracy by rememberSaveable { mutableStateOf<Int?>(null) }
    var atPole by rememberSaveable { mutableStateOf(false) }
    var items by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var to by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var limit by rememberSaveable { mutableStateOf("") }
    var limitSlow by rememberSaveable { mutableStateOf("") }
    var lane by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var sent by rememberSaveable { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun ask(question: () -> Answer, then: () -> Unit) {
        busy = true
        problem = null
        scope.launch {
            val answer = withContext(Dispatchers.IO) { question() }
            busy = false
            if (answer == Answer.Done) then() else problem = answer.text()
        }
    }

    if (sent) return Page {
        Text(stringResource(R.string.report_thanks), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.report_thanks_why))
        MainButton(R.drawable.ic_ok, stringResource(R.string.report_done), !busy, done)
        OtherButton(stringResource(R.string.report_take_back), !busy) {
            ask({ desk.takeBack(id) }) {
                sent = false
                id = UUID.randomUUID().toString()
            }
        }
        Problem(problem)
    }

    Page {
        Note(stringResource(R.string.report_park))
        if (point != null) {
            Block {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(point.title(), style = MaterialTheme.typography.titleMedium)
                    Note(point.address)
                    Text(listOfNotNull(point.limits(), point.laneOnly(), point.heading()).joinToString(" · "))
                }
            }
            Question(R.string.report_what) {
                for (each in ReportType.entries) if (each != ReportType.MISSING) Chip(type == each, stringResource(each.title)) { type = each }
            }
        }
        val chosen = type ?: return@Page
        val all = chosen == ReportType.MISSING
        if (chosen.placed) {
            Text(stringResource(R.string.report_where), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Note(stringResource(R.string.report_where_how))
            val context = LocalContext.current
            val where = remember { Whereabouts(context.applicationContext) }
            LifecycleResumeEffect(Unit) {
                where.start()
                onPauseOrDispose { where.stop() }
            }
            var jump by remember { mutableStateOf<Fix?>(null) }
            PositionPicker(lat, lng, point, where.fix, jump, Modifier.fillMaxWidth().height(300.dp)) { newLat, newLng, byHand ->
                lat = newLat
                lng = newLng
                if (byHand) {
                    accuracy = null
                    jump = null
                }
            }
            where.fix?.let { fix ->
                OtherButton(stringResource(R.string.report_here, fix.accuracy)) {
                    jump = fix
                    accuracy = fix.accuracy
                }
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(atPole, role = Role.Checkbox) { atPole = it },
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Checkbox(atPole, null)
                Text(stringResource(R.string.report_at_pole))
            }
        }
        if (all || chosen == ReportType.KIND) Question(R.string.report_items) {
            for ((item, name) in ITEMS) Chip(item in items, stringResource(name)) { items = if (item in items) items - item else items + item }
        }
        if (all || chosen == ReportType.DIRECTION) Question(R.string.report_to, R.string.report_to_how) {
            stringArrayResource(R.array.headings).forEachIndexed { i, name ->
                val degrees = i * 45
                Chip(degrees in to, name) { to = if (degrees in to) to - degrees else (to + degrees).takeLast(2) }
            }
        }
        if (all || chosen == ReportType.LIMIT) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Speed(limit, R.string.report_speed, Modifier.weight(1f)) { limit = it }
                Speed(limitSlow, R.string.report_speed_slow, Modifier.weight(1f)) { limitSlow = it }
            }
            Question(null) {
                for ((key, name) in listOf(null to R.string.report_lane_all, "fast" to R.string.point_lane_fast, "slow" to R.string.point_lane_slow))
                    Chip(lane == key, stringResource(name)) { lane = key }
            }
        }
        OutlinedTextField(note, { note = it.take(MAX_NOTE) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.report_note)) }, minLines = 2)
        Note(stringResource(if (chosen.placed) R.string.report_sends_place else R.string.report_sends))
        Problem(problem)
        MainButton(R.drawable.ic_share, stringResource(if (busy) R.string.report_sending else R.string.report_send), !busy) {
            val fast = limit.toIntOrNull()
            val slow = limitSlow.toIntOrNull()
            problem = when {
                (all || chosen == ReportType.KIND) && items.isEmpty() -> R.string.report_needs_items
                chosen == ReportType.DIRECTION && to.isEmpty() -> R.string.report_needs_to
                chosen == ReportType.LIMIT && fast == null -> R.string.report_needs_limit
                (all || chosen == ReportType.LIMIT) && !speeds(fast, slow, lane) -> R.string.report_wrong_limit
                else -> null
            }
            if (problem == null) {
                val report = Report(
                    id, point?.id, chosen, lat.takeIf { chosen.placed }, lng.takeIf { chosen.placed }, accuracy.takeIf { chosen.placed }, atPole && chosen.placed,
                    to, fast, slow, lane, items, LocalDate.now(ZoneId.of("Asia/Taipei")).toString(), note.trim(), start.data, BuildConfig.VERSION_NAME,
                )
                ask({ desk.send(report) }) { sent = true }
            }
        }
    }
}

/** What the server takes too. */
internal fun speeds(fast: Int?, slow: Int?, lane: String?): Boolean {
    fun fits(limit: Int?) = limit == null || limit in 10..120 && limit % 5 == 0
    return fits(fast) && fits(slow) && (slow == null || fast != null && slow <= fast && lane == null)
}

private fun Answer.text() = when ((this as? Answer.Refused)?.why) {
    null -> R.string.report_lost
    "often" -> R.string.report_often
    "full" -> R.string.report_full
    "report" -> R.string.report_too_late
    else -> R.string.report_refused
}

@Composable
private fun Problem(@StringRes text: Int?) {
    if (text != null) Text(stringResource(text), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Question(@StringRes title: Int?, @StringRes how: Int? = null, answers: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    if (title != null) Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    if (how != null) Note(stringResource(how))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { answers() }
}

@Composable
private fun Chip(on: Boolean, name: String, press: () -> Unit) = FilterChip(on, press, { Text(name) })

@Composable
private fun Speed(value: String, @StringRes name: Int, modifier: Modifier, change: (String) -> Unit) = OutlinedTextField(
    value, { text -> change(text.filter(Char::isDigit).take(3)) }, modifier, label = { Text(stringResource(name)) }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
)
