package com.example.scout.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.scout.R

enum class ScoutDestination(
    val route: String,
    @StringRes val labelRes: Int,
    @DrawableRes val selectedIconRes: Int,
    @DrawableRes val unselectedIconRes: Int
) {
    HOME(
        route = "home",
        labelRes = R.string.nav_home,
        selectedIconRes = R.drawable.ic_nav_home,
        unselectedIconRes = R.drawable.ic_nav_home_outline
    ),
    WISHLIST(
        route = "wishlist",
        labelRes = R.string.nav_wishlist,
        selectedIconRes = R.drawable.ic_nav_wishlist,
        unselectedIconRes = R.drawable.ic_nav_wishlist_outline
    ),
    INTELLIGENCE(
        route = "intelligence",
        labelRes = R.string.nav_intelligence,
        selectedIconRes = R.drawable.ic_nav_intelligence,
        unselectedIconRes = R.drawable.ic_nav_intelligence
    ),
    SETTINGS(
        route = "settings",
        labelRes = R.string.nav_settings,
        selectedIconRes = R.drawable.ic_nav_settings,
        unselectedIconRes = R.drawable.ic_nav_settings_outline
    )
}
