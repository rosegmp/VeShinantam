package app.veshinantam.shared

// The official daily review uses the same next learning day as the first one-day interval.
// Keep the interval in the calculation so subsequent intervals still start on the right day.
fun String?.reviewInterval(): String? = if (this == "oraysa:daily") "day:1" else this

data class OraysaReviewKey(
    val scheduleId: String,
    val learningDate: String,
    val dueDate: String,
    val english: String,
    val hebrew: String,
)

/** Match only the two overlapping types from older catalog refreshes, regardless of row order. */
fun <T : Any> findOraysaReviewPairs(
    reviews: List<T>,
    identity: (T) -> String?,
    key: (T) -> OraysaReviewKey,
): List<Pair<T, T>> {
    val official = reviews.asSequence().filter { identity(it) == "oraysa:daily" }.associateBy(key)
    if (official.isEmpty()) return emptyList()
    return reviews.mapNotNull { interval ->
        if (identity(interval) != "day:1") return@mapNotNull null
        official[key(interval)]?.let { it to interval }
    }
}
