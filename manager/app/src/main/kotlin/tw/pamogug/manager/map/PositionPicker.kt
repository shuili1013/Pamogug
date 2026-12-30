package tw.pamogug.manager.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.atan2
import kotlin.math.roundToInt
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import tw.pamogug.manager.points.MapPoint
import tw.pamogug.manager.report.Fix

/**
 * A map whose middle is the place meant: moving the map moves it. Shows [point] where the data has it and the phone at [fix],
 * and goes to [jump] when that is set. [onMoved] is told the new place and whether the user moved it by hand.
 *
 * With [onDrawn] the map stands still and a finger draws on it which way the traffic goes instead. [to] are the ways to show.
 */
@Composable
fun PositionPicker(
    lat: Double, lng: Double, point: MapPoint?, fix: Fix?, jump: Fix?, modifier: Modifier = Modifier,
    to: List<Int> = emptyList(), onDrawn: ((Int) -> Unit)? = null, onMoved: (lat: Double, lng: Double, byHand: Boolean) -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val density = LocalDensity.current.density
    val chinese = LocalContext.current.resources.configuration.locales[0].language == "zh"
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var drawn by remember { mutableStateOf<PointsMap?>(null) }
    val view = rememberMapView(CameraPosition.Builder().target(LatLng(lat, lng)).zoom(17.5).build()) { map = it }
    val moved by rememberUpdatedState(onMoved)
    LaunchedEffect(map, dark) {
        val ready = map ?: return@LaunchedEffect
        drawn = null
        ready.setStyle(Style.Builder().fromUri(PointsMap.base(dark))) { drawn = PointsMap(ready, it, density, dark, chinese) }
    }
    DisposableEffect(map) {
        val ready = map ?: return@DisposableEffect onDispose {}
        var byHand = false
        val begun = MapLibreMap.OnCameraMoveStartedListener { byHand = it == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE }
        val still = MapLibreMap.OnCameraIdleListener { ready.cameraPosition.target?.let { moved(it.latitude, it.longitude, byHand) } }
        ready.addOnCameraMoveStartedListener(begun)
        ready.addOnCameraIdleListener(still)
        // The page around it scrolls, but not while the map is being moved.
        view.setOnTouchListener { touched, _ -> touched.parent.requestDisallowInterceptTouchEvent(true); false }
        onDispose {
            ready.removeOnCameraMoveStartedListener(begun)
            ready.removeOnCameraIdleListener(still)
        }
    }
    LaunchedEffect(drawn, point) { drawn?.show(listOfNotNull(point)) }
    LaunchedEffect(drawn, fix) { drawn?.locate(fix) }
    LaunchedEffect(jump) { jump?.let { map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.lat, it.lng), 18.0)) } }

    Box(modifier.clip(RoundedCornerShape(16.dp)), Alignment.Center) {
        AndroidView({ view }, Modifier.fillMaxSize())
        if (onDrawn != null) Drawing(to, onDrawn)
        Canvas(Modifier.size(44.dp)) {
            for ((colour, width) in listOf(Color.White to 6.dp, Color(0xFFC5221F) to 3.dp)) {
                drawLine(colour, Offset(0f, center.y), Offset(size.width, center.y), width.toPx())
                drawLine(colour, Offset(center.x, 0f), Offset(center.x, size.height), width.toPx())
            }
        }
        Credit(Modifier.align(Alignment.BottomStart))
    }
}

private val INK = Color(0xFFD45E00)

@Composable
private fun Drawing(to: List<Int>, onDrawn: (Int) -> Unit) {
    var stroke by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
    val drawn by rememberUpdatedState(onDrawn)
    // An arrow comes out of its place when it is there for the first time.
    val grown = to.associateWith { way -> key(way) { remember { Animatable(0.3f) }.also { LaunchedEffect(Unit) { it.animateTo(1f, spring(0.55f, 420f)) } } } }
    Canvas(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.08f)).pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { stroke = it to it },
                onDragCancel = { stroke = null },
                onDragEnd = {
                    val line = stroke?.let { it.second - it.first }
                    stroke = null
                    // Shorter it was a tap.
                    if (line != null && line.getDistance() > 28.dp.toPx()) drawn(bearing(line.x, line.y))
                },
            ) { change, _ ->
                change.consume()
                stroke = stroke?.copy(second = change.position)
            }
        },
    ) {
        val line = stroke
        if (line != null) arrow(line.first, bearing((line.second - line.first).x, (line.second - line.first).y), 0f, maxOf(20.dp.toPx(), (line.second - line.first).getDistance()))
        else for ((way, part) in grown) arrow(center, way, 26.dp.toPx(), 26.dp.toPx() + 78.dp.toPx() * part.value)
    }
}

private fun DrawScope.arrow(at: Offset, degrees: Int, from: Float, length: Float) = translate(at.x, at.y) {
    rotate(degrees.toFloat(), Offset.Zero) {
        val head = 15.dp.toPx()
        val path = Path().apply {
            moveTo(0f, -from)
            lineTo(0f, -length)
            moveTo(-head, head - length)
            lineTo(0f, -length)
            lineTo(head, head - length)
        }
        for ((colour, width) in listOf(Color.White to 12.dp, INK to 7.dp)) drawPath(path, colour, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Which way a line goes on a map with north above, 0 is north. */
internal fun bearing(right: Float, down: Float) = Math.floorMod(Math.toDegrees(atan2(right, -down).toDouble()).roundToInt(), 360)
