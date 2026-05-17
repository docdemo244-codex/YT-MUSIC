package com.ytmusic.app.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ytmusic.app.data.model.Playlist
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.ui.components.FilterChip
import com.ytmusic.app.ui.components.SongRow
import com.ytmusic.app.ui.theme.YTMusicBackground
import com.ytmusic.app.ui.theme.YTMusicCard
import com.ytmusic.app.ui.theme.YTMusicDivider
import com.ytmusic.app.ui.theme.YTMusicOnSurface
import com.ytmusic.app.ui.theme.YTMusicOnSurfaceVariant
import com.ytmusic.app.ui.theme.YTMusicRed
import org.koin.androidx.compose.koinViewModel

@Composable
fun LibraryScreen(
    onSongClick: (Song) -> Unit,
    onArtistClick: (String) -> Unit,
    onSignIn: () -> Unit,
    viewModel: LibraryViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedPlaylist = uiState.selectedPlaylist
    var searchOpen by remember { mutableStateOf(false) }

    if (uiState.detailFilter != null || selectedPlaylist != null) {
        LibraryDetailScreen(
            uiState = uiState,
            onBack = { if (selectedPlaylist != null) viewModel.closePlaylist() else viewModel.closeSection() },
            onSongClick = onSongClick,
            onArtistClick = onArtistClick,
            onPlaylistClick = { viewModel.openPlaylist(it) }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(YTMusicBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Biblioteca",
                style = MaterialTheme.typography.headlineMedium,
                color = YTMusicOnSurface,
                fontWeight = FontWeight.Bold
            )
            Row {
                if (uiState.isLoggedIn) {
                    IconButton(onClick = { viewModel.refreshFromAccount() }) {
                        if (uiState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = YTMusicRed
                            )
                        } else {
                            Icon(Icons.Rounded.Sync, "Sincronizar", tint = YTMusicOnSurface)
                        }
                    }
                }
                IconButton(onClick = { searchOpen = !searchOpen }) {
                    Icon(Icons.Rounded.Search, "Buscar en biblioteca", tint = YTMusicOnSurface)
                }
                IconButton(onClick = { viewModel.toggleCompact() }) {
                    Icon(
                        if (uiState.compact) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                        "Vista",
                        tint = YTMusicOnSurface
                    )
                }
            }
        }

        if (searchOpen) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = { viewModel.setQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("Buscar en tu biblioteca") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = YTMusicRed,
                    unfocusedBorderColor = YTMusicDivider,
                    focusedTextColor = YTMusicOnSurface,
                    unfocusedTextColor = YTMusicOnSurface,
                    cursorColor = YTMusicRed,
                    focusedContainerColor = YTMusicCard,
                    unfocusedContainerColor = YTMusicCard
                ),
                shape = RoundedCornerShape(24.dp)
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            items(LibraryFilter.values()) { filter ->
                FilterChip(
                    label = filter.label,
                    selected = uiState.selectedFilter == filter,
                    onClick = { viewModel.openSection(filter) }
                )
            }
        }

        HorizontalDivider(color = YTMusicDivider, thickness = 0.5.dp)

        LazyColumn(
            contentPadding = PaddingValues(bottom = 160.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Column {
                    LibraryQuickItem(
                        icon = Icons.Rounded.Favorite,
                        iconBg = YTMusicRed,
                        title = "Tus me gusta",
                        subtitle = "${uiState.favorites.size} canciones",
                        selected = uiState.selectedFilter == LibraryFilter.FAVORITES,
                        onClick = { viewModel.openSection(LibraryFilter.FAVORITES) }
                    )
                    LibraryQuickItem(
                        icon = Icons.Rounded.Download,
                        iconBg = Color(0xFF1DB954),
                        title = "Descargas",
                        subtitle = "${uiState.downloads.size} sin conexion",
                        selected = uiState.selectedFilter == LibraryFilter.DOWNLOADS,
                        onClick = { viewModel.openSection(LibraryFilter.DOWNLOADS) }
                    )
                    LibraryQuickItem(
                        icon = Icons.Rounded.History,
                        iconBg = Color(0xFF0078D7),
                        title = "Historial",
                        subtitle = "${uiState.history.size} recientes",
                        selected = uiState.selectedFilter == LibraryFilter.HISTORY,
                        onClick = { viewModel.openSection(LibraryFilter.HISTORY) }
                    )
                    LibraryQuickItem(
                        icon = Icons.Rounded.PlaylistPlay,
                        iconBg = Color(0xFF8E24AA),
                        title = "Playlists",
                        subtitle = "${uiState.accountPlaylists.size} de tu cuenta",
                        selected = uiState.selectedFilter == LibraryFilter.PLAYLISTS,
                        onClick = { viewModel.openSection(LibraryFilter.PLAYLISTS) }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = YTMusicDivider, thickness = 0.5.dp)
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (!uiState.isLoggedIn) {
                item {
                    LibrarySignInBanner(onSignIn = onSignIn)
                }
            } else if (uiState.syncMessage != null) {
                item {
                    Text(
                        text = uiState.syncMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = YTMusicOnSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(YTMusicCard),
            contentAlignment = Alignment.Center
        ) {
            if (playlist.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = playlist.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.PlaylistPlay, null, tint = YTMusicOnSurfaceVariant)
            }
        }
        Spacer(modifier = Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                playlist.title,
                style = MaterialTheme.typography.bodyMedium,
                color = YTMusicOnSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                playlist.author ?: "Playlist",
                style = MaterialTheme.typography.bodySmall,
                color = YTMusicOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LibraryDetailScreen(
    uiState: LibraryUiState,
    onBack: () -> Unit,
    onSongClick: (Song) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (Playlist) -> Unit
) {
    val selectedPlaylist = uiState.selectedPlaylist
    val title = selectedPlaylist?.title ?: uiState.detailFilter?.label ?: "Biblioteca"
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(YTMusicBackground),
        contentPadding = PaddingValues(bottom = 160.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, "Volver", tint = YTMusicOnSurface)
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = YTMusicOnSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (uiState.detailFilter == LibraryFilter.PLAYLISTS && selectedPlaylist == null) {
            if (uiState.accountPlaylists.isEmpty()) {
                item { EmptyLibraryState(LibraryFilter.PLAYLISTS) }
            } else {
                items(uiState.accountPlaylists, key = { it.id }) { playlist ->
                    PlaylistRow(playlist = playlist, onClick = { onPlaylistClick(playlist) })
                }
            }
        } else if (uiState.isPlaylistLoading) {
            items(8) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = YTMusicRed)
                    Spacer(modifier = Modifier.size(12.dp))
                    Text("Cargando", color = YTMusicOnSurfaceVariant)
                }
            }
        } else if (uiState.visibleSongs.isEmpty()) {
            item { EmptyLibraryState(uiState.detailFilter ?: uiState.selectedFilter) }
        } else {
            items(uiState.visibleSongs, key = { it.videoId }) { song ->
                SongRow(
                    song = song,
                    onClick = { onSongClick(song) },
                    onArtistClick = { artist ->
                        val idOrName = artist.id ?: artist.name
                        if (idOrName.isNotEmpty()) {
                            onArtistClick(idOrName)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun LibraryQuickItem(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) YTMusicRed.copy(alpha = 0.10f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
        Spacer(modifier = Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = YTMusicOnSurface,
                fontWeight = FontWeight.Medium
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = YTMusicOnSurfaceVariant
            )
        }
    }
}

@Composable
private fun LibrarySignInBanner(onSignIn: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(YTMusicCard)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.AccountCircle, null, tint = YTMusicOnSurfaceVariant, modifier = Modifier.size(42.dp))
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            "Conecta tu sesion de YouTube Music",
            style = MaterialTheme.typography.titleSmall,
            color = YTMusicOnSurface,
            fontWeight = FontWeight.Medium
        )
        Text(
            "Activa feed y recomendaciones con tu cuenta.",
            style = MaterialTheme.typography.bodySmall,
            color = YTMusicOnSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onSignIn,
            colors = ButtonDefaults.buttonColors(containerColor = YTMusicRed),
            shape = RoundedCornerShape(28.dp)
        ) {
            Icon(Icons.Rounded.LibraryMusic, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text("Iniciar sesion")
        }
    }
}

@Composable
private fun EmptyLibraryState(filter: LibraryFilter) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.LibraryMusic, null, tint = YTMusicOnSurfaceVariant, modifier = Modifier.size(48.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            when (filter) {
                LibraryFilter.FAVORITES -> "Aun no tienes canciones con me gusta"
                LibraryFilter.DOWNLOADS -> "No hay descargas guardadas"
                LibraryFilter.HISTORY -> "Tu historial aparecera al reproducir canciones"
                LibraryFilter.PLAYLISTS -> "No se encontraron playlists de tu cuenta"
                LibraryFilter.ALL -> "Tu biblioteca local esta vacia"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = YTMusicOnSurfaceVariant
        )
    }
}
