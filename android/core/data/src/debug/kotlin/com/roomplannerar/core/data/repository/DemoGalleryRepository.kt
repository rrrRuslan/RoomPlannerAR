package com.roomplannerar.core.data.repository

import android.graphics.Bitmap
import android.graphics.Color
import com.roomplannerar.core.data.model.GalleryItem
import com.roomplannerar.core.data.model.GalleryItemKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.Clock
import java.time.Duration

/**
 * In-memory demo storage of DEBUG builds, to see the gallery before designs and scans can be saved.
 * Release builds use [LocalGalleryRepository]. Deletions last until the process ends.
 * Every second item gets a small plain-colour preview file in [previewDir]; the others have none.
 */
class DemoGalleryRepository(
    clock: Clock,
    previewDir: File,
) : GalleryRepository {
    private val items = MutableStateFlow(withPreviews(demoItems(clock), previewDir))

    override fun observeItems(kind: GalleryItemKind): Flow<List<GalleryItem>> =
        items.map { all -> all.filter { it.kind == kind }.sortedByDescending { it.savedAt } }

    override suspend fun delete(ids: Set<String>): Set<String> {
        val failed =
            items.value
                .filter { it.id in ids && !removePreview(it) }
                .map { it.id }
                .toSet()
        items.update { all -> all.filterNot { it.id in ids - failed } }
        return failed
    }

    private fun removePreview(item: GalleryItem): Boolean {
        val file = item.previewPath?.let(::File) ?: return true
        return file.delete() || !file.exists()
    }
}

/** Name to age in days; every date group for both kinds, long names included. Previews are added separately. */
private val demoDesigns =
    listOf(
        "Kitchen" to 0L,
        "Living room with the long corner sofa, two bookcases and a reading nook" to 3L,
        "Bedroom" to 7L,
        "Old kitchen" to 8L,
        "Home office" to 30L,
        "Nursery" to 31L,
        "Guest room before renovation" to 400L,
    )

private val demoScans =
    listOf(
        "Living room" to 1L,
        "Ground floor hallway next to the staircase, measured again after repainting" to 12L,
        "Garage" to 90L,
    )

private fun demoItems(clock: Clock): List<GalleryItem> {
    val now = clock.instant()

    fun items(
        kind: GalleryItemKind,
        source: List<Pair<String, Long>>,
    ) = source.mapIndexed { index, (name, days) ->
        GalleryItem("demo-${kind.name}-$index", kind, name, now.minus(Duration.ofDays(days)))
    }
    return items(GalleryItemKind.Design, demoDesigns) + items(GalleryItemKind.Scan, demoScans)
}

private const val PREVIEW_SIZE = 64
private val previewColors = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW)

private fun withPreviews(
    items: List<GalleryItem>,
    directory: File,
): List<GalleryItem> {
    directory.mkdirs()
    return items.mapIndexed { index, item ->
        if (index % 2 != 0) return@mapIndexed item
        val file = File(directory, "${item.id}.png")
        val bitmap = Bitmap.createBitmap(PREVIEW_SIZE, PREVIEW_SIZE, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(previewColors[index / 2 % previewColors.size])
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 0, it) }
        item.copy(previewPath = file.path)
    }
}
