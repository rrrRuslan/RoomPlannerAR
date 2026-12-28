package com.roomplannerar.backend.feature.assets.domain

/**
 * Готовий файл з `assets.json` (contracts/catalog/README.md, розділ 2). Імʼя — лише `<sha256>.<ext>`,
 * тому воно не може вивести за межі каталогу файлів; тип має відповідати розширенню.
 */
data class AssetFile(
    val fileName: String,
    val contentType: String,
    val sizeBytes: Long,
    val sha256: String,
) {
    init {
        require(SHA256.matches(sha256)) { "sha256 must be 64 lowercase hex characters" }
        require(TYPES.any { (extension, type) -> type == contentType && fileName == "$sha256.$extension" }) {
            "file must be <sha256>.<ext> matching contentType"
        }
        require(sizeBytes > 0) { "sizeBytes must be positive" }
    }

    private companion object {
        val SHA256 = Regex("^[0-9a-f]{64}$")
        val TYPES =
            mapOf(
                "usdz" to "model/vnd.usdz+zip",
                "glb" to "model/gltf-binary",
                "png" to "image/png",
                "jpg" to "image/jpeg",
                "mp4" to "video/mp4",
            )
    }
}
