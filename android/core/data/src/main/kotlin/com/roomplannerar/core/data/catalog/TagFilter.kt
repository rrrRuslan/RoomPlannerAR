package com.roomplannerar.core.data.catalog

/** Tags of one type that are applied: one chip above the grid. */
data class TagGroup(
    val type: CatalogTagType,
    val tags: List<CatalogTag>,
)

/**
 * A model is shown when, for every type that has something selected, it has at least one of the selected tags.
 * Selected ids that are not shown tags of [types] are ignored.
 */
fun filterModels(
    models: List<CatalogModel>,
    types: List<CatalogTagType>,
    selected: Set<String>,
): List<CatalogModel> {
    val groups = appliedGroups(types, selected).map { group -> group.tags.map { it.id } }
    return models.filter { model -> groups.all { group -> group.any { it in model.tagIds } } }
}

/** Selected tags grouped by type, in the data order. */
fun appliedGroups(
    types: List<CatalogTagType>,
    selected: Set<String>,
): List<TagGroup> =
    types.mapNotNull { type ->
        val tags = type.tags.filter { it.id in selected }
        if (tags.isEmpty()) null else TagGroup(type, tags)
    }

private val CatalogTagType.selectable: List<String> get() = tags.filterNot { it.locked }.map { it.id }

/**
 * The filter of one open category. A screen creates it with [forRoom] each time the category is opened and keeps it
 * (and restores it after the process was killed) while the category stays open. [draft] exists while the sheet is
 * open: the grid and the chips follow [applied] only.
 */
@Suppress("TooManyFunctions") // one small step per control of the sheet and the chips
data class CategoryFilter(
    val applied: Set<String> = emptySet(),
    val draft: Set<String>? = null,
    /** The draft as it was when the type page was opened; "Back" of that page returns to it. */
    val draftBeforeType: Set<String>? = null,
) {
    fun open(): CategoryFilter = CategoryFilter(applied, draft = applied)

    /** Closing without "Show (N)". */
    fun dismiss(): CategoryFilter = CategoryFilter(applied)

    /** "Show (N)". */
    fun apply(): CategoryFilter = CategoryFilter(draft ?: applied)

    fun openType(): CategoryFilter = copy(draftBeforeType = draft)

    /** "Save" of the type page. */
    fun saveType(): CategoryFilter = copy(draftBeforeType = null)

    /** "Back" of the type page. */
    fun discardType(): CategoryFilter = copy(draft = draftBeforeType ?: draft, draftBeforeType = null)

    @Suppress("ReturnCount")
    fun toggle(tag: CatalogTag): CategoryFilter {
        val current = draft ?: return this
        if (tag.locked) return this
        return copy(draft = if (tag.id in current) current - tag.id else current + tag.id)
    }

    fun allSelected(type: CatalogTagType): Boolean {
        val all = type.selectable
        return all.isNotEmpty() && draft.orEmpty().containsAll(all)
    }

    /** "Select all": selects every available tag of the type, or removes all of them when all are selected. */
    fun toggleAll(type: CatalogTagType): CategoryFilter {
        val current = draft ?: return this
        return copy(draft = if (allSelected(type)) current - type.selectable.toSet() else current + type.selectable)
    }

    fun selectedCount(type: CatalogTagType): Int = type.tags.count { it.id in draft.orEmpty() }

    /** "Clear All" of the sheet: the room tag too. */
    fun clearDraft(): CategoryFilter = copy(draft = draft?.let { emptySet() })

    /** The "×" of a chip. */
    fun removeGroup(type: CatalogTagType): CategoryFilter = copy(applied = applied - type.tags.map { it.id }.toSet())

    /** "Clear All" of the empty filtered grid. */
    fun clearApplied(): CategoryFilter = copy(applied = emptySet())

    /** The number for "Show (N)". */
    fun draftCount(
        models: List<CatalogModel>,
        types: List<CatalogTagType>,
    ): Int = filterModels(models, types, draft ?: applied).size

    /**
     * After new catalog data: tags that are gone (or became locked) leave the filter, the rest stays. Without any
     * types (`tags` not loaded yet) nothing is judged, so the tag of the room is applied once they appear.
     */
    fun reconcile(types: List<CatalogTagType>): CategoryFilter {
        if (types.isEmpty()) return this
        val existing = types.flatMapTo(HashSet()) { it.selectable }

        fun Set<String>.kept() = filterTo(LinkedHashSet()) { it in existing }
        return CategoryFilter(applied.kept(), draft?.kept(), draftBeforeType?.kept())
    }

    companion object {
        /**
         * A category opened from [room] starts with the tag of the room, when that tag is shown. While there are no
         * types the tag is remembered: it filters nothing until they arrive.
         */
        fun forRoom(
            room: CatalogRoom?,
            types: List<CatalogTagType>,
        ): CategoryFilter {
            val tag = room?.tagId?.takeIf { id -> types.isEmpty() || types.any { type -> id in type.selectable } }
            return CategoryFilter(applied = setOfNotNull(tag))
        }
    }
}
