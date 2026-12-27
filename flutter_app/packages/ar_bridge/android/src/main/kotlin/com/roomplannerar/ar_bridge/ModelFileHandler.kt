package com.roomplannerar.ar_bridge

import com.roomplannerar.core.ar.modelfile.ModelFileCheck
import com.roomplannerar.core.ar.modelfile.ModelFileChecker
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/** Answers `checkModelFile`; the argument is the path of the file. */
internal class ModelFileHandler(
    private val checker: ModelFileChecker,
    private val scope: CoroutineScope,
) {
    fun handle(
        path: Any?,
        result: MethodChannel.Result,
    ) {
        if (path !is String) {
            result.success(ModelFileCheck.NOT_CHECKED.toWire())
            return
        }
        scope.launch {
            val check =
                try {
                    checker.check(File(path))
                } catch (_: CancellationException) {
                    // Dart still waits for an answer.
                    ModelFileCheck.NOT_CHECKED
                }
            result.success(check.toWire())
        }
    }

    fun cancel() = scope.cancel()
}

/** Values are parsed by `lib/src/model_file_check.dart`. */
internal fun ModelFileCheck.toWire(): String =
    when (this) {
        ModelFileCheck.READY -> "ready"
        ModelFileCheck.DAMAGED -> "damaged"
        ModelFileCheck.NOT_CHECKED -> "notChecked"
    }
