package com.roomplannerar.feature.gallery

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** How far one tab is scrolled: its list and the upper part above it. Kept while another screen is shown. */
@OptIn(ExperimentalMaterial3Api::class)
internal class GalleryTabScroll(
    val list: LazyListState,
    val bar: TopAppBarState,
) {
    suspend fun toStart(animate: Boolean) {
        if (animate) list.animateScrollToItem(0) else list.scrollToItem(0)
        bar.heightOffset = 0f
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberGalleryTabScroll(): GalleryTabScroll {
    val list = rememberLazyListState()
    val bar = rememberTopAppBarState()
    return remember(list, bar) { GalleryTabScroll(list, bar) }
}
