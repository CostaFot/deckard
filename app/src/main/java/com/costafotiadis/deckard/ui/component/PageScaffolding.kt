package com.costafotiadis.deckard.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.costafotiadis.deckard.R
import com.costafotiadis.deckard.mascot.Act
import com.costafotiadis.deckard.mascot.Gaze
import com.costafotiadis.deckard.mascot.HatColor
import com.costafotiadis.deckard.mascot.Mood
import com.costafotiadis.deckard.mascot.Still
import com.costafotiadis.deckard.mascot.lookedOver
import com.costafotiadis.deckard.mascot.watchedBy
import com.costafotiadis.design.theme.sky

/**
 * The page every destination is written on: the sky, with one scrolling column in front of it that keeps
 * off the system bars. The column is at least as high as the screen, so that a page can push something to the
 * bottom of it. He is on every page somewhere, and the [Gaze] is how he sees what is touched.
 */
@Composable
internal fun DeckardPage(content: @Composable ColumnScope.(Gaze) -> Unit) {
    val sky = MaterialTheme.sky
    val gaze = remember { Gaze() }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .watchedBy(gaze)
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(sky.top, sky.bottom)))
                if (sky.hasStars) stars()
            }
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .padding(horizontal = 14.dp),
        ) { content(gaze) }
    }
}

private fun DrawScope.stars() = STARS.forEach { (x, y, r) ->
    drawCircle(Color.White.copy(alpha = 0.75f), r * density, Offset(size.width * x, size.height * y))
}

/** Where each star is, as a share of the page, and how big it is in dp. None is where a page has its name. */
private val STARS = listOf(
    Triple(0.52f, 0.055f, 1.6f),
    Triple(0.65f, 0.085f, 1.1f),
    Triple(0.77f, 0.045f, 1.9f),
    Triple(0.93f, 0.095f, 1.3f),
    Triple(0.68f, 0.155f, 1.2f),
    Triple(0.96f, 0.18f, 1.5f),
    Triple(0.025f, 0.255f, 1.2f),
    Triple(0.97f, 0.29f, 1.8f),
)

/**
 * The way back to the setup screen, the name of the page, and room beside them for him to look over the card
 * that comes next. [note] is for anything that has to be said before that.
 */
@Composable
internal fun PageHeading(title: String, onBack: () -> Unit, note: String? = null) {
    Column(
        modifier = Modifier
            .heightIn(min = 208.dp)
            .padding(start = 10.dp, end = 150.dp, top = 8.dp, bottom = 22.dp),
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.settings_back))
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 12.dp).semantics { heading() },
        )
        if (note != null) Detail(text = note, modifier = Modifier.padding(top = 8.dp))
    }
}

/** A card to put things on. */
@Composable
internal fun PageCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), content = content)
    }
}

/** A card he looks over the top of in this [mood], near its left end or near its right one. */
@Composable
internal fun Modifier.withHimBehind(mood: Mood, gaze: Gaze, isOnTheRight: Boolean): Modifier =
    withHimBehind(Still(mood), gaze, isOnTheRight)

/** A card he does his [act] behind, near its left end or near its right one. */
@Composable
internal fun Modifier.withHimBehind(act: Act, gaze: Gaze, isOnTheRight: Boolean): Modifier = lookedOver(
    act = act,
    gaze = gaze,
    across = if (isOnTheRight) 0.78f else 0.235f,
    shown = if (isOnTheRight) 22f else 62f,
    unit = 0.8f * LocalDensity.current.density,
)

/** What a card, or a part of one, is about. */
@Composable
internal fun CardTitle(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = MaterialTheme.typography.titleLarge,
    color = MaterialTheme.colorScheme.onSurface,
    modifier = modifier.padding(top = 14.dp, bottom = 4.dp).semantics { heading() },
)

/** A line or two of small print. */
@Composable
internal fun Detail(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier,
)

/** The line between two rows of a card. */
@Composable
internal fun RowLine() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

/** The tick at something that is done. */
@Composable
internal fun DoneTick(description: String, modifier: Modifier = Modifier) = Box(
    modifier = modifier.size(30.dp).clip(CircleShape).background(HatColor.Green.cloth),
    contentAlignment = Alignment.Center,
) {
    Icon(Icons.Rounded.Check, contentDescription = description, tint = HatColor.Green.lettering, modifier = Modifier.size(20.dp))
}

/** A button for the one thing a row wants done. One that [isQuiet] is for something that hardly ever is. */
@Composable
internal fun PageButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isQuiet: Boolean = false,
) = Button(
    onClick = onClick,
    enabled = enabled,
    colors = if (isQuiet) ButtonDefaults.filledTonalButtonColors() else filledColors(),
    contentPadding = PaddingValues(horizontal = 17.dp, vertical = 8.dp),
    modifier = modifier,
) { Text(text = text, style = MaterialTheme.typography.labelMedium) }

/** The colours of a filled button. One that can't be used yet is the same blue, only faint. */
@Composable
internal fun filledColors(): ButtonColors = MaterialTheme.colorScheme.let { colors ->
    ButtonDefaults.buttonColors(
        disabledContainerColor = colors.primary.copy(alpha = 0.38f),
        disabledContentColor = colors.onPrimary.copy(alpha = 0.65f),
    )
}

/** One thing to choose out of a few, and what choosing it means. */
@Composable
internal fun Choice(label: String, detail: String, isChosen: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = isChosen, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .then(if (isChosen) Modifier.background(colors.primary) else Modifier.border(2.dp, colors.outline.copy(alpha = 0.6f), CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            if (isChosen) Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(17.dp))
        }
        Column {
            Text(
                text = label,
                style = if (isChosen) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            Text(text = detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}
