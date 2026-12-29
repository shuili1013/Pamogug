package tw.pamogug.manager.map

import androidx.compose.runtime.Composable
import tw.pamogug.manager.Graph
import tw.pamogug.manager.ui.Screen

/** Where the phone is and the enforcement points around it. A report begins here: [Graph.reports] begin, then open REPORT. */
@Composable
fun MapScreen(graph: Graph, open: (Screen) -> Unit) {
}
