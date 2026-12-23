package com.costafotiadis.design.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.costafotiadis.design.R

/** Bricolage Grotesque, one file with every weight in it. Compose has to be told each weight that is used. */
@OptIn(ExperimentalTextApi::class)
private val Bricolage = FontFamily(
    listOf(420, 500, 550, 650, 700, 750, 800).map { weight ->
        Font(
            resId = R.font.design_bricolage_grotesque,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

private fun style(weight: Int, size: TextUnit, line: TextUnit, spacing: TextUnit = 0.sp, breaks: LineBreak = LineBreak.Paragraph) =
    TextStyle(
        fontFamily = Bricolage,
        fontWeight = FontWeight(weight),
        fontSize = size,
        lineHeight = line,
        letterSpacing = spacing,
        lineBreak = breaks,
    )

/**
 * One face for everything, told apart by weight and size. Display is his name, headlines are the names of
 * the pages and what he says, titles are what a row or a card is about, bodies explain it, and labels are on
 * things to press.
 */
internal val DeckardTypography = Typography(
    displayLarge = style(800, 48.sp, 50.sp, (-1.4).sp, LineBreak.Heading),
    displayMedium = style(800, 44.sp, 46.sp, (-1.2).sp, LineBreak.Heading),
    displaySmall = style(800, 40.sp, 42.sp, (-1.1).sp, LineBreak.Heading),
    headlineLarge = style(800, 38.sp, 40.sp, (-1).sp, LineBreak.Heading),
    headlineMedium = style(750, 24.sp, 28.sp, (-0.4).sp, LineBreak.Heading),
    headlineSmall = style(700, 18.5.sp, 22.5.sp, breaks = LineBreak.Heading),
    titleLarge = style(750, 19.sp, 24.sp, breaks = LineBreak.Heading),
    titleMedium = style(650, 17.5.sp, 22.sp),
    titleSmall = style(550, 16.5.sp, 21.sp),
    bodyLarge = style(500, 17.sp, 22.sp),
    bodyMedium = style(420, 14.5.sp, 19.sp),
    bodySmall = style(420, 13.5.sp, 18.sp),
    labelLarge = style(700, 18.5.sp, 22.sp),
    labelMedium = style(700, 15.sp, 19.sp),
    labelSmall = style(650, 14.sp, 18.sp),
)
