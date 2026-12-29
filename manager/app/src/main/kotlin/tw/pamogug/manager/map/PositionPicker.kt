package tw.pamogug.manager.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import tw.pamogug.manager.points.MapPoint
import tw.pamogug.manager.report.Fix

/**
 * A map whose middle is the place meant: moving the map moves it. Shows [point] where the data has it and the phone at [fix].
 * [onMoved] is called when the user has moved it, not for the place it begins with. [to] draws which way the traffic goes.
 */
@Composable
fun PositionPicker(
    lat: Double, lng: Double, point: MapPoint?, fix: Fix?, to: List<Int>, modifier: Modifier = Modifier, onMoved: (lat: Double, lng: Double) -> Unit,
) {
}
