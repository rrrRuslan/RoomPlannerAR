package com.roomplannerar.core.network.launch

/** The five independent launch documents (openspec change `add-app-launch`, design.md, "Терміни"). */
enum class LaunchPart(
    val operationId: String,
    val path: String,
) {
    ClientConfig("getClientConfig", "api/v1/client-config"),
    Menu("getCatalogMenu", "api/v1/catalog/menu"),
    Models("getCatalogModels", "api/v1/catalog/models"),
    Tags("getCatalogTags", "api/v1/catalog/tags"),
    Guide("getGuide", "api/v1/guide"),
}

/** Client limit for one document after decompression, `x-max-body-bytes` of the contract (design.md, section 4). */
const val MAX_BODY_BYTES: Int = 4_194_304
