package com.roomplannerar.core.data.catalog

import com.roomplannerar.core.network.asset.AssetFetcher
import com.roomplannerar.core.network.asset.AssetResult
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** Why a download did not produce a usable file. */
enum class DownloadFailure {
    /** The connection was lost, timed out or the response ended early. */
    Network,

    /** A status other than 200. */
    Server,

    NoSpace,

    /** Wrong size or checksum, or not a 3D model. */
    Corrupted,

    /** The file could not be written for another reason. */
    Storage,
}

sealed interface TransferResult {
    /** The file was verified and handed to the caller's `publish`. */
    data object Published : TransferResult

    data class Failed(
        val failure: DownloadFailure,
        val status: Int? = null,
    ) : TransferResult
}

/** The output of a temporary file; replaced in tests to run out of space. */
fun interface FileSinks {
    fun open(file: File): OutputStream
}

/** `fsync` before the rename: a published file is complete also after a power loss. */
val SyncedFileSinks =
    FileSinks { file ->
        object : FileOutputStream(file) {
            override fun close() {
                try {
                    if (channel.isOpen) fd.sync()
                } finally {
                    super.close()
                }
            }
        }
    }

/**
 * One download of one model file into a temporary file: size and SHA-256 are checked while the bytes arrive, then the
 * file is opened as a model. The temporary file never stays behind, also on failure and cancellation.
 */
class ModelTransfer(
    private val fetcher: AssetFetcher,
    private val store: ModelFileStore,
    private val inspector: ModelFileInspector,
    private val sinks: FileSinks = SyncedFileSinks,
) {
    /**
     * [onProgress] gets whole percents, each once. [onVerifying] is called when all bytes have arrived. [publish]
     * gets the verified file and moves it away; its [IOException] is a [TransferResult.Failed].
     */
    @Suppress("ReturnCount")
    suspend fun run(
        spec: ModelFileSpec,
        onProgress: (Int) -> Unit,
        onVerifying: () -> Unit,
        publish: (File) -> Unit,
    ): TransferResult {
        var temporary: File? = null
        try {
            if (store.freeSpace() < spec.sizeBytes) return TransferResult.Failed(DownloadFailure.NoSpace)
            val file = store.newTemporary().also { temporary = it }
            val result = fetcher.fetch(spec.url) { input -> receive(input, file, spec, onProgress) }
            val failed =
                when (result) {
                    is AssetResult.HttpStatus -> TransferResult.Failed(DownloadFailure.Server, result.code)
                    AssetResult.Network -> TransferResult.Failed(DownloadFailure.Network)
                    is AssetResult.Ok -> result.value?.let { TransferResult.Failed(it) }
                }
            if (failed != null) return failed
            onVerifying()
            if (!inspect(file)) return TransferResult.Failed(DownloadFailure.Corrupted)
            publish(file)
            return TransferResult.Published
        } catch (
            @Suppress("SwallowedException") failure: IOException, // creating or renaming the file
        ) {
            return TransferResult.Failed(writeFailure(failure, spec.sizeBytes))
        } finally {
            temporary?.delete() // nothing is left to delete after a publish
        }
    }

    private suspend fun inspect(file: File): Boolean =
        try {
            inspector.isReadableModel(file)
        } catch (cancelled: kotlin.coroutines.cancellation.CancellationException) {
            throw cancelled
        } catch (
            @Suppress("TooGenericExceptionCaught", "SwallowedException") failure: Exception,
        ) {
            false
        }

    /**
     * Null when the file has exactly the declared size and checksum. A failure to read the response is thrown (the
     * fetcher reports it as a network failure), a failure to write is returned.
     */
    @Suppress("ReturnCount")
    private fun receive(
        input: InputStream,
        file: File,
        spec: ModelFileSpec,
        onProgress: (Int) -> Unit,
    ): DownloadFailure? {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        var percent = 0
        var output: OutputStream? = null
        try {
            output = writing(spec, total) { sinks.open(file) }
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                // Stop at once when the server sends more than declared (contract, `sizeBytes`).
                if (total + count > spec.sizeBytes) return DownloadFailure.Corrupted
                writing(spec, total) { output.write(buffer, 0, count) }
                digest.update(buffer, 0, count)
                total += count
                val now = (total * PERCENT / spec.sizeBytes).toInt()
                if (now != percent) {
                    percent = now
                    onProgress(now)
                }
            }
            writing(spec, total) { output.close() }
        } catch (failed: WriteFailed) {
            return failed.failure
        } finally {
            try {
                output?.close()
            } catch (
                @Suppress("SwallowedException") failure: IOException,
            ) {
                // The result is already decided; the temporary file is deleted.
            }
        }
        val sha256 = digest.digest().joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
        return if (total == spec.sizeBytes && sha256 == spec.sha256) null else DownloadFailure.Corrupted
    }

    private class WriteFailed(
        val failure: DownloadFailure,
    ) : RuntimeException()

    private inline fun <T> writing(
        spec: ModelFileSpec,
        written: Long,
        block: () -> T,
    ): T =
        try {
            block()
        } catch (
            @Suppress("SwallowedException") failure: IOException,
        ) {
            throw WriteFailed(writeFailure(failure, spec.sizeBytes - written))
        }

    private fun writeFailure(
        failure: IOException,
        remaining: Long,
    ): DownloadFailure {
        val full = failure.message?.contains("ENOSPC") == true || store.freeSpace() < remaining
        return if (full) DownloadFailure.NoSpace else DownloadFailure.Storage
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
        const val PERCENT = 100
    }
}
