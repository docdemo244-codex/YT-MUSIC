package com.ytmusic.app.ui.screens.artist

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.ui.components.MusicCard
import com.ytmusic.app.ui.components.SectionHeader
import com.ytmusic.app.ui.components.SongRow
import com.ytmusic.app.ui.components.SongRowSkeleton
import com.ytmusic.app.ui.theme.*
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistDetailScreen(
    artistIdOrName: String,
    onSongClick: (Song) -> Unit,
    onArtistClick: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: ArtistDetailViewModel = koinViewModel { parametersOf(artistIdOrName) }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showBioDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(YTMusicBackground)
    ) {
        when {
            uiState.isLoading -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header skeleton
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .background(YTMusicCard)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item { SectionHeader(title = "Canciones populares") }
                        items(5) { SongRowSkeleton() }
                    }
                }
            }

            uiState.error != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = YTMusicRed,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = uiState.error ?: "Ocurrió un error",
                        style = MaterialTheme.typography.bodyLarge,
                        color = YTMusicOnSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { viewModel.loadArtist() },
                        colors = ButtonDefaults.buttonColors(containerColor = YTMusicRed)
                    ) {
                        Text("Reintentar", color = Color.White)
                    }
                }
            }

            uiState.artistDetails != null -> {
                val details = uiState.artistDetails!!

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    // 1. Header Banner
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                        ) {
                            // Immersive Banner
                            AsyncImage(
                                model = details.bannerUrl?.ifEmpty { details.thumbnailUrl },
                                contentDescription = details.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Gradient Scrim
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.4f),
                                                Color.Transparent,
                                                YTMusicBackground.copy(alpha = 0.9f),
                                                YTMusicBackground
                                            )
                                        )
                                    )
                            )

                            // Header details
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 20.dp, vertical = 16.dp)
                            ) {
                                Text(
                                    text = details.name,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    lineHeight = 38.sp
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Play radio button
                                    Button(
                                        onClick = {
                                            if (details.topSongs.isNotEmpty()) {
                                                onSongClick(details.topSongs.first())
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                        modifier = Modifier.height(36.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Mix de radio", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }

                                    // Info button for Bio description
                                    if (!details.description.isNullOrBlank()) {
                                        IconButton(
                                            onClick = { showBioDialog = true },
                                            colors = IconButtonDefaults.iconButtonColors(containerColor = YTMusicCard.copy(alpha = 0.5f)),
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Rounded.Info, "Información", tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Popular Songs Section
                    if (details.topSongs.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Canciones populares")
                        }
                        items(details.topSongs.take(8), key = { it.videoId }) { song ->
                            SongRow(
                                song = song,
                                onClick = { onSongClick(song) },
                                onMoreClick = { /* bottom sheet */ }
                            )
                        }
                    }

                    // 3. Albums Section
                    if (details.albums.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Álbumes")
                        }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(details.albums, key = { it.id ?: "" }) { album ->
                                    MusicCard(
                                        title = album.name,
                                        subtitle = album.year ?: "",
                                        thumbnailUrl = album.thumbnailUrl,
                                        onClick = { /* navigate to album */ }
                                    )
                                }
                            }
                        }
                    }

                    // 4. Singles Section
                    if (details.singles.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Sencillos y EPs")
                        }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(details.singles, key = { it.id ?: "" }) { single ->
                                    MusicCard(
                                        title = single.name,
                                        subtitle = single.year ?: "",
                                        thumbnailUrl = single.thumbnailUrl,
                                        onClick = { /* navigate to single */ }
                                    )
                                }
                            }
                        }
                    }

                    // 5. Similar Artists (Circular avatars)
                    if (details.similarArtists.isNotEmpty()) {
                        item {
                            SectionHeader(title = "A los fans también les gusta")
                        }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(details.similarArtists, key = { it.id ?: "" }) { similar ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(100.dp)
                                            .clickable { similar.id?.let { onArtistClick(it) } }
                                    ) {
                                        AsyncImage(
                                            model = similar.thumbnailUrl,
                                            contentDescription = similar.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(80.dp)
                                                .clip(CircleShape)
                                                .background(YTMusicCard)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = similar.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = YTMusicOnSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Back Button
        IconButton(
            onClick = onBack,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = Color.Black.copy(alpha = 0.5f),
                contentColor = Color.White
            ),
            modifier = Modifier
                .statusBarsPadding()
                .padding(16.dp)
                .align(Alignment.TopStart)
        ) {
            Icon(Icons.Rounded.ArrowBack, "Volver")
        }
    }

    // Artist Biography Dialog
    if (showBioDialog && uiState.artistDetails?.description != null) {
        AlertDialog(
            onDismissRequest = { showBioDialog = false },
            title = {
                Text(
                    "Acerca de ${uiState.artistDetails!!.name}",
                    fontWeight = FontWeight.Bold,
                    color = YTMusicOnSurface
                )
            },
            text = {
                Box(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .maxHeightIn(max = 300.dp)
                ) {
                    Text(
                        text = uiState.artistDetails!!.description!!,
                        color = YTMusicOnSurfaceVariant,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showBioDialog = false }) {
                    Text("Cerrar", color = YTMusicRed)
                }
            },
            containerColor = YTMusicSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

// Utility to limit Dialog height dynamically
@Composable
private fun Modifier.maxHeightIn(max: androidx.compose.ui.unit.Dp) = this.then(
    Modifier.heightIn(max = max)
)
