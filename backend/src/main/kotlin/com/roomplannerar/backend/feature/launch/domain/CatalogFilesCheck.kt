package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import com.roomplannerar.backend.feature.assets.domain.AssetFile
import com.roomplannerar.backend.feature.assets.domain.AssetStore

/** Файли, на які посилається документ, і ідентифікатори тих, що не можна віддати. */
data class CatalogFiles(
    val assets: Map<String, AssetFile> = emptyMap(),
    val missing: Set<String> = emptySet(),
)

/**
 * Перевірка файлів документа перед публікацією (ADR-012, «Захист від пропущеного кроку»): кожен URL має
 * бути в `assets.json`, файл — на диску з тим самим розміром, а `sizeBytes` і `sha256` файлу моделі —
 * збігатися з `assets.json`. Контрольні суми самих файлів перевіряє `verify` конвертера, не бекенд.
 */
class CatalogFilesCheck(
    private val store: AssetStore,
) {
    /** [manifest] `null` — документ не з репозиторію каталогу (порожній чи dev-набір): файлів немає. */
    fun check(
        document: JsonNode,
        manifest: Map<String, AssetFile>?,
    ): CatalogFiles {
        if (manifest == null) return CatalogFiles()
        val assets = HashMap<String, AssetFile>()
        val missing = LinkedHashSet<String>()

        fun visit(node: JsonNode) {
            URL_FIELDS.mapNotNull { field -> node.get(field)?.takeIf { it.isTextual } }.forEach { url ->
                val id = url.asText().substringAfterLast('/')
                val file = manifest[id]
                if (file != null && matchesDeclared(node, file) && isStored(file)) assets[id] = file else missing += id
            }
            node.forEach(::visit)
        }
        visit(document)
        return CatalogFiles(assets, missing)
    }

    private fun matchesDeclared(
        node: JsonNode,
        file: AssetFile,
    ): Boolean =
        (node.get("sizeBytes")?.let { it.asLong() == file.sizeBytes } ?: true) &&
            (node.get("sha256")?.let { it.asText() == file.sha256 } ?: true)

    private fun isStored(file: AssetFile): Boolean = runCatching { store.size(file) }.getOrNull() == file.sizeBytes

    private companion object {
        val URL_FIELDS = listOf("url", "posterUrl", "iconUrl", "previewUrl", "videoUrl")
    }
}
