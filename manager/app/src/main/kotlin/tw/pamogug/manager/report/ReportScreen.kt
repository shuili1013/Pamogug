package tw.pamogug.manager.report

import android.graphics.BitmapFactory
import android.util.Patterns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tw.pamogug.manager.BuildConfig
import tw.pamogug.manager.R
import tw.pamogug.manager.health.Status
import tw.pamogug.manager.map.ITEMS
import tw.pamogug.manager.map.PositionPicker
import tw.pamogug.manager.map.Whereabouts
import tw.pamogug.manager.map.heading
import tw.pamogug.manager.map.laneOnly
import tw.pamogug.manager.map.limits
import tw.pamogug.manager.map.title
import tw.pamogug.manager.ui.Arrives
import tw.pamogug.manager.ui.Block
import tw.pamogug.manager.ui.Fades
import tw.pamogug.manager.ui.MainButton
import tw.pamogug.manager.ui.Note
import tw.pamogug.manager.ui.Page
import tw.pamogug.manager.ui.Stack
import tw.pamogug.manager.ui.color

private const val MAX_NOTE = 200
private const val MAX_CONTACT = 120
/** The two sorts of enforcement, and what each of them can watch. */
private val SORTS = listOf(
    Triple("speed", R.string.map_speed, listOf("speed", "average")),
    Triple("enforcement", R.string.map_enforcement, ITEMS.keys - setOf("speed", "average")),
)
private val SPEEDS = 30..110 step 10

/** The form for the report that was begun. [done] leaves it. */
@OptIn(ExperimentalLayoutApi::class)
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
    var sorts by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var items by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var way by rememberSaveable { mutableStateOf<Int?>(null) }
    var both by rememberSaveable { mutableStateOf(false) }
    var limit by rememberSaveable { mutableStateOf<Int?>(null) }
    var limitSlow by rememberSaveable { mutableStateOf<Int?>(null) }
    var lane by rememberSaveable { mutableStateOf<String?>(null) }
    // For one that is missing, first the pole is placed and then the rest is asked.
    var drawing by rememberSaveable { mutableStateOf(false) }
    var moreLimits by rememberSaveable { mutableStateOf(false) }
    var noted by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    var mailed by rememberSaveable { mutableStateOf(false) }
    var contact by rememberSaveable { mutableStateOf("") }
    var sent by rememberSaveable { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    // The report that waits for the check.
    var waits by remember { mutableStateOf<Report?>(null) }
    val resolver = LocalContext.current.contentResolver
    val links = LocalUriHandler.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST_PHOTOS)) { chosen ->
        if (chosen.isNotEmpty()) scope.launch {
            val room = MOST_PHOTOS - desk.photos.size
            val made = withContext(Dispatchers.IO) { chosen.take(room).map { smaller(resolver, it) } }
            desk.photos += made.filterNotNull()
            problem = if (null in made) R.string.report_photo_bad else if (chosen.size > room) R.string.report_photo_many else null
        }
    }

    fun ask(question: () -> Answer, then: () -> Unit) {
        busy = true
        problem = null
        scope.launch {
            val answer = withContext(Dispatchers.IO) { question() }
            busy = false
            if (answer == Answer.Done) then() else problem = answer.text()
        }
    }

    if (sent) return Page { Arrives {
        Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Tick()
            Text(stringResource(R.string.report_thanks), Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.report_thanks_why), textAlign = TextAlign.Center)
        }
        MainButton(R.drawable.ic_ok, stringResource(R.string.report_done), !busy, done)
        TextButton({
            ask({ desk.takeBack(id) }) {
                sent = false
                desk.photos.clear()
                id = UUID.randomUUID().toString()
            }
        }, Modifier.fillMaxWidth(), !busy) { Text(stringResource(R.string.report_take_back)) }
        Problem(problem)
    } }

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
                for (each in ReportType.entries) if (each != ReportType.MISSING) Choice(type == each, stringResource(each.title)) {
                    type = each
                    problem = null
                    lat = start.lat
                    lng = start.lng
                }
            }
        }
        val chosen = type ?: return@Page
        val all = chosen == ReportType.MISSING
        val to = way?.let { if (both) listOf(it, (it + 180) % 360) else listOf(it) }.orEmpty()
        // What the map was for last, which it still shows while it folds in.
        val mapped = chosen.placed || chosen == ReportType.DIRECTION
        var use by remember { mutableStateOf(chosen) }
        if (mapped) use = chosen
        Stack {
        Fades(mapped) { key(use) {
            val draws = use == ReportType.DIRECTION || use == ReportType.MISSING && drawing
            AnimatedContent(if (!draws) 0 else if (way == null) 1 else 2, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) using SizeTransform { _, _ -> snap() } }, label = "question") { step ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Heading(if (step > 0) R.string.report_to else R.string.report_where)
                    Text(stringResource(listOf(R.string.report_where_how, R.string.report_to_how, R.string.report_to_again)[step]))
                }
            }
            val context = LocalContext.current
            val where = remember { Whereabouts(context.applicationContext) }
            LifecycleResumeEffect(Unit) {
                where.start()
                onPauseOrDispose { where.stop() }
            }
            var jump by remember { mutableStateOf<Fix?>(null) }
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
            if (all && !drawing) MainButton(R.drawable.ic_ok, stringResource(R.string.report_place_right)) { drawing = true }
            if (!draws) where.fix?.let { fix ->
                TextButton({
                    jump = fix
                    accuracy = fix.accuracy
                    atPole = true
                }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(painterResource(R.drawable.ic_locate), null, Modifier.padding(end = 10.dp).size(20.dp))
                    Text(stringResource(R.string.report_here, fix.accuracy))
                }
            }
            Fades(draws && way != null) { Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(both, role = Role.Checkbox) { both = it },
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Checkbox(both, null)
                Text(stringResource(R.string.report_both), Modifier.weight(1f))
                // A finger that only wanted to scroll draws too.
                More(R.string.report_to_clear, adds = false) {
                    way = null
                    both = false
                }
            } }
            if (all && drawing) More(R.string.report_place_again, adds = false) { drawing = false }
        } }
        Fades(!all || drawing) {
        Fades(all || chosen == ReportType.KIND) {
            Question(R.string.report_items, R.string.report_items_how) {
                for ((sort, name, below) in SORTS) Choice(sort in sorts, stringResource(name), many = true) {
                    if (sort in sorts) {
                        sorts = sorts - sort
                        items = items - below.toSet()
                    } else {
                        sorts = sorts + sort
                        // Most speed cameras are of the plain sort.
                        if (sort == "speed") items = items + "speed"
                    }
                    problem = null
                }
            }
            for ((sort, name, below) in SORTS) Fades(sort in sorts) {
                Question(name) {
                    for (item in below) Choice(item in items, stringResource(if (item == "speed") R.string.report_speed_plain else ITEMS.getValue(item)), many = true) {
                        items = if (item in items) items - item else items + item
                        problem = null
                    }
                }
            }
        }
        Fades(all || chosen == ReportType.LIMIT) {
            Question(R.string.report_speed, R.string.report_skip.takeIf { all }) { Speeds(limit) { limit = it } }
            Fades(!moreLimits, from = true) { More(R.string.report_speed_more) { moreLimits = true } }
            Fades(moreLimits) {
                Question(R.string.report_speed_slow) {
                    Speeds(limitSlow) {
                        limitSlow = it
                        lane = null
                    }
                }
                Question(null) {
                    for ((key, name) in listOf(null to R.string.report_lane_all, "fast" to R.string.point_lane_fast, "slow" to R.string.point_lane_slow)) Choice(lane == key, stringResource(name)) {
                        lane = key
                        if (key != null) limitSlow = null
                    }
                }
            }
        }
        Fades(noted) { OutlinedTextField(note, { note = it.take(MAX_NOTE) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.report_note)) }, minLines = 2) }
        if (desk.photos.isNotEmpty()) Question(R.string.report_photos) {
            for (photo in desk.photos) key(photo) { Photo(photo, desk.photos.indexOf(photo) + 1) { if (!busy) desk.photos.remove(photo) } }
        }
        Fades(mailed) { OutlinedTextField(
            contact, { contact = it.take(MAX_CONTACT); if (problem == R.string.report_wrong_contact) problem = null }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.report_contact)) },
            supportingText = { Text(stringResource(R.string.report_contact_why)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        ) }
        FlowRow {
            if (!noted) More(R.string.report_note_add) { noted = true }
            if (desk.photos.size < MOST_PHOTOS) More(R.string.report_photo_add) { if (!busy) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            if (!mailed) More(R.string.report_contact_add) { mailed = true }
        }
        Problem(problem)
        waits?.let { report -> HumanCheck(desk.address) { token ->
            waits = null
            busy = false
            if (token == null) problem = R.string.report_robot
            else ask({ desk.send(report, token, contact.trim(), desk.photos.toList()) }) { sent = true }
        } }
        MainButton(R.drawable.ic_share, stringResource(if (busy) R.string.report_sending else R.string.report_send), !busy) {
            val slow = limitSlow
            problem = when {
                (all || chosen == ReportType.KIND) && sorts.isEmpty() -> R.string.report_needs_items
                (all || chosen == ReportType.KIND) && SORTS.any { (sort, _, below) -> sort in sorts && below.none { it in items } } -> R.string.report_needs_below
                chosen == ReportType.DIRECTION && to.isEmpty() -> R.string.report_needs_to
                chosen == ReportType.LIMIT && limit == null -> R.string.report_needs_limit
                slow != null && slow > (limit ?: 0) -> R.string.report_wrong_limit
                contact.isNotBlank() && !Patterns.EMAIL_ADDRESS.matcher(contact.trim()).matches() -> R.string.report_wrong_contact
                else -> null
            }
            if (problem == null) {
                busy = true
                waits = Report(
                    id, point?.id, chosen, lat.takeIf { chosen.placed }, lng.takeIf { chosen.placed }, accuracy.takeIf { chosen.placed }, atPole && chosen.placed,
                    to, limit, slow, lane, items, LocalDate.now(ZoneId.of("Asia/Taipei")).toString(), note.trim(), start.data, BuildConfig.VERSION_NAME,
                )
            }
        }
        Note(stringResource(if (chosen.placed) R.string.report_sends_place else R.string.report_sends))
        TextButton({ links.openUri(URL(URL(desk.address), "privacy").toString()) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.report_privacy)) }
        }
        }
    }
}

private fun Answer.text() = when ((this as? Answer.Refused)?.why) {
    null -> R.string.report_lost
    "often" -> R.string.report_often
    "full" -> R.string.report_full
    "report" -> R.string.report_too_late
    "robot" -> R.string.report_robot
    "check" -> R.string.report_check
    "contact" -> R.string.report_wrong_contact
    "photos" -> R.string.report_photos_full
    "photo", "size" -> R.string.report_photo_bad
    else -> R.string.report_refused
}

@Composable
private fun Problem(@StringRes text: Int?) {
    if (text != null) key(text) { Arrives { Text(stringResource(text), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Question(@StringRes title: Int?, @StringRes how: Int? = null, answers: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    if (title != null) Heading(title)
    if (how != null) Note(stringResource(how))
    FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { answers() }
}

/** One answer. [many] of them can be true. */
@Composable
private fun Choice(on: Boolean, name: String, modifier: Modifier = Modifier, many: Boolean = false, side: Dp = 18.dp, press: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    val ground by animateColorAsState(if (on) colours.primary else colours.surface, label = "ground")
    val ink by animateColorAsState(if (on) colours.onPrimary else colours.onSurface, label = "ink")
    val edge by animateColorAsState(if (on) colours.primary else colours.outlineVariant, label = "edge")
    val chosen = if (many) Modifier.toggleable(on, role = Role.Checkbox) { press() } else Modifier.selectable(on, role = Role.RadioButton, onClick = press)
    Surface(modifier.clip(PILL).then(chosen), PILL, ground, ink, border = BorderStroke(1.dp, edge)) {
        Box(Modifier.heightIn(min = 48.dp).padding(horizontal = side, vertical = 10.dp), Alignment.Center) { Text(name, textAlign = TextAlign.Center) }
    }
}

private val PILL = RoundedCornerShape(24.dp)

/** Always the same speeds at the same places. Pressing the chosen one takes it back. */
@Composable
private fun Speeds(now: Int?, choose: (Int?) -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    for (row in SPEEDS.chunked(5)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (each in row) Choice(now == each, "$each", Modifier.weight(1f), side = 4.dp) { choose(if (now == each) null else each) }
        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** A tick. */
@Composable
private fun Tick() {
    val ground = Status.OK.color()
    val ink = MaterialTheme.colorScheme.surface
    Canvas(Modifier.size(88.dp)) {
        drawCircle(ground, size.minDimension / 2)
        val line = Path().apply {
            moveTo(size.width * .29f, size.height * .52f)
            lineTo(size.width * .44f, size.height * .67f)
            lineTo(size.width * .73f, size.height * .36f)
        }
        drawPath(line, ink, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun Heading(@StringRes text: Int) = Text(stringResource(text), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** One of the photos, small, and the way to leave it out. */
@Composable
private fun Photo(jpeg: ByteArray, number: Int, remove: () -> Unit) {
    val picture = remember(jpeg) { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() } ?: return
    val name = stringResource(R.string.report_photo_remove, number)
    Box(Modifier.size(104.dp)) {
        Image(picture, null, Modifier.size(104.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
        Surface(remove, Modifier.align(Alignment.TopEnd).size(48.dp).padding(8.dp).semantics { contentDescription = name }, shape = CircleShape, color = Color.Black.copy(alpha = .65f), contentColor = Color.White) {
            Box(contentAlignment = Alignment.Center) { Text("×") }
        }
    }
}

/** Something fewer people need. */
@Composable
private fun More(@StringRes text: Int, adds: Boolean = true, press: () -> Unit) = TextButton(press, Modifier.heightIn(min = 48.dp)) {
    if (adds) Icon(painterResource(R.drawable.ic_add), null, Modifier.padding(end = 8.dp).size(18.dp))
    Text(stringResource(text))
}
