package com.roomplannerar.backend.feature.assets.domain

import com.roomplannerar.backend.common.http.IfNoneMatch
import org.slf4j.LoggerFactory
import java.io.IOException
import java.io.InputStream

/** Рішення щодо запиту `getAsset`. */
sealed interface AssetDownload {
    data object NotFound : AssetDownload

    /** Сховище тимчасово не читається. */
    data object Unavailable : AssetDownload

    data class NotModified(
        val etag: String,
    ) : AssetDownload

    data class RangeNotSatisfiable(
        val size: Long,
    ) : AssetDownload

    /** Файл повністю ([range] `null`) або його частина. */
    data class Content(
        val file: AssetFile,
        val etag: String,
        val range: ByteRange.Part?,
    ) : AssetDownload
}

/**
 * Видача файлів опублікованих документів. [assetId] із запиту лише шукається серед опублікованих і ніколи
 * не стає частиною шляху. Вміст за `assetId` незмінний, тому `ETag` — SHA-256 з `assets.json`.
 */
class AssetService(
    private val published: PublishedAssets,
    private val store: AssetStore,
) {
    fun download(
        assetId: String,
        ifNoneMatch: String?,
        range: String?,
    ): AssetDownload {
        val file = published.find(assetId) ?: return AssetDownload.NotFound
        return try {
            if (store.size(file) == file.sizeBytes) {
                negotiate(file, ifNoneMatch, range)
            } else {
                log.error("Published asset file is missing or differs, assetId: {}", assetId)
                AssetDownload.NotFound
            }
        } catch (e: IOException) {
            log.error("Asset storage failed, assetId: {}, error: {}", assetId, e.javaClass.simpleName)
            AssetDownload.Unavailable
        }
    }

    fun open(
        file: AssetFile,
        range: ByteRange.Part?,
    ): InputStream = store.open(file, range?.first ?: 0, range?.length ?: file.sizeBytes)

    private fun negotiate(
        file: AssetFile,
        ifNoneMatch: String?,
        range: String?,
    ): AssetDownload {
        val etag = "\"${file.sha256}\""
        if (IfNoneMatch.matches(ifNoneMatch, etag)) return AssetDownload.NotModified(etag)
        return when (val requested = ByteRange.parse(range, file.sizeBytes)) {
            ByteRange.Unsatisfiable -> AssetDownload.RangeNotSatisfiable(file.sizeBytes)
            ByteRange.Whole -> AssetDownload.Content(file, etag, null)
            is ByteRange.Part -> AssetDownload.Content(file, etag, requested)
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(AssetService::class.java)
    }
}
