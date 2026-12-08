package com.proxari.android.presentation.theme

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Single place for **interactive** and **surface** styling so screens don’t mix ad-hoc [Color] tokens.
 *
 * **Chrome** (top / bottom bars): dark [MaterialTheme.colorScheme.surface], light content — no primary fill.
 * **Controls** (buttons, chips, icon accents): **primary** (amber), **error** (stop / failures), **tertiary** (periwinkle accents).
 */
object SunRiseStyle {

    @Composable
    fun cardElevatedColors() = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
    )

    @Composable
    fun cardMessageColors(isError: Boolean) = CardDefaults.cardColors(
        containerColor = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isError) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
    )

    @Composable
    fun primaryButtonColors() = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    )

    @Composable
    fun dangerButtonColors() = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.error,
        contentColor = MaterialTheme.colorScheme.onError,
    )

    @Composable
    fun outlinedButtonColors() = ButtonDefaults.outlinedButtonColors(
        contentColor = MaterialTheme.colorScheme.primary,
    )

    @Composable
    fun textButtonColors() = ButtonDefaults.textButtonColors(
        contentColor = MaterialTheme.colorScheme.primary,
    )

    @Composable
    fun iconButtonAccentColors() = IconButtonDefaults.iconButtonColors(
        contentColor = MaterialTheme.colorScheme.primary,
    )

    @Composable
    fun navigationBarItemColors() = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    @Composable
    fun filterChipColors() = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    /** Status dot / label: positive. */
    @Composable
    fun statusOk(): Color = Green400

    /** Status dot / label: negative (same hue as [MaterialTheme.colorScheme.error]). */
    @Composable
    fun statusBad(): Color = MaterialTheme.colorScheme.error

    /** Dashboard stat accents — four distinct roles on one palette. */
    @Composable
    fun statSessions(): Color = MaterialTheme.colorScheme.tertiary

    @Composable
    fun statConnect(): Color = MaterialTheme.colorScheme.primary

    @Composable
    fun statFailed(): Color = MaterialTheme.colorScheme.error

    @Composable
    fun statRotation(): Color = Green400
}
