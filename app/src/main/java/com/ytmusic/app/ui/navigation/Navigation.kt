package com.ytmusic.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Search : Screen("search")
    object Explore : Screen("explore")
    object Library : Screen("library")
    object Player : Screen("player")
    object Login : Screen("login")
    object ArtistDetail : Screen("artist/{artistId}") {
        fun createRoute(artistId: String) = "artist/$artistId"
    }
    object AlbumDetail : Screen("album/{albumId}") {
        fun createRoute(albumId: String) = "album/$albumId"
    }
    object PlaylistDetail : Screen("playlist/{playlistId}") {
        fun createRoute(playlistId: String) = "playlist/$playlistId"
    }
}

data class BottomNavItem(
    val screen: Screen,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val bottomNavItems = listOf(
    BottomNavItem(Screen.Home, "Inicio", Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavItem(Screen.Explore, "Explorar", Icons.Filled.Explore, Icons.Outlined.Explore),
    BottomNavItem(Screen.Library, "Biblioteca", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
)
