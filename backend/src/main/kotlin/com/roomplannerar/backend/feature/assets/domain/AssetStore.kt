package com.roomplannerar.backend.feature.assets.domain

import java.io.InputStream

/** Сховище готових файлів, лише читання (ADR-012: зараз каталог на диску, пізніше можливо S3). */
interface AssetStore {
    /**
     * Фактичний розмір читабельного файлу або `null`, якщо його немає (символічні посилання не приймаються).
     * Інші помилки сховища — `IOException`.
     */
    fun size(file: AssetFile): Long?

    /** Потік рівно [length] байтів з позиції [offset]; закриває викликач. */
    fun open(
        file: AssetFile,
        offset: Long,
        length: Long,
    ): InputStream
}
