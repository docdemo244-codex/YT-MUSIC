package com.ytmusic.app.ui.screens.home

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ytmusic.app.data.model.*
import com.ytmusic.app.ui.components.*
import com.ytmusic.app.ui.theme.*
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onSongClick: (Song) -> Unit,
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit,
    viewModel: HomeViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var pullDistance by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(YTMusicBackground)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(uiState.isRefreshing, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (pullDistance > 72f && !uiState.isRefreshing) {
                                viewModel.loadHome(refresh = true)
                            }
                            pullDistance = 0f
                        },
                        onDragCancel = { pullDistance = 0f }
                    ) { _, dragAmount ->
                        val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                        if (atTop && dragAmount > 0f) {
                            pullDistance += dragAmount
                        }
                    }
                },
            contentPadding = PaddingValues(bottom = 160.dp)
        ) {
            // Top bar
            item {
                HomeTopBar(
                    onSearchClick = onSearchClick,
                    onProfileClick = onProfileClick
                )
            }
            if (uiState.isRefreshing) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = YTMusicRed,
                        trackColor = Color.Transparent
                    )
                }
            }

            // Quick access chips
            item {
                QuickAccessRow(
                    chips = listOf("Para ti", "Recientes", "Gustados", "Chile", "Nuevo", "Descubrir"),
                    selectedChip = uiState.selectedFilter,
                    onChipSelected = { viewModel.setFilter(it) }
                )
            }
            
            // Error Display
            if (uiState.error != null) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "Error de conexión",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                uiState.error!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Quick picks grid
            if (uiState.quickPicks.isNotEmpty()) {
                item {
                    SectionHeader(title = "Selección rápida", onSeeAll = null)
                }
                item {
                    QuickPicksGrid(
                        songs = uiState.quickPicks,
                        onSongClick = onSongClick
                    )
                }
            }

            // Dynamic sections from InnerTube home feed
            when (val state = uiState.sectionsState) {
                is HomeUiState.SectionsState.Loading -> {
                    items(3) { HomeSectionSkeleton() }
                }
                is HomeUiState.SectionsState.Success -> {
                    state.sections.forEach { section ->
                        item { SectionHeader(title = section.title) }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(section.contents.filterIsInstance<Song>()) { song ->
                                    MusicCard(
                                        title = song.title,
                                        subtitle = song.artistsText,
                                        thumbnailUrl = song.thumbnailUrl,
                                        onClick = { onSongClick(song) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
                is HomeUiState.SectionsState.Error -> {
                    item {
                        ErrorState(
                            message = state.message,
                            onRetry = { viewModel.loadHome() }
                        )
                    }
                }
                is HomeUiState.SectionsState.Empty -> {
                    item {
                        ErrorState(
                            message = "No hay recomendaciones todavia. Reproduce o marca canciones para personalizar el inicio.",
                            onRetry = { viewModel.loadHome() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // YT Music logo text
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(YTMusicRed),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "Music",
                style = MaterialTheme.typography.titleLarge,
                color = YTMusicOnSurface,
                fontWeight = FontWeight.Bold
            )
        }

        Row {
            IconButton(onClick = onSearchClick) {
                Icon(Icons.Rounded.Search, "Buscar", tint = YTMusicOnSurface)
            }
            IconButton(onClick = onProfileClick) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(YTMusicCard),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Person, "Perfil", tint = YTMusicOnSurface, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun QuickAccessRow(
    chips: List<String>,
    selectedChip: String?,
    onChipSelected: (String) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(chips) { chip ->
            FilterChip(
                label = chip,
                selected = selectedChip == chip,
                onClick = { onChipSelected(chip) }
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun QuickPicksGrid(
    songs: List<Song>,
    onSongClick: (Song) -> Unit
) {
    LazyHorizontalGrid(
        rows = GridCells.Fixed(4),
        modifier = Modifier.height(220.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items(songs.take(12)) { song ->
            QuickPickItem(song = song, onClick = { onSongClick(song) })
        }
    }
}

@Composable
private fun QuickPickItem(song: Song, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .width(200.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(YTMusicCard)
            .clickable { onClick() }
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = song.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.labelMedium,
            color = YTMusicOnSurface,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun HomeSectionSkeleton() {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        ShimmerBox(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(0.4f).height(18.dp))
        Spacer(modifier = Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(4) {
                Column {
                    ShimmerBox(modifier = Modifier.size(160.dp).clip(RoundedCornerShape(8.dp)))
                    Spacer(modifier = Modifier.height(6.dp))
                    ShimmerBox(modifier = Modifier.width(120.dp).height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.ErrorOutline, null, tint = YTMusicOnSurfaceVariant, modifier = Modifier.size(48.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(message, color = YTMusicOnSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = YTMusicRed)) {
            Text("Reintentar")
        }
    }
}
