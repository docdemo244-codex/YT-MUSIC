package com.ytmusic.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.*
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.ui.components.MiniPlayer
import com.ytmusic.app.ui.navigation.*
import com.ytmusic.app.ui.screens.explore.ExploreScreen
import com.ytmusic.app.ui.screens.home.HomeScreen
import com.ytmusic.app.ui.screens.library.LibraryScreen
import com.ytmusic.app.ui.screens.player.*
import com.ytmusic.app.ui.screens.search.SearchScreen
import com.ytmusic.app.ui.theme.*
import com.ytmusic.app.ui.screens.login.LoginScreen
import org.koin.androidx.compose.koinViewModel

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        
        // Request notification permission for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        enableEdgeToEdge()
        setContent {
            YTMusicTheme {
                YTMusicAppContent()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YTMusicAppContent() {
    val navController = rememberNavController()
    val playerViewModel: PlayerViewModel = koinViewModel()
    val playerState by playerViewModel.uiState.collectAsState()

    var isPlayerExpanded by remember { mutableStateOf(false) }
    var currentSong by remember { mutableStateOf<Song?>(null) }
    var lastBackPress by remember { mutableLongStateOf(0L) }
    val context = LocalContext.current

    fun navigateBackOrExit() {
        if (isPlayerExpanded) {
            isPlayerExpanded = false
            return
        }
        if (navController.previousBackStackEntry != null && navController.popBackStack()) return

        val now = System.currentTimeMillis()
        if (now - lastBackPress < 1_500L) {
            (context as? Activity)?.finish()
        } else {
            lastBackPress = now
            Toast.makeText(context, "Presiona otra vez para salir", Toast.LENGTH_SHORT).show()
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(Screen.Home.route) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BackHandler { navigateBackOrExit() }

    val onSongClick: (Song) -> Unit = { song ->
        currentSong = song
        playerViewModel.playSong(song)
        isPlayerExpanded = true
    }

    Box(modifier = Modifier.fillMaxSize().background(YTMusicBackground)) {
        // Main navigation
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                if (!isPlayerExpanded) {
                    Column {
                        // Mini player
                        AnimatedVisibility(
                            visible = playerState.currentSong != null,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut()
                        ) {
                            MiniPlayer(
                                song = playerState.currentSong,
                                isPlaying = playerState.isPlaying,
                                progress = playerState.progress,
                                onPlayPause = { playerViewModel.togglePlayPause() },
                                onSkipNext = { playerViewModel.skipNext() },
                                onClick = { isPlayerExpanded = true }
                            )
                        }

                        // Bottom Navigation Bar
                        NavigationBar(
                            containerColor = YTMusicSurface,
                            tonalElevation = 0.dp
                        ) {
                            val navBackStackEntry by navController.currentBackStackEntryAsState()
                            val currentDestination = navBackStackEntry?.destination

                            bottomNavItems.forEach { item ->
                                val selected = currentDestination?.hierarchy?.any { it.route == item.screen.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navigateTopLevel(item.screen.route)
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            item.label,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = YTMusicRed,
                                        selectedTextColor = YTMusicRed,
                                        unselectedIconColor = YTMusicOnSurfaceVariant,
                                        unselectedTextColor = YTMusicOnSurfaceVariant,
                                        indicatorColor = YTMusicRed.copy(alpha = 0.12f)
                                    )
                                )
                            }

                            // Search item
                            val isSearchSelected = currentDestination?.route == Screen.Search.route
                            NavigationBarItem(
                                selected = isSearchSelected,
                                onClick = {
                                    navController.navigate(Screen.Search.route) {
                                        launchSingleTop = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        if (isSearchSelected) Icons.Filled.Search else Icons.Outlined.Search,
                                        "Buscar"
                                    )
                                },
                                label = {
                                    Text(
                                        "Buscar",
                                        fontWeight = if (isSearchSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = YTMusicRed,
                                    selectedTextColor = YTMusicRed,
                                    unselectedIconColor = YTMusicOnSurfaceVariant,
                                    unselectedTextColor = YTMusicOnSurfaceVariant,
                                    indicatorColor = YTMusicRed.copy(alpha = 0.12f)
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Screen.Home.route,
                modifier = Modifier.padding(innerPadding),
                enterTransition = { fadeIn(tween(200)) },
                exitTransition = { fadeOut(tween(200)) }
            ) {
                composable(Screen.Home.route) {
                    HomeScreen(
                        onSongClick = onSongClick,
                        onSearchClick = {
                            navController.navigate(Screen.Search.route) {
                                launchSingleTop = true
                            }
                        },
                        onProfileClick = { navController.navigate(Screen.Login.route) }
                    )
                }
                composable(Screen.Search.route) {
                    SearchScreen(
                        onSongClick = onSongClick,
                        onArtistClick = { id ->
                            navController.navigate(Screen.ArtistDetail.createRoute(id))
                        },
                        onBack = { navigateBackOrExit() }
                    )
                }
                composable(Screen.Explore.route) {
                    ExploreScreen(
                        onSongClick = onSongClick,
                        onArtistClick = { id ->
                            navController.navigate(Screen.ArtistDetail.createRoute(id))
                        }
                    )
                }

                composable(Screen.Library.route) {
                    LibraryScreen(
                        onSongClick = onSongClick,
                        onArtistClick = { id ->
                            navController.navigate(Screen.ArtistDetail.createRoute(id))
                        },
                        onSignIn = { navController.navigate(Screen.Login.route) }
                    )
                }
                composable(Screen.Login.route) {
                    LoginScreen(
                        onBack = { navigateBackOrExit() },
                        onSignedIn = { navigateBackOrExit() }
                    )
                }
                composable(
                    route = Screen.ArtistDetail.route,
                    arguments = listOf(
                        navArgument("artistId") { type = NavType.StringType }
                    )
                ) { backStackEntry ->
                    val artistId = backStackEntry.arguments?.getString("artistId") ?: ""
                    com.ytmusic.app.ui.screens.artist.ArtistDetailScreen(
                        artistIdOrName = artistId,
                        onSongClick = onSongClick,
                        onArtistClick = { id ->
                            navController.navigate(Screen.ArtistDetail.createRoute(id)) {
                                launchSingleTop = true
                            }
                        },
                        onBack = { navigateBackOrExit() }
                    )
                }
            }
        }

        // Full-screen player overlay
        AnimatedVisibility(
            visible = isPlayerExpanded,
            enter = slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                initialOffsetY = { it }
            ) + fadeIn(),
            exit = slideOutVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                targetOffsetY = { it }
            ) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            PlayerScreen(
                onCollapse = { isPlayerExpanded = false },
                onArtistClick = { id ->
                    navController.navigate(Screen.ArtistDetail.createRoute(id)) {
                        launchSingleTop = true
                    }
                },
                viewModel = playerViewModel
            )
        }
    }
}
