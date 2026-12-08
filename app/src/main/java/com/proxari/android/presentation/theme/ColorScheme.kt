package com.proxari.android.presentation.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Material 3 **Midnight Horizon** with full container roles so chips, tonal surfaces, and nav indicators
 * stay on-palette. Chrome (app bar / nav) stays **surface**; **primary** is reserved for bright CTAs and accents.
 */
val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFDBA74),
    onPrimary = Color(0xFF431407),
    primaryContainer = Color(0xFF3D2E1A),
    onPrimaryContainer = Color(0xFFFDE68A),

    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F1115),
    secondaryContainer = Color(0xFF1E293B),
    onSecondaryContainer = Color(0xFFE2E8F0),

    tertiary = Color(0xFF818CF8),
    onTertiary = Color(0xFF0F1115),
    tertiaryContainer = Color(0xFF3730A3),
    onTertiaryContainer = Color(0xFFE0E7FF),

    background = BackgroundDark,
    onBackground = Color(0xFFF1F5F9),

    surface = SurfaceDark,
    onSurface = Color(0xFFE2E8F0),

    surfaceVariant = CardBackgroundDark,
    onSurfaceVariant = Color(0xFF94A3B8),

    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF262D38),

    error = Red400,
    onError = Color(0xFF2A0A10),
    errorContainer = Color(0xFF4C1D26),
    onErrorContainer = Color(0xFFFECDD3),
)
