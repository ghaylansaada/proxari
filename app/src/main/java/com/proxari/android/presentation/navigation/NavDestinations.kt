package com.proxari.android.presentation.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.proxari.android.MainActivity
import com.proxari.android.domain.model.AppConfig

/**
 * Single source of truth for bottom-nav destinations: stable route id, human label, and toolbar icon.
 *
 * [BottomNav] and [MainActivity] consume the same instances so tabs and the back stack never drift apart.
 *
 * @property route String key used when selecting the current tab (not a deep-link URI).
 * @property label Short title shown on the navigation bar.
 * @property icon [ImageVector] drawn in the tab slot.
 */
sealed class Screen(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    /** Primary status and control surface for the proxy service. */
    data object Dashboard : Screen(route = "home", label = "Home", icon = Icons.Default.Home)

    /** Paged request, session, and event history. */
    data object Logs : Screen(route = "logs", label = "Logs", icon = Icons.AutoMirrored.Filled.List)

    /** Tunable [AppConfig] fields grouped by section. */
    data object Config : Screen(route = "config", label = "Config", icon = Icons.Default.Settings)

    companion object {
        /** Ordered list matching the visual left-to-right tabs in [BottomNav]. */
        val bottomNavItems: List<Screen> by lazy { listOf(Dashboard, Logs, Config) }
    }
}
