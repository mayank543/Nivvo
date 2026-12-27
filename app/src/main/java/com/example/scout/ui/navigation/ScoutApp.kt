package com.example.scout.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.scout.ui.home.HomeScreen
import com.example.scout.ui.intelligence.PriceIntelligenceScreen
import com.example.scout.ui.settings.SettingsScreen
import com.example.scout.ui.theme.ScoutTheme
import com.example.scout.ui.wishlist.WishlistScreen

@Composable
fun ScoutApp(
    navController: NavHostController = rememberNavController()
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                ScoutDestination.entries.forEach { destination ->
                    val selected = if (currentDestination == null) {
                        destination == ScoutDestination.HOME
                    } else {
                        currentDestination.hierarchy.any { it.route == destination.route }
                    }
                    val label = stringResource(destination.labelRes)
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateToTopLevel(navController, destination) },
                        icon = {
                            Icon(
                                painter = painterResource(
                                    if (selected) destination.selectedIconRes else destination.unselectedIconRes
                                ),
                                contentDescription = label
                            )
                        },
                        label = { Text(text = label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ScoutDestination.HOME.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            composable(ScoutDestination.HOME.route) {
                HomeScreen(
                    onOpenWishlist = {
                        navigateToTopLevel(navController, ScoutDestination.WISHLIST)
                    }
                )
            }
            composable(ScoutDestination.WISHLIST.route) {
                WishlistScreen()
            }
            composable(ScoutDestination.INTELLIGENCE.route) {
                PriceIntelligenceScreen()
            }
            composable(ScoutDestination.SETTINGS.route) {
                SettingsScreen()
            }
        }
    }
}

private fun navigateToTopLevel(
    navController: NavHostController,
    destination: ScoutDestination
) {
    navController.navigate(destination.route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Preview(showBackground = true)
@Composable
private fun ScoutAppPreview() {
    ScoutTheme(dynamicColor = false) {
        ScoutApp()
    }
}
