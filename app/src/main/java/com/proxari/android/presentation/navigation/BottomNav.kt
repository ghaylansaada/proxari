package com.proxari.android.presentation.navigation

import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/**
 * Material3 [NavigationBar] bound to [Screen.bottomNavItems].
 *
 * Ignores re-selection of the current route so parent state is not spammed.
 *
 * @param selectedRoute [Screen.route] of the active tab.
 * @param onTabSelected Invoked when the user switches to another [Screen]; not called when tapping the current tab.
 */
@Composable
fun BottomNav(
    selectedRoute: String,
    onTabSelected: (Screen) -> Unit,
) {
    NavigationBar {
        Screen.bottomNavItems.forEach { screen ->
            NavigationBarItem(
                selected = selectedRoute == screen.route,
                onClick = {
                    if (selectedRoute != screen.route) {
                        onTabSelected(screen)
                    }
                },
                icon = { Icon(screen.icon, contentDescription = null) },
                label = { Text(screen.label) },
            )
        }
    }
}
