package com.roomplannerar.backend.feature.assets.data

import com.roomplannerar.backend.feature.assets.domain.AssetFile
import com.roomplannerar.backend.feature.assets.domain.AssetStore
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes

/** Плоский каталог `ASSETS_DIR`. [root] `null` — сховище не налаштоване, файлів немає. */
class DirectoryAssetStore(
    private val root: Path?,
) : AssetStore {
    override fun size(file: AssetFile): Long? {
        val path = root?.resolve(file.fileName) ?: return null
        return try {
            val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
            // Відкриття перевіряє й право читання: інакше помилка зʼявилася б уже після заголовків відповіді.
            if (attributes.isRegularFile) channel(path).use { it.size() } else null
        } catch (_: NoSuchFileException) {
            null
        }
    }

    override fun open(
        file: AssetFile,
        offset: Long,
        length: Long,
    ): InputStream {
        val channel = channel(checkNotNull(root).resolve(file.fileName))
        return BoundedInputStream(Channels.newInputStream(channel.position(offset)), length)
    }

    private fun channel(path: Path): FileChannel = FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)

    private class BoundedInputStream(
        source: InputStream,
        private var remaining: Long,
    ) : FilterInputStream(source) {
        override fun read(): Int {
            if (remaining <= 0) return -1
            return super.read().also { if (it >= 0) remaining-- }
        }

        override fun read(
            buffer: ByteArray,
            offset: Int,
            length: Int,
        ): Int {
            if (remaining <= 0) return -1
            val read = super.read(buffer, offset, minOf(length.toLong(), remaining).toInt())
            if (read > 0) remaining -= read
            return read
        }

        override fun available(): Int = minOf(super.available().toLong(), remaining).toInt()
    }
}
