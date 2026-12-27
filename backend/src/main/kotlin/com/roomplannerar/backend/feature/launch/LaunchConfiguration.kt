package com.roomplannerar.backend.feature.launch

import com.fasterxml.jackson.databind.ObjectMapper
import com.roomplannerar.backend.feature.assets.data.DirectoryAssetStore
import com.roomplannerar.backend.feature.assets.domain.AssetStore
import com.roomplannerar.backend.feature.launch.data.ConfiguredLaunchContentSource
import com.roomplannerar.backend.feature.launch.data.LaunchProperties
import com.roomplannerar.backend.feature.launch.data.RepositoryCatalogContentSource
import com.roomplannerar.backend.feature.launch.domain.CatalogFilesCheck
import com.roomplannerar.backend.feature.launch.domain.LaunchContentSource
import com.roomplannerar.backend.feature.launch.domain.LaunchDataService
import com.roomplannerar.backend.feature.launch.domain.LaunchDocumentPublisher
import com.roomplannerar.backend.feature.launch.domain.LaunchDocumentValidator
import org.springframework.beans.factory.InitializingBean
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import java.nio.file.Path

/** Збирає `app-launch`: джерело -> перевірка й публікація -> видача. Домен лишається без Spring-анотацій. */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(LaunchProperties::class)
class LaunchConfiguration {
    @Bean
    fun launchContentSource(
        properties: LaunchProperties,
        objectMapper: ObjectMapper,
    ): LaunchContentSource =
        RepositoryCatalogContentSource(properties, objectMapper, ConfiguredLaunchContentSource(properties, objectMapper))

    @Bean
    fun launchDocumentPublisher(
        source: LaunchContentSource,
        properties: LaunchProperties,
        objectMapper: ObjectMapper,
        assetStore: AssetStore,
    ): LaunchDocumentPublisher =
        LaunchDocumentPublisher(
            source,
            LaunchDocumentValidator(properties.publicBaseUrl, objectMapper),
            objectMapper,
            CatalogFilesCheck(assetStore),
        )

    @Bean
    fun assetStore(properties: LaunchProperties): AssetStore =
        DirectoryAssetStore(properties.assetsDir.takeIf { it.isNotBlank() }?.let { Path.of(it) })

    @Bean
    fun launchDataService(publisher: LaunchDocumentPublisher) = LaunchDataService(publisher)

    /** Перша публікація до старту прийому запитів і періодичне оновлення. */
    @Bean
    fun launchRefresher(publisher: LaunchDocumentPublisher) = LaunchRefresher(publisher)
}

class LaunchRefresher(
    private val publisher: LaunchDocumentPublisher,
) : InitializingBean {
    override fun afterPropertiesSet() {
        publisher.refresh()
    }

    @Scheduled(fixedDelayString = "\${launch.refresh-interval:PT1M}", initialDelayString = "\${launch.refresh-interval:PT1M}")
    fun refresh() {
        publisher.refresh()
    }
}
