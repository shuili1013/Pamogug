package tw.pamogug.manager.report

import tw.pamogug.manager.points.MapPoint

enum class ReportType(val word: String) {
    OK("ok"), POSITION("position"), LIMIT("limit"), DIRECTION("direction"), KIND("kind"), GONE("gone"), MISSING("missing")
}

/** What somebody saw at the roadside, as it is sent. Never who, and only the day. */
data class Report(
    /** A UUID made on the phone. The same when it is sent again. */
    val id: String,
    /** Null for one that is missing. */
    val point: String?,
    val type: ReportType,
    val lat: Double,
    val lng: Double,
    /** Metres, as the phone said, or null if the place was set by hand. */
    val accuracy: Int?,
    val atPole: Boolean,
    val to: List<Int>,
    val limit: Int?,
    val limitSlow: Int?,
    val lane: String?,
    val items: List<String>,
    /** The day in Taiwan, "2026-12-28". */
    val seen: String,
    val note: String,
    /** When the points that the phone had were made. */
    val data: String,
    val app: String,
)

/** Where the phone is. */
data class Fix(val lat: Double, val lng: Double, val accuracy: Int)

/** What a report begins with: a [point], or a place where one is missing. */
data class ReportStart(val point: MapPoint?, val lat: Double, val lng: Double, val fix: Fix?)
