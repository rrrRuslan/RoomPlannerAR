package com.roomplannerar.core.data.gallery

import com.roomplannerar.core.data.model.GalleryItem
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Date groups of the gallery, from the newest (`gallery`, "Grouping by date"). */
enum class DateGroup { Previous7Days, Previous30Days, Older }

data class GallerySection(
    val group: DateGroup,
    val items: List<GalleryItem>,
)

private const val WEEK_DAYS = 7L
private const val MONTH_DAYS = 30L

/**
 * Groups by age in calendar days in the time zone of [clock]; items are ordered by the full moment of saving,
 * newest first. A date in the future belongs to the newest group. Empty groups are not returned.
 */
fun groupByDate(
    items: List<GalleryItem>,
    clock: Clock,
): List<GallerySection> {
    val today = LocalDate.now(clock)
    return items
        .sortedByDescending { it.savedAt }
        .groupBy { item ->
            val age = ChronoUnit.DAYS.between(item.savedAt.atZone(clock.zone).toLocalDate(), today)
            when {
                age <= WEEK_DAYS -> DateGroup.Previous7Days
                age <= MONTH_DAYS -> DateGroup.Previous30Days
                else -> DateGroup.Older
            }
        }.map { (group, grouped) -> GallerySection(group, grouped) }
}
