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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
private val COMMON = listOf("speed", "red", "average")
private val SPEEDS = 30..110 step 10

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
    var way by rememberSaveable { mutableStateOf<Int?>(null) }
    var both by rememberSaveable { mutableStateOf(false) }
    var limit by rememberSaveable { mutableStateOf<Int?>(null) }
    var limitSlow by rememberSaveable { mutableStateOf<Int?>(null) }
    var lane by rememberSaveable { mutableStateOf<String?>(null) }
    // For one that is missing, first the pole is placed and then the rest is asked.
    var drawing by rememberSaveable { mutableStateOf(false) }
    var moreItems by rememberSaveable { mutableStateOf(false) }
    var moreLimits by rememberSaveable { mutableStateOf(false) }
    var noted by rememberSaveable { mutableStateOf(false) }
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
                for (each in ReportType.entries) if (each != ReportType.MISSING) Chip(type == each, stringResource(each.title)) {
                    type = each
                    problem = null
                    lat = start.lat
                    lng = start.lng
                }
            }
        }
        val chosen = type ?: return@Page
        val all = chosen == ReportType.MISSING
        val draws = chosen == ReportType.DIRECTION || all && drawing
        val to = way?.let { if (both) listOf(it, (it + 180) % 360) else listOf(it) }.orEmpty()
        if (chosen.placed || draws) {
            Heading(if (draws) R.string.report_to else R.string.report_where)
            Text(stringResource(if (!draws) R.string.report_where_how else if (way == null) R.string.report_to_how else R.string.report_to_again))
            val context = LocalContext.current
            val where = remember { Whereabouts(context.applicationContext) }
            LifecycleResumeEffect(Unit) {
                where.start()
                onPauseOrDispose { where.stop() }
            }
            var jump by remember { mutableStateOf<Fix?>(null) }
            key(chosen) {
                PositionPicker(
                    lat, lng, point, where.fix, jump, Modifier.fillMaxWidth().height(330.dp), to,
                    if (!draws) null else { drawn ->
                        way = drawn
                        problem = null
                    },
                ) { newLat, newLng, byHand ->
                    if (!draws) {
                        lat = newLat
                        lng = newLng
                    }
                    if (byHand) {
                        accuracy = null
                        atPole = false
                        jump = null
                    }
                }
            }
            if (!draws) where.fix?.let { fix ->
                OtherButton(stringResource(R.string.report_here, fix.accuracy)) {
                    jump = fix
                    accuracy = fix.accuracy
                    atPole = true
                }
            }
            if (draws && way != null) Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(both, role = Role.Checkbox) { both = it },
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Checkbox(both, null)
                Text(stringResource(R.string.report_both), Modifier.weight(1f))
                // A finger that only wanted to scroll draws too.
                More(R.string.report_to_clear) {
                    way = null
                    both = false
                }
            }
            if (all) {
                if (drawing) More(R.string.report_place_again) { drawing = false } else {
                    MainButton(R.drawable.ic_ok, stringResource(R.string.report_place_right)) { drawing = true }
                    return@Page
                }
            }
        }
        if (all || chosen == ReportType.KIND) {
            Question(R.string.report_items, R.string.report_items_how) {
                for ((item, name) in ITEMS) if (moreItems || item in COMMON || item in items)
                    Chip(item in items, stringResource(name)) { items = if (item in items) items - item else items + item }
                if (!moreItems) More(R.string.report_more) { moreItems = true }
            }
        }
        if (all || chosen == ReportType.LIMIT) {
            Question(R.string.report_speed, R.string.report_skip.takeIf { all }) {
                for (each in SPEEDS) Chip(limit == each, "$each") { limit = if (limit == each) null else each }
                if (!moreLimits) More(R.string.report_speed_more) { moreLimits = true }
            }
            if (moreLimits) {
                Question(R.string.report_speed_slow) {
                    for (each in SPEEDS) Chip(limitSlow == each, "$each") {
                        limitSlow = if (limitSlow == each) null else each
                        lane = null
                    }
                }
                Question(null) {
                    for ((key, name) in listOf(null to R.string.report_lane_all, "fast" to R.string.point_lane_fast, "slow" to R.string.point_lane_slow)) Chip(lane == key, stringResource(name)) {
                        lane = key
                        if (key != null) limitSlow = null
                    }
                }
            }
        }
        if (noted) OutlinedTextField(note, { note = it.take(MAX_NOTE) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.report_note)) }, minLines = 2)
        else More(R.string.report_note_add) { noted = true }
        Problem(problem)
        MainButton(R.drawable.ic_share, stringResource(if (busy) R.string.report_sending else R.string.report_send), !busy) {
            val slow = limitSlow
            problem = when {
                (all || chosen == ReportType.KIND) && items.isEmpty() -> R.string.report_needs_items
                chosen == ReportType.DIRECTION && to.isEmpty() -> R.string.report_needs_to
                chosen == ReportType.LIMIT && limit == null -> R.string.report_needs_limit
                slow != null && slow > (limit ?: 0) -> R.string.report_wrong_limit
                else -> null
            }
            if (problem == null) {
                val report = Report(
                    id, point?.id, chosen, lat.takeIf { chosen.placed }, lng.takeIf { chosen.placed }, accuracy.takeIf { chosen.placed }, atPole && chosen.placed,
                    to, limit, slow, lane, items, LocalDate.now(ZoneId.of("Asia/Taipei")).toString(), note.trim(), start.data, BuildConfig.VERSION_NAME,
                )
                ask({ desk.send(report) }) { sent = true }
            }
        }
        Note(stringResource(if (chosen.placed) R.string.report_sends_place else R.string.report_sends))
    }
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
    if (title != null) Heading(title)
    if (how != null) Note(stringResource(how))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { answers() }
}

@Composable
private fun Chip(on: Boolean, name: String, press: () -> Unit) = FilterChip(on, press, { Text(name) })

@Composable
private fun Heading(@StringRes text: Int) = Text(stringResource(text), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** Something fewer people need. */
@Composable
private fun More(@StringRes text: Int, press: () -> Unit) = TextButton(press) { Text(stringResource(text)) }
