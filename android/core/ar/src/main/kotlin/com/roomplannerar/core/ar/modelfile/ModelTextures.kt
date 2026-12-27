package com.roomplannerar.core.ar.modelfile

import android.graphics.ImageDecoder
import java.io.IOException
import java.nio.ByteBuffer

/** Decodes a texture completely; the engine would show a broken one as a black or missing surface. */
internal object ModelTextures {
    /** The catalog has up to 2048; every phone with ARCore can show 4096. */
    private const val MAX_SIDE = 4096

    /** The whole image is read, but only every eighth pixel is kept: 256 KB instead of 16 MB. */
    private const val SAMPLE = 8

    /** The formats the engine can decode. */
    val FORMATS = setOf("image/jpeg", "image/png")

    fun check(image: ByteBuffer) {
        try {
            ImageDecoder
                .decodeBitmap(ImageDecoder.createSource(image)) { decoder, info, _ ->
                    need(info.mimeType in FORMATS) { "texture format ${info.mimeType}" }
                    val size = info.size
                    need(maxOf(size.width, size.height) <= MAX_SIDE) { "texture $size" }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetSampleSize(SAMPLE)
                    // Without a listener an incomplete image is an exception as well.
                }.recycle()
        } catch (failure: IOException) {
            // Not a reading error, the bytes are mapped already. No memory for the bitmap is an OutOfMemoryError and
            // is not caught; the decoder's own lack of memory cannot be told from wrong data.
            throw DamagedModelException("texture does not decode", failure)
        }
    }
}
