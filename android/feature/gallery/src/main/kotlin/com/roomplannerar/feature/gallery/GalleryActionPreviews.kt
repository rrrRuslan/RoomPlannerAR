package com.roomplannerar.feature.gallery

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.roomplannerar.core.designsystem.theme.RoomPlannerTheme

// The launch, the "+" menu and the deletion spinner; the states of the content are in GalleryPreviews.kt.

@Preview(showBackground = true, name = "Starting, Light")
@Preview(showBackground = true, name = "Starting, Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(showBackground = true, name = "Starting, largest font", fontScale = 2f)
@Composable
private fun GalleryStartingPreview() {
    RoomPlannerTheme { GalleryScreen(previewContent, onAction = {}, launching = true) }
}

@Preview(showBackground = true, name = "+ menu, Light", heightDp = 240)
@Preview(showBackground = true, name = "+ menu, Dark", heightDp = 240, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(showBackground = true, name = "+ menu, largest font", heightDp = 320, fontScale = 2f)
@Composable
private fun GalleryAddMenuPreview() {
    RoomPlannerTheme {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
            GalleryFab(busy = null, onCreate = {}, initiallyExpanded = true)
        }
    }
}

@Preview(showBackground = true, name = "Deleting, Light")
@Preview(showBackground = true, name = "Deleting, Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(showBackground = true, name = "Deleting, largest font", fontScale = 2f)
@Composable
private fun GalleryDeletingPreview() {
    RoomPlannerTheme { GalleryProgress() }
}
