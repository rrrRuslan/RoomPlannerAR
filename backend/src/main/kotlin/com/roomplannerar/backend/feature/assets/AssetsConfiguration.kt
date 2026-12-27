package com.roomplannerar.backend.feature.assets

import com.roomplannerar.backend.feature.assets.domain.AssetService
import com.roomplannerar.backend.feature.assets.domain.AssetStore
import com.roomplannerar.backend.feature.assets.domain.PublishedAssets
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** Сховище й перелік опублікованих файлів дає `app-launch` (`LaunchConfiguration`). */
@Configuration
class AssetsConfiguration {
    @Bean
    fun assetService(
        published: PublishedAssets,
        store: AssetStore,
    ) = AssetService(published, store)
}
