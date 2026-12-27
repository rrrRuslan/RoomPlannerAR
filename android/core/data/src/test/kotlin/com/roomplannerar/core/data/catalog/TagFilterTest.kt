package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.network.ApiOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagFilterTest {
    private fun catalog(vararg models: String): Catalog =
        checkNotNull(
            CatalogParser(AssetUrlRule(ApiOrigin.of(HOST))).parse(
                defaultMenu.toByteArray(),
                modelsJson(*models).toByteArray(),
                defaultTags.toByteArray(),
            ),
        )

    private val sofas =
        catalog(
            modelJson(1, category = SOFAS, tags = listOf(TAG_KITCHEN, LEATHER, BLACK)),
            modelJson(2, category = SOFAS, tags = listOf(TAG_KITCHEN, LEATHER, BLACK)),
            modelJson(3, category = SOFAS, tags = listOf(WHITE)),
            modelJson(4, category = SOFAS, tags = listOf(GREY, LEATHER)),
            modelJson(5, category = SOFAS, tags = listOf(GREY, WOOD)),
        )
    private val types = sofas.tagTypes
    private val models = checkNotNull(sofas.openableCategory(SOFAS)).models

    private fun type(id: String) = types.single { it.id == id }

    private fun tag(id: String) = types.flatMap { it.tags }.single { it.id == id }

    private fun shown(applied: Set<String>) = filterModels(models, types, applied).map { it.id }

    @Test
    fun modelCatalog_tagFiltering_applyTwoTags() {
        val draft = CategoryFilter().open().toggle(tag(LEATHER)).toggle(tag(BLACK))
        assertEquals(2, draft.draftCount(models, types))
        assertEquals(5, shown(draft.applied).size) // the grid changes only after "Show (N)"
        val applied = draft.apply()
        assertEquals(listOf(uuid(1), uuid(2)), shown(applied.applied))
        assertEquals(listOf("Material", "Color"), appliedGroups(types, applied.applied).map { it.type.name })
    }

    @Test
    fun modelCatalog_tagFiltering_twoTagsOfTheSameType() {
        assertEquals(listOf(uuid(1), uuid(2), uuid(3)), shown(setOf(BLACK, WHITE)))
    }

    @Test
    fun modelCatalog_tagFiltering_noModelMatchesTheFilter() {
        val filter = CategoryFilter(applied = setOf(WOOD, BLACK))
        assertTrue(shown(filter.applied).isEmpty())
        assertEquals(2, appliedGroups(types, filter.applied).size)
        assertEquals(5, shown(filter.clearApplied().applied).size)
    }

    @Test
    fun modelCatalog_tagFiltering_closeTheFilterWithoutApplying() {
        val filter = CategoryFilter(applied = setOf(TAG_KITCHEN)).open().toggle(tag(WOOD)).dismiss()
        assertEquals(CategoryFilter(applied = setOf(TAG_KITCHEN)), filter)
    }

    @Test
    fun modelCatalog_tagFiltering_roomTagOfAnInactiveRoom() {
        assertTrue(tag(TAG_OFFICE).locked)
        val open = CategoryFilter().open()
        assertEquals(open, open.toggle(tag(TAG_OFFICE)))
        val all = open.toggleAll(type(ROOM_TYPE))
        assertEquals(setOf(TAG_KITCHEN, TAG_BEDROOM), all.draft)
        assertTrue(all.allSelected(type(ROOM_TYPE)))
        assertEquals(2, all.selectedCount(type(ROOM_TYPE)))
        assertEquals(emptySet<String>(), all.toggleAll(type(ROOM_TYPE)).draft)
    }

    @Test
    fun modelCatalog_tagFiltering_backOfTheTypePageDiscardsAndSaveKeeps() {
        val page = CategoryFilter(applied = setOf(TAG_KITCHEN)).open().openType().toggle(tag(BLACK))
        assertEquals(setOf(TAG_KITCHEN), page.discardType().draft)
        assertEquals(setOf(TAG_KITCHEN, BLACK), page.saveType().draft)
        assertEquals(emptySet<String>(), page.saveType().clearDraft().draft)
    }

    @Test
    fun modelCatalog_appliedTagsAreShownAboveTheModelGrid_removeATagGroup() {
        val filter = CategoryFilter(applied = setOf(BLACK, WHITE, LEATHER)).removeGroup(type(COLOR_TYPE))
        assertEquals(setOf(LEATHER), filter.applied)
        assertEquals(3, shown(filter.applied).size)
    }

    @Test
    fun modelCatalog_appliedTagsAreShownAboveTheModelGrid_filterResetsWhenTheCategoryIsReopened() {
        val kitchen = sofas.rooms.single { it.id == KITCHEN }
        val changed =
            CategoryFilter
                .forRoom(kitchen, types)
                .open()
                .toggle(tag(LEATHER))
                .apply()
        assertEquals(setOf(TAG_KITCHEN, LEATHER), changed.applied)
        assertEquals(setOf(TAG_KITCHEN), CategoryFilter.forRoom(kitchen, types).applied)
    }

    @Test
    fun modelCatalog_categoryModelList_openACategoryFromARoom() {
        val kitchen = sofas.rooms.single { it.id == KITCHEN }
        val filter = CategoryFilter.forRoom(kitchen, types)
        assertEquals(listOf(uuid(1), uuid(2)), shown(filter.applied))
        assertEquals(
            "kitchen",
            appliedGroups(types, filter.applied)
                .single()
                .tags
                .single()
                .name,
        )
        assertFalse(CategoryFilter.forRoom(kitchen.copy(tagId = uuid(99)), types).applied.isNotEmpty())
    }

    @Test
    fun modelCatalog_catalogContentComesFromLaunchData_goneTagsLeaveTheFilterAfterARefresh() {
        val filter = CategoryFilter(applied = setOf(BLACK, uuid(99)), draft = setOf(TAG_OFFICE, WOOD))
        val kept = filter.reconcile(types)
        assertEquals(setOf(BLACK), kept.applied)
        assertEquals(setOf(WOOD), kept.draft)
    }

    @Test
    fun modelCatalog_categoryModelList_roomTagIsAppliedWhenTagsArriveLater() {
        val kitchen = sofas.rooms.single { it.id == KITCHEN }
        val early = CategoryFilter.forRoom(kitchen, emptyList()).reconcile(emptyList())
        assertEquals(5, filterModels(models, emptyList(), early.applied).size)
        val later = early.reconcile(types)
        assertEquals(setOf(TAG_KITCHEN), later.applied)
        assertEquals(listOf(uuid(1), uuid(2)), shown(later.applied))
    }
}
