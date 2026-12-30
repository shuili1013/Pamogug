package tw.pamogug.manager.map

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import tw.pamogug.manager.Graph
import tw.pamogug.manager.R
import tw.pamogug.manager.points.MapPoint
import tw.pamogug.manager.report.Fix
import tw.pamogug.manager.report.ReportStart
import tw.pamogug.manager.ui.Note
import tw.pamogug.manager.ui.Screen
import tw.pamogug.manager.ui.bottomInset
import tw.pamogug.manager.ui.openAppInfo
import tw.pamogug.manager.ui.openPage
import tw.pamogug.manager.ui.toast

private val KINDS = listOf(
    Triple("speed", R.string.map_speed, PointsMap.SPEED),
    Triple("enforcement", R.string.map_enforcement, PointsMap.ENFORCEMENT),
    Triple("zone", R.string.map_zone, PointsMap.ZONE),
)

/** Where the phone is and the enforcement points around it. */
@Composable
fun MapScreen(graph: Graph, open: (Screen) -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val dark = isSystemInDarkTheme()
    val density = LocalDensity.current.density
    val chinese = context.resources.configuration.locales[0].language == "zh"
    var kinds by rememberSaveable { mutableStateOf(KINDS.map { it.first }) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    // Where it was looked at last, to be there again after the phone was turned.
    var camera by rememberSaveable { mutableStateOf<CameraPosition?>(null) }
    var follow by rememberSaveable { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    val points by produceState(emptyList<MapPoint>()) {
        value = withContext(Dispatchers.IO) { graph.points.held()?.points().orEmpty() + graph.points.community?.points().orEmpty() }
    }
    val point = points.find { it.id == chosen && it.kind in kinds }

    val where = remember { Whereabouts(context.applicationContext) }
    var allowed by remember { mutableStateOf(where.allowed) }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        allowed = where.allowed
        // Android no longer asks after the second refusal.
        if (!allowed && activity?.shouldShowRequestPermissionRationale(Whereabouts.PERMISSIONS[0]) == false) context.openAppInfo(context.packageName)
    }
    LifecycleResumeEffect(allowed) {
        allowed = where.allowed
        where.start()
        onPauseOrDispose { where.stop() }
    }

    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var drawn by remember { mutableStateOf<PointsMap?>(null) }
    val view = rememberMapView(camera) { map = it }
    LaunchedEffect(map, dark) {
        val ready = map ?: return@LaunchedEffect
        drawn = null
        ready.setStyle(Style.Builder().fromUri(PointsMap.base(dark))) {
            failed = false
            drawn = PointsMap(ready, it, density, dark, chinese)
        }
    }
    val tapped by rememberUpdatedState { at: LatLng -> chosen = drawn?.tapped(at) }
    DisposableEffect(map) {
        val ready = map ?: return@DisposableEffect onDispose {}
        val click = MapLibreMap.OnMapClickListener { tapped(it); true }
        val moved = MapLibreMap.OnCameraMoveStartedListener { if (it == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) follow = false }
        val still = MapLibreMap.OnCameraIdleListener { camera = ready.cameraPosition }
        val lost = MapView.OnDidFailLoadingMapListener { failed = true }
        ready.addOnMapClickListener(click)
        ready.addOnCameraMoveStartedListener(moved)
        ready.addOnCameraIdleListener(still)
        view.addOnDidFailLoadingMapListener(lost)
        onDispose {
            ready.removeOnMapClickListener(click)
            ready.removeOnCameraMoveStartedListener(moved)
            ready.removeOnCameraIdleListener(still)
            view.removeOnDidFailLoadingMapListener(lost)
        }
    }
    LaunchedEffect(drawn, points, kinds) { drawn?.show(points.filter { it.kind in kinds }) }
    LaunchedEffect(drawn, point) { drawn?.choose(point) }
    LaunchedEffect(drawn, where.fix) {
        val fix = where.fix
        drawn?.locate(fix)
        val ready = map
        if (drawn != null && ready != null && fix != null && follow)
            ready.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(fix.lat, fix.lng), maxOf(ready.cameraPosition.zoom, 15.0)))
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView({ view }, Modifier.fillMaxSize())
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) {
            for ((kind, name, colour) in KINDS) FilterChip(
                kind in kinds, { kinds = if (kind in kinds) kinds - kind else kinds + kind }, { Text(stringResource(name)) },
                leadingIcon = { Box(Modifier.size(12.dp).clip(CircleShape)) { Surface(Modifier.fillMaxSize(), color = Color(colour)) {} } },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface, selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
            )
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.End, Alignment.CenterVertically) {
                AnimatedVisibility(graph.reports.open && point == null, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) { ExtendedFloatingActionButton({
                    val middle = map?.cameraPosition
                    val target = middle?.target
                    // From further away nobody can say where a pole stands.
                    if (target == null || middle.zoom < 14) context.toast(R.string.report_zoom_in)
                    else {
                        graph.reports.start = ReportStart(null, target.latitude, target.longitude, graph.points.held()?.made)
                        open(Screen.REPORT)
                    }
                }) {
                    Icon(painterResource(R.drawable.ic_add), null, Modifier.padding(end = 10.dp))
                    Text(stringResource(R.string.report_missing))
                } }
                Spacer(Modifier.width(12.dp))
                SmallFloatingActionButton({
                    when {
                        !allowed -> ask.launch(Whereabouts.PERMISSIONS)
                        !where.on -> context.toast(R.string.map_location_off)
                        else -> {
                            follow = true
                            val fix = where.fix
                            if (fix == null) context.toast(R.string.map_locating)
                            else map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(fix.lat, fix.lng), 16.0))
                        }
                    }
                }) { Icon(painterResource(R.drawable.ic_locate), stringResource(R.string.map_locate)) }
            }
            Credit()
            AnimatedVisibility(point != null, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                // Still there while it goes away.
                val last = remember { mutableStateOf(point) }
                if (point != null) last.value = point
                // From one point to the next the card stays and what it says changes.
                AnimatedContent(last.value, transitionSpec = { fadeIn(tween(200, 60)) togetherWith fadeOut(tween(90)) }, contentKey = { it?.id }, label = "card") { shown -> if (shown != null) {
                    val report = {
                        val made = (if (shown.layer == "community") graph.points.community else graph.points.held())?.made
                        graph.reports.start = ReportStart(shown, shown.lat, shown.lng, made)
                        open(Screen.REPORT)
                    }
                    PointCard(shown, where.fix, report.takeIf { graph.reports.open }) { chosen = null }
                } }
            }
            if (point == null) Box(Modifier.padding(bottom = bottomInset()))
        }
        if (failed) Surface(Modifier.align(Alignment.Center).padding(24.dp), RoundedCornerShape(16.dp), MaterialTheme.colorScheme.surfaceContainer) {
            Text(stringResource(R.string.map_failed), Modifier.padding(16.dp))
        } else if (drawn == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
}

@Composable
private fun PointCard(point: MapPoint, fix: Fix?, report: (() -> Unit)?, close: () -> Unit) = Box(Modifier.fillMaxWidth(), Alignment.Center) {
    Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth(), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
        Row(Modifier.padding(start = 20.dp, top = 8.dp, end = 8.dp, bottom = 20.dp + bottomInset())) {
            Column(Modifier.weight(1f).padding(top = 12.dp), Arrangement.spacedBy(6.dp)) {
                Text(point.title(), style = MaterialTheme.typography.titleMedium)
                Note(point.address)
                Text(listOfNotNull(point.limits(), point.laneOnly()).joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
                Text(
                    listOfNotNull(point.heading(), fix?.let { away(metres(it.lat, it.lng, point.lat, point.lng)) }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Note(point.sources())
                if (point.status == "maybe_removed") Note(stringResource(R.string.point_maybe_removed))
                if (report != null) FilledTonalButton(report, Modifier.padding(top = 6.dp)) { Text(stringResource(R.string.report_this)) }
            }
            IconButton(close) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close)) }
        }
    }
}

internal val ITEMS = mapOf(
    "speed" to R.string.item_speed, "average" to R.string.item_average, "red" to R.string.item_red, "pedestrian" to R.string.item_pedestrian,
    "wrongway" to R.string.item_wrongway, "lane" to R.string.item_lane, "turn" to R.string.item_turn, "ban" to R.string.item_ban,
    "box" to R.string.item_box, "sidewalk" to R.string.item_sidewalk, "belt" to R.string.item_belt, "junction" to R.string.item_junction,
)

@Composable
internal fun MapPoint.title(): String {
    val name = stringResource(KINDS.first { it.first == kind }.second)
    if (kind != "enforcement") return name
    val what = items.mapNotNull { ITEMS[it] }.map { stringResource(it) }
    return if (what.isEmpty()) name else name + " " + what.joinToString(stringResource(R.string.point_join))
}

@Composable
internal fun MapPoint.limits() = when {
    limit == null -> stringResource(R.string.point_limit_unknown)
    limitSlow != null -> stringResource(R.string.point_limit_slow, limit, limitSlow)
    else -> stringResource(R.string.point_limit, limit)
}

@Composable
internal fun MapPoint.laneOnly() = when (lane) {
    "fast" -> stringResource(R.string.point_lane_fast)
    "slow" -> stringResource(R.string.point_lane_slow)
    else -> null
}

@Composable
internal fun MapPoint.heading() = when {
    bothWays || to.size > 1 -> stringResource(R.string.point_both)
    to.isEmpty() -> stringResource(R.string.point_to_unknown)
    else -> stringResource(R.string.point_to, stringArrayResource(R.array.headings)[wind(to[0])])
}

@Composable
private fun MapPoint.sources(): String {
    val from = listOfNotNull(
        R.string.point_npa.takeIf { national }, R.string.point_county.takeIf { county }, R.string.point_community.takeIf { layer == "community" },
        R.string.point_corrected.takeIf { reported && layer != "community" },
    )
    return stringResource(R.string.point_source, from.map { stringResource(it) }.joinToString(stringResource(R.string.point_join)))
}

@Composable
private fun away(metres: Double) =
    if (metres < 1000) stringResource(R.string.point_away_m, metres.toInt()) else stringResource(R.string.point_away_km, metres / 1000)

/** A map that lives as long as the screen. */
@Composable
internal fun rememberMapView(camera: CameraPosition?, ready: (MapLibreMap) -> Unit): MapView {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = remember {
        MapLibre.getInstance(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .camera(camera ?: CameraPosition.Builder().target(LatLng(23.7, 120.9)).zoom(6.4).build())
            // Moves with the screen it is on when that slides in.
            .textureMode(true)
            .logoEnabled(false).attributionEnabled(false).rotateGesturesEnabled(false).tiltGesturesEnabled(false).compassEnabled(false)
            .minZoomPreference(5.5).maxZoomPreference(19.0)
        MapView(context, options).apply {
            onCreate(null)
            getMapAsync(ready)
        }
    }
    DisposableEffect(lifecycle) {
        var state = Lifecycle.State.CREATED
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> return@LifecycleEventObserver
            }
            state = event.targetState
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (state == Lifecycle.State.RESUMED) view.onPause()
            if (state >= Lifecycle.State.STARTED) view.onStop()
            view.onDestroy()
        }
    }
    return view
}

/** Whom the base map comes from, which has to be on every map. */
@Composable
internal fun Credit(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Text(
        stringResource(R.string.map_credit),
        modifier.padding(8.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
            .clickable { context.openPage("https://www.openstreetmap.org/copyright") }.padding(horizontal = 6.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
