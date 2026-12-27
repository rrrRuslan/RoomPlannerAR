package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode
import com.roomplannerar.backend.feature.assets.domain.AssetFile

/**
 * Джерело вмісту стартових документів (необроблений JSON, ще не перевірений правилами імпорту).
 *
 * Реалізації в `data/`: каталог з репозиторію (`RepositoryCatalogContentSource`) поверх конфігурації клієнтів
 * з налаштувань, порожніх документів чи dev-набору (`ConfiguredLaunchContentSource`).
 */
fun interface LaunchContentSource {
    /** Поточний вміст документа [kind]; будь-який виняток означає, що документ тимчасово недоступний. */
    fun load(kind: LaunchDocumentKind): JsonNode

    /**
     * Перелік готових файлів (`assetId` -> файл), якщо URL документа [kind] мають вести на справжні файли;
     * `null` — файлів немає й перевіряти нічого (порожній документ, dev-набір).
     */
    fun assets(kind: LaunchDocumentKind): Map<String, AssetFile>? = null
}
