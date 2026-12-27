package com.roomplannerar.core.ar.modelfile

import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.file.InvalidPathException

enum class ModelFileCheck {
    /** Opens as a 3D model: it can be inserted. */
    READY,

    /** The problem is in the file, so another check gives the same: delete it. */
    DAMAGED,

    /**
     * The phone, not the file: it could not be read (also a path that cannot be one), there was no memory for the
     * check, or the engine did not start. Do not publish the file and show the ordinary error with "Tap to retry", but
     * never report it as a damaged file.
     */
    NOT_CHECKED,
}

/** Whether a downloaded GLB of the catalog (`contracts/catalog/README.md`) opens as a 3D model. */
fun interface ModelFileChecker {
    /**
     * Call it on any thread; the work never runs on the main one. Checks run one after another. A cancelled check
     * throws `CancellationException` and leaves nothing in memory. [file] must not change meanwhile.
     */
    suspend fun check(file: File): ModelFileCheck
}

/** The file breaks a rule; the message has no path and is safe for the log. */
internal class DamagedModelException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** [what] is wrong with the file when [condition] is false. */
internal inline fun need(
    condition: Boolean,
    what: () -> String,
) {
    if (!condition) throw DamagedModelException(what())
}

/**
 * First the structure ([GlbStructure]), because the engine ends the whole process on wrong lengths and indices, then
 * the textures ([ModelTextures]), whose failures the engine only writes to the log, and then the engine itself.
 */
internal class GlbFileChecker(
    private val checkTexture: (ByteBuffer) -> Unit = ModelTextures::check,
    private val openInEngine: (ByteBuffer) -> Unit = FilamentModelEngine::open,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ModelFileChecker {
    override suspend fun check(file: File): ModelFileCheck =
        oneAtATime.withLock {
            withContext(dispatcher) {
                try {
                    checkAll(map(file))
                    ModelFileCheck.READY
                } catch (damage: DamagedModelException) {
                    Log.w(TAG, "Damaged model: ${damage.message}")
                    ModelFileCheck.DAMAGED
                } catch (failure: IOException) {
                    notChecked(failure)
                } catch (failure: InvalidPathException) {
                    notChecked(failure)
                } catch (failure: IllegalStateException) {
                    // CancellationException is one too, and has to go on to the caller.
                    ensureActive()
                    notChecked(failure)
                } catch (failure: OutOfMemoryError) {
                    notChecked(failure)
                } catch (failure: LinkageError) {
                    notChecked(failure)
                }
            }
        }

    private suspend fun checkAll(glb: ByteBuffer) {
        val context = currentCoroutineContext()
        val structure = GlbStructure.read(glb, context::ensureActive)
        structure.images.forEach { image ->
            context.ensureActive()
            checkTexture(image)
        }
        context.ensureActive()
        openInEngine(glb)
    }

    /** Mapped, not read: the file takes no heap, and the system can drop its pages. */
    private fun map(file: File): ByteBuffer =
        FileChannel.open(file.toPath()).use { channel ->
            need(channel.size() <= MAX_BYTES) { "too large" }
            channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size()).order(ByteOrder.LITTLE_ENDIAN)
        }

    /** Only the class: a message may have the path. */
    private fun notChecked(failure: Throwable): ModelFileCheck {
        Log.w(TAG, "Model not checked: ${failure.javaClass.simpleName}")
        return ModelFileCheck.NOT_CHECKED
    }

    private companion object {
        const val TAG = "ModelFileChecker"

        /** The limit of the converter, `contracts/catalog/README.md`, E_FILE_TOO_LARGE. */
        const val MAX_BYTES = 20L * 1024 * 1024

        /** For the whole process: the memory of one check is up to a few tens of megabytes. */
        val oneAtATime = Mutex()
    }
}
