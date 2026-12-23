package com.costafotiadis.design.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color

data class StampInks(val ai: Color, val assisted: Color, val human: Color)

val MaterialTheme.stampInks: StampInks get() = StampInks(Color(0xFFD93A1E), Color(0xFFB5791A), Color(0xFF1B7A57))
