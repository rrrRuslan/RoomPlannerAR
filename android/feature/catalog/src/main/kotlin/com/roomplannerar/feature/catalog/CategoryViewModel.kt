package com.roomplannerar.feature.catalog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.roomplannerar.core.data.catalog.Catalog
import com.roomplannerar.core.data.catalog.CatalogCategory
import com.roomplannerar.core.data.catalog.CatalogImages
import com.roomplannerar.core.data.catalog.CatalogModel
import com.roomplannerar.core.data.catalog.CatalogRepository
import com.roomplannerar.core.data.catalog.CatalogState
import com.roomplannerar.core.data.catalog.CatalogTagType
import com.roomplannerar.core.data.catalog.CategoryFilter
import com.roomplannerar.core.data.catalog.ModelCardState
import com.roomplannerar.core.data.catalog.ModelDownloads
import com.roomplannerar.core.data.catalog.ModelInsertionTarget
import com.roomplannerar.core.data.catalog.SelectResult
import com.roomplannerar.core.data.catalog.Surface
import com.roomplannerar.core.data.catalog.appliedGroups
import com.roomplannerar.core.data.catalog.filterModels
import com.roomplannerar.core.data.connectivity.ManualRetryDecision
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The arguments of the destination; the applied filter is kept beside them for a killed process. */
internal const val CATEGORY_ID_KEY = "categoryId"
internal const val ROOM_ID_KEY = "roomId"
internal const val SURFACE_KEY = "surface"
internal const val HOLDS_ITEMS_KEY = "holdsItems"
internal const val STANDS_ON_ANOTHER_KEY = "standsOnAnother"
private const val APPLIED_KEY = "category.applied"

@HiltViewModel
@Suppress("TooManyFunctions") // one small step per action
class CategoryViewModel
    @Inject
    constructor(
        private val savedState: SavedStateHandle,
        private val repository: CatalogRepository,
        downloads: ModelDownloads,
        val images: CatalogImages,
    ) : ViewModel() {
        private val categoryId: String = checkNotNull(savedState[CATEGORY_ID_KEY])
        private val roomId: String? = savedState[ROOM_ID_KEY]

        /** Set when a placed model is replaced. */
        private val surface: Surface? = savedState.get<String>(SURFACE_KEY)?.let(Surface::valueOf)
        private val holdsItems = savedState[HOLDS_ITEMS_KEY] ?: false
        private val standsOnAnother = savedState[STANDS_ON_ANOTHER_KEY] ?: false

        private val list = downloads.openList(categoryId)

        /** The list is closed: the screen keeps showing what it showed while it goes away. */
        @Volatile
        private var left = false

        /**
         * Null until the category is shown for the first time. Only the applied tags survive a killed process: an
         * open sheet is closed by it, as if without "Show (N)".
         */
        private val filter =
            MutableStateFlow(savedState.get<ArrayList<String>>(APPLIED_KEY)?.let { CategoryFilter(it.toSet()) })
        private val openType = MutableStateFlow<String?>(null)
        private val stillOffline = MutableStateFlow(false)

        /** What the actions work on: the models that may be chosen here and the tag types. */
        private var models: List<CatalogModel> = emptyList()
        private var types: List<CatalogTagType> = emptyList()
        private val shownModels = MutableStateFlow<List<CatalogModel>>(emptyList())

        private val own = Channel<CategoryMessage>(Channel.BUFFERED)

        val uiState: StateFlow<CategoryUiState> =
            combine(repository.state, filter, openType, stillOffline, ::toUiState)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CategoryUiState.Starting)

        /** Apart from [uiState], so that the progress of one download changes one card only. */
        @OptIn(ExperimentalCoroutinesApi::class)
        val cards: StateFlow<ImmutableMap<String, ModelCardState>> =
            shownModels
                .flatMapLatest { list.cards(it) }
                .takeWhile { !left }
                .map { it.toImmutableMap() }
                .distinctUntilChanged()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), persistentMapOf())

        /** The failures already said. */
        private var failed: Set<String> = emptySet()

        /** Each failed download once, whether its card is on screen or not. */
        private val newFailures: Flow<CategoryMessage> =
            cards.transform { states ->
                val now = states.filterValues { it is ModelCardState.Failed }.keys.toSet()
                val new = now - failed
                failed = now
                if (new.isEmpty()) return@transform
                models.filter { it.id in new }.forEach { emit(CategoryMessage.DownloadFailed(it.name)) }
            }

        /** Every message once; collected only while the screen is shown. */
        val messages: Flow<CategoryMessage> =
            merge(own.receiveAsFlow(), list.events.map { CategoryMessage.NoSpace }, newFailures)

        fun onAction(action: CategoryAction) {
            when (action) {
                is CategoryAction.SelectModel -> select(action.modelId)
                CategoryAction.Retry -> retry()
                CategoryAction.Back -> leave()
                else -> onFilterAction(action)
            }
        }

        /** Waits for the chosen model and gives it to [target] once. Collect it on the main thread. */
        suspend fun insertWhenReady(target: ModelInsertionTarget) = list.insertWhenReady(target)

        /** The category is left: nothing is inserted any more, the downloads go on. */
        fun leave() {
            left = true
            list.close()
        }

        /** Only a fallback: [leave] is called by every way out of the screen. */
        override fun onCleared() = leave()

        private fun select(modelId: String) {
            val model = models.firstOrNull { it.id == modelId } ?: return
            viewModelScope.launch {
                if (list.select(model) == SelectResult.Offline) own.send(CategoryMessage.OfflineDownload)
            }
        }

        private fun retry() {
            viewModelScope.launch {
                if (repository.retry() == ManualRetryDecision.StillOffline) stillOffline.value = true
            }
        }

        @Suppress("CyclomaticComplexMethod", "ReturnCount") // one line per control of the sheet and the chips
        private fun onFilterAction(action: CategoryAction) {
            when (action) {
                is CategoryAction.RemoveChip -> {
                    val type = types.firstOrNull { it.id == action.typeId } ?: return
                    change { it.removeGroup(type) }
                    announceResults()
                }

                CategoryAction.ClearApplied -> {
                    change(CategoryFilter::clearApplied)
                    announceResults()
                }

                CategoryAction.OpenFilter -> {
                    change(CategoryFilter::open)
                }

                CategoryAction.CloseFilter -> {
                    closeSheet(CategoryFilter::dismiss)
                }

                CategoryAction.ShowResults -> {
                    closeSheet(CategoryFilter::apply)
                    announceResults()
                }

                CategoryAction.ClearDraft -> {
                    change(CategoryFilter::clearDraft)
                }

                is CategoryAction.OpenType -> {
                    openType.value = action.typeId
                    change(CategoryFilter::openType)
                }

                is CategoryAction.ToggleTag -> {
                    val tag = types.flatMap { it.tags }.firstOrNull { it.id == action.tagId } ?: return
                    change { it.toggle(tag) }
                }

                CategoryAction.ToggleAll -> {
                    val type = types.firstOrNull { it.id == openType.value } ?: return
                    change { it.toggleAll(type) }
                }

                CategoryAction.SaveType -> {
                    closeType(CategoryFilter::saveType)
                }

                CategoryAction.DiscardType -> {
                    closeType(CategoryFilter::discardType)
                }

                is CategoryAction.SelectModel, CategoryAction.Retry, CategoryAction.Back -> {
                }
            }
        }

        private fun change(step: (CategoryFilter) -> CategoryFilter) {
            filter.update { current -> current?.let(step) }
            save()
        }

        private fun closeSheet(step: (CategoryFilter) -> CategoryFilter) {
            openType.value = null
            change(step)
        }

        private fun closeType(step: (CategoryFilter) -> CategoryFilter) {
            change(step)
            openType.value = null
        }

        private fun save() {
            filter.value?.let { savedState[APPLIED_KEY] = ArrayList(it.applied) }
        }

        private fun announceResults() {
            val applied = filter.value?.applied ?: return
            own.trySend(CategoryMessage.ResultsShown(filterModels(models, types, applied).size))
        }

        @Suppress("ReturnCount")
        private fun toUiState(
            state: CatalogState,
            kept: CategoryFilter?,
            typeId: String?,
            hint: Boolean,
        ): CategoryUiState {
            if (state != CatalogState.Offline) stillOffline.value = false
            if (state !is CatalogState.Content) return withoutData(state, hint)
            val catalog = state.catalog
            val category = catalog.openableCategory(categoryId)
            val eligible = category?.eligible().orEmpty()
            if (category == null ||
                (surface != null && eligible.isEmpty())
            ) {
                return gone(catalog.categoryName(categoryId))
            }
            models = eligible
            types = catalog.tagTypes
            shownModels.value = eligible

            val room = catalog.rooms.firstOrNull { it.id == roomId }
            val current = (kept ?: CategoryFilter.forRoom(room, types)).reconcile(types)
            if (current != kept) {
                filter.value = current
                save()
            }
            return CategoryUiState.Content(
                title = category.name,
                models =
                    filterModels(eligible, types, current.applied)
                        .map { ModelUi(it.id, it.name, it.previewUrl) }
                        .toImmutableList(),
                chips =
                    appliedGroups(types, current.applied)
                        .map { group ->
                            val only = group.tags.singleOrNull()?.name
                            ChipUi(group.type.id, group.type.name, only, group.tags.size)
                        }.toImmutableList(),
                canFilter = types.isNotEmpty(),
                sheet = sheet(current, typeId),
            )
        }

        private fun withoutData(
            state: CatalogState,
            hint: Boolean,
        ): CategoryUiState =
            when {
                state == CatalogState.Loading -> CategoryUiState.Loading
                surface == null -> leaving()
                state == CatalogState.Offline -> CategoryUiState.Offline(hint)
                state == CatalogState.Error -> CategoryUiState.Error
                else -> CategoryUiState.Unavailable()
            }

        private fun gone(name: String?): CategoryUiState {
            if (surface == null) return leaving()
            models = emptyList()
            shownModels.value = emptyList()
            return CategoryUiState.Unavailable(name)
        }

        /** Back to the catalog: the cards stay as they are while the screen goes away. */
        private fun leaving(): CategoryUiState {
            left = true
            return CategoryUiState.Gone
        }

        private fun Catalog.categoryName(id: String): String? =
            rooms.flatMap { it.categories }.firstOrNull { it.id == id }?.name

        /** "Model replacement selection": the same surface, and what the scene around the placed model needs. */
        private fun CatalogCategory.eligible(): List<CatalogModel> =
            if (surface == null) {
                models
            } else {
                models.filter {
                    it.placement.surface == surface &&
                        (!holdsItems || it.placement.canHoldItems) &&
                        (!standsOnAnother || it.placement.canBePlacedOnItem)
                }
            }

        private fun sheet(
            current: CategoryFilter,
            typeId: String?,
        ): FilterSheetUi? {
            val draft = current.draft?.takeIf { types.isNotEmpty() } ?: return null
            val page = types.firstOrNull { it.id == typeId }
            return FilterSheetUi(
                types = types.map { FilterTypeUi(it.id, it.name, current.selectedCount(it)) }.toImmutableList(),
                results = current.draftCount(models, types),
                canClear = draft.isNotEmpty(),
                type =
                    page?.let { type ->
                        FilterTypePageUi(
                            id = type.id,
                            name = type.name,
                            tintIcons = type.isRoom,
                            allSelected = current.allSelected(type),
                            tags =
                                type.tags
                                    .map { FilterTagUi(it.id, it.name, it.iconUrl, it.id in draft, it.locked) }
                                    .toImmutableList(),
                        )
                    },
            )
        }
    }
