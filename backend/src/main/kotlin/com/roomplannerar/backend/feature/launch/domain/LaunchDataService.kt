package com.roomplannerar.backend.feature.launch.domain

import com.roomplannerar.backend.common.http.IfNoneMatch

/** Результат запиту стартового документа з урахуванням `If-None-Match`. */
sealed interface LaunchLookup {
    /** Документ не опубліковано (джерело недоступне або документ не пройшов перевірку): 503. */
    data object Unavailable : LaunchLookup

    /** Збережена копія клієнта актуальна: 304 без тіла. */
    data class NotModified(
        val document: PublishedDocument,
    ) : LaunchLookup

    data class Fresh(
        val document: PublishedDocument,
    ) : LaunchLookup
}

class LaunchDataService(
    private val publisher: LaunchDocumentPublisher,
) {
    fun lookup(
        kind: LaunchDocumentKind,
        ifNoneMatch: String?,
    ): LaunchLookup {
        val document = publisher.published(kind) ?: return LaunchLookup.Unavailable
        return if (IfNoneMatch.matches(ifNoneMatch, document.etag)) LaunchLookup.NotModified(document) else LaunchLookup.Fresh(document)
    }
}
