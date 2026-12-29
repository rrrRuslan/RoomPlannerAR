package com.roomplannerar.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import com.roomplannerar.core.designsystem.theme.AppTheme
import com.roomplannerar.core.designsystem.theme.Spacing
import com.roomplannerar.core.designsystem.theme.TopBarHeight

/**
 * "Back", the title, the actions and the line below (catalog.md, 1.3; user-guide.md, 1.2). The title wraps and the
 * bar grows; when one of its words does not fit between the buttons, it goes to a row of its own under them: a
 * word is never broken.
 */
@Composable
fun TitleTopBar(
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** What the screen reader says about the screen: it is read with the title and adds no stop of its own. */
    status: String? = null,
    /** For what the screen does with its title, such as the first focus of the screen reader. */
    titleModifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Layout(
            contents =
                listOf(
                    {
                        IconButton(onClick = onBack) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = backLabel,
                                tint = AppTheme.extraColors.textAction,
                            )
                        }
                    },
                    { TopBarTitle(title, status, titleModifier) },
                    { Row { actions() } },
                ),
            modifier = Modifier.fillMaxWidth().heightIn(min = TopBarHeight).padding(horizontal = Spacing.xs),
        ) { (backs, titles, actionRows), constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val back = backs.first().measure(loose)
            val end = actionRows.first().measure(loose)
            val width = constraints.maxWidth
            val between = (width - back.width - end.width).coerceAtLeast(0)
            val below = titles.first().minIntrinsicWidth(Constraints.Infinity) > between
            val text = titles.first().measure(loose.copy(maxWidth = if (below) width else between))
            val bar = maxOf(constraints.minHeight, back.height, end.height, if (below) 0 else text.height)
            layout(width, if (below) bar + text.height else bar) {
                back.placeRelative(0, (bar - back.height) / 2)
                end.placeRelative(width - end.width, (bar - end.height) / 2)
                if (below) text.placeRelative(0, bar) else text.placeRelative(back.width, (bar - text.height) / 2)
            }
        }
        HorizontalDivider(color = AppTheme.extraColors.separatorTranslucent)
    }
}

@Composable
private fun TopBarTitle(
    title: String,
    status: String?,
    modifier: Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            modifier
                .padding(horizontal = Spacing.sm)
                .semantics {
                    heading()
                    if (status != null) {
                        liveRegion = LiveRegionMode.Polite
                        stateDescription = status
                    }
                },
    )
}
