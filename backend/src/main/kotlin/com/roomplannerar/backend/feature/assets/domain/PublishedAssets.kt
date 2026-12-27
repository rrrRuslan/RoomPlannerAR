package com.roomplannerar.backend.feature.assets.domain

/** Файли, на які посилаються опубліковані документи: лише їх віддає `getAsset`. */
fun interface PublishedAssets {
    fun find(assetId: String): AssetFile?
}
