package tw.pamogug.manager.report

import android.content.Context

/** The reports on this phone: the one being written, and those written before. */
class ReportDesk(private val context: Context) {
    /** Starts a report, or goes on with the draft about the same point. The screen REPORT then shows it. */
    fun begin(start: ReportStart) {
    }
}
