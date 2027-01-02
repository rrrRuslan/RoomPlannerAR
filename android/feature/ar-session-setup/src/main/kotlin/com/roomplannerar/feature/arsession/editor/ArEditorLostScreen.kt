package com.roomplannerar.feature.arsession.editor

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.feature.arsession.ArControls
import com.roomplannerar.feature.arsession.R
import com.roomplannerar.feature.arsession.cameraOverlay
import kotlinx.coroutines.delay

private const val RESTORE_MILLIS = 10_000L
private val CardMaxWidth = 320.dp
private val PictureMaxHeight = 144.dp

/**
 * The editor with limited tracking: the reason in [hint], after 10 seconds the way back to the start position, and
 * only "Cancel".
 */
@Composable
fun ArEditorLostScreen(
    startView: () -> ByteArray?,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    hint: @Composable () -> Unit,
) {
    var restore by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(RESTORE_MILLIS)
        restore = true
    }
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(Spacing.lg), Alignment.Center) {
            if (restore) RestoreCard(startView) else hint()
        }
        // There is no middle button and no "Skip", so "Cancel" is all that can be pressed.
        ArControls(
            center = null,
            skip = null,
            onAction = { onCancel() },
            modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
        )
    }
}

@Composable
private fun RestoreCard(startView: () -> ByteArray?) {
    // Only in memory: the picture is never written anywhere.
    val picture =
        remember { startView()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }
    Surface(
        color = cameraOverlay,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
        modifier =
            Modifier
                .widthIn(max = CardMaxWidth)
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (picture != null) {
                Image(
                    picture,
                    contentDescription = null,
                    modifier = Modifier.heightIn(max = PictureMaxHeight).clip(MaterialTheme.shapes.medium),
                )
                Spacer(Modifier.height(Spacing.lg))
            }
            Text(
                stringResource(R.string.ar_editor_return_to_start),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}
