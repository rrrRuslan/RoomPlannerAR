package com.roomplannerar.core.data

import com.roomplannerar.core.data.gallery.DateGroup
import com.roomplannerar.core.data.gallery.groupByDate
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId

class DateGroupsTest {
    private val kyiv = ZoneId.of("Europe/Kyiv")

    private fun at(
        local: String,
        zone: ZoneId = kyiv,
    ) = LocalDateTime.parse(local).atZone(zone).toInstant()

    private fun item(
        id: String,
        saved: String,
        zone: ZoneId = kyiv,
    ) = GalleryItem(id, GalleryItemKind.Design, id, at(saved, zone))

    private fun groups(
        now: String,
        vararg items: GalleryItem,
        zone: ZoneId = kyiv,
    ) = groupByDate(items.toList(), Clock.fixed(at(now, zone), zone))
        .map { section -> section.group to section.items.map { it.id } }

    @Test
    fun gallery_groupingByDate_threeGroups() {
        assertEquals(
            listOf(
                DateGroup.Previous7Days to listOf("dec"),
                DateGroup.Previous30Days to listOf("nov"),
                DateGroup.Older to listOf("mar"),
            ),
            groups(
                "2026-12-14T12:00",
                item("mar", "2026-03-01T12:00"),
                item("dec", "2026-12-10T12:00"),
                item("nov", "2026-11-20T12:00"),
            ),
        )
    }

    @Test
    fun gallery_groupingByDate_boundariesAreCalendarDays() {
        assertEquals(
            listOf(
                DateGroup.Previous7Days to listOf("d7"),
                DateGroup.Previous30Days to listOf("d8", "d30"),
                DateGroup.Older to listOf("d31"),
            ),
            groups(
                "2026-12-31T00:10",
                item("d7", "2026-12-24T00:00"),
                item("d8", "2026-12-23T23:59"),
                item("d30", "2026-12-01T00:00"),
                item("d31", "2026-11-30T23:59"),
            ),
        )
    }

    @Test
    fun gallery_groupingByDate_sameMinute() {
        assertEquals(
            listOf(DateGroup.Previous7Days to listOf("later", "earlier")),
            groups(
                "2026-12-14T16:00",
                item("earlier", "2026-12-14T15:05:10"),
                item("later", "2026-12-14T15:05:40"),
            ),
        )
    }

    @Test
    fun gallery_groupingByDate_dateInTheFuture() {
        assertEquals(
            listOf(DateGroup.Previous7Days to listOf("future", "today")),
            groups("2026-12-14T12:00", item("today", "2026-12-14T11:00"), item("future", "2027-03-01T12:00")),
        )
    }

    @Test
    fun gallery_groupingByDate_ageFollowsTheTimeZoneOfTheDevice() {
        // 23:30 UTC on 6 December is already 7 December in Kyiv.
        val saved = item("a", "2026-12-06T23:30", ZoneId.of("UTC"))
        val now = at("2026-12-14T12:00", ZoneId.of("UTC"))

        fun group(zone: ZoneId) = groupByDate(listOf(saved), Clock.fixed(now, zone)).single().group

        assertEquals(DateGroup.Previous30Days, group(ZoneId.of("UTC")))
        assertEquals(DateGroup.Previous7Days, group(kyiv))
    }

    @Test
    fun gallery_groupingByDate_daylightSavingChangeDoesNotShiftDays() {
        // Kyiv moves the clock on 29 March and 25 October 2026: the week is one hour shorter or longer.
        listOf("2026-04-01" to "2026-03-25", "2026-10-28" to "2026-10-21").forEach { (today, week) ->
            assertEquals(
                listOf(DateGroup.Previous7Days to listOf("d7")),
                groups("${today}T00:30", item("d7", "${week}T00:00")),
            )
            assertEquals(
                listOf(DateGroup.Previous7Days to listOf("d7")),
                groups("${today}T23:30", item("d7", "${week}T23:59")),
            )
        }
    }
}
