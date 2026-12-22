package com.roomplannerar.backend.feature.launch.domain

import com.fasterxml.jackson.databind.JsonNode

/**
 * Джерело вмісту стартових документів (необроблений JSON, ще не перевірений правилами імпорту).
 *
 * Зараз: конфігурація з налаштувань і невеликий dev-набір каталогу з ресурсів (`data/`). Повний імпорт каталогу
 * з файлів репозиторію (KAN-52, KAN-71) додасть іншу реалізацію цього інтерфейсу, решта коду не змінюється.
 */
fun interface LaunchContentSource {
    /** Поточний вміст документа [kind]; будь-який виняток означає, що документ тимчасово недоступний. */
    fun load(kind: LaunchDocumentKind): JsonNode
}
