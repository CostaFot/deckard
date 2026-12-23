package com.costafotiadis.deckard.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.mascot.BodyTextStyle
import com.costafotiadis.deckard.mascot.DisplayTextStyle
import com.costafotiadis.deckard.mascot.MetaTextStyle
import com.costafotiadis.deckard.mascot.TitleTextStyle

/**
 * The page every destination is written on: one scrolling column, inset off the system bars, with
 * its sections a fixed distance apart.
 *
 * It is a column and not a Surface so that a caller can put something over it — the settings screen
 * plays an effect full-size on top of its own page — without the page having to know.
 */
@Composable
internal fun DeckardPage(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        content = content,
    )
}

/** A section heading with a rule running off to the right of it. */
@Composable
internal fun SectionLabel(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = text, style = MetaTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

/**
 * The way back to the setup screen, and the page's name under it.
 *
 * The title sits on its own line rather than beside the control: at [DisplayTextStyle] it is wider
 * than what is left of the row, and a title that runs past the page's gutter is worse than one that
 * wraps. On its own line the column constrains it, so a long name or a large font scale wraps
 * instead of overflowing.
 */
@Composable
internal fun PageHeading(title: String, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val back = stringResource(R.string.settings_back)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            onClick = onBack,
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
            contentColor = colors.onSurface,
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = Modifier
                .size(44.dp)
                .semantics { contentDescription = back },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = "←", style = TitleTextStyle)
            }
        }
        Text(text = title, style = DisplayTextStyle)
    }
}

/** A line or two of small print, under a section's label or inside a choice. */
@Composable
internal fun Detail(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = BodyTextStyle.copy(fontSize = 13.sp, lineHeight = 18.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** A small button for the one thing a step or a section wants done. */
@Composable
internal fun PageButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(9.dp),
        color = Color.Transparent,
        contentColor = if (enabled) colors.onSurface else colors.onSurfaceVariant,
        border = BorderStroke(1.dp, if (enabled) colors.onSurface else colors.outlineVariant),
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = BodyTextStyle.copy(fontSize = 13.sp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}
