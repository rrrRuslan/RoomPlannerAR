package com.roomplannerar.backend.feature.launch.domain

/** П'ять незалежних стартових документів (`app-launch`, «Launch data parts are validated independently»). */
enum class LaunchDocumentKind {
    CLIENT_CONFIG,
    CATALOG_MENU,
    CATALOG_TAGS,
    CATALOG_MODELS,
    GUIDE,
}
