package com.ytmusic.app.ui.screens.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.ui.components.MusicCard
import com.ytmusic.app.ui.components.SectionHeader
import com.ytmusic.app.ui.components.ShimmerBox
import com.ytmusic.app.ui.components.SongRow
import com.ytmusic.app.ui.theme.YTMusicBackground
import com.ytmusic.app.ui.theme.YTMusicCard
import com.ytmusic.app.ui.theme.YTMusicOnSurface
import com.ytmusic.app.ui.theme.YTMusicOnSurfaceVariant
import com.ytmusic.app.ui.theme.YTMusicRed
import org.koin.androidx.compose.koinViewModel

data class GenreItem(
    val name: String,
    val query: String,
    val color: Color,
    val imageUrl: String
)

@Composable
fun ExploreScreen(
    onSongClick: (Song) -> Unit,
    onArtistClick: (String) -> Unit,
    viewModel: ExploreViewModel = koinViewModel()
) {
    val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
    val genres = remember {
        listOf(
            GenreItem("Pop", "pop hits 2026", Color(0xFFE91E63), "https://picsum.photos/seed/pop/300/200"),
            GenreItem("Hip-Hop", "hip hop hits 2026", Color(0xFFFF5722), "https://picsum.photos/seed/hiphop/300/200"),
            GenreItem("Rock", "rock latino exitos", Color(0xFF7E57C2), "https://picsum.photos/seed/rock/300/200"),
            GenreItem("Electronica", "electronica dance hits", Color(0xFF2196F3), "https://picsum.photos/seed/electronic/300/200"),
            GenreItem("Reggaeton", "reggaeton 2026", Color(0xFF2E7D32), "https://picsum.photos/seed/reggaeton/300/200"),
            GenreItem("Latina", "musica latina hits", Color(0xFFF57C00), "https://picsum.photos/seed/latina/300/200"),
            GenreItem("R&B/Soul", "rnb soul hits", Color(0xFF5E35B1), "https://picsum.photos/seed/rnb/300/200"),
            GenreItem("Nueva", "nuevos lanzamientos musica", Color(0xFF00838F), "https://picsum.photos/seed/new/300/200"),
            GenreItem("K-Pop", "kpop hits 2026", Color(0xFFC2185B), "https://picsum.photos/seed/kpop/300/200"),
            GenreItem("Metal", "metal hits", Color(0xFF455A64), "https://picsum.photos/seed/metal/300/200"),
            GenreItem("Jazz", "jazz moderno", Color(0xFF6D4C41), "https://picsum.photos/seed/jazz/300/200"),
            GenreItem("Clasica", "musica clasica popular", Color(0xFF00796B), "https://picsum.photos/seed/classical/300/200")
        )
    }

    uiState.selectedGenre?.let { genre ->
        ExploreGenreDetail(
            genre = genre,
            songs = uiState.genreSongs,
            isLoading = uiState.isGenreLoading,
            onBack = { viewModel.closeGenre() },
            onSongClick = onSongClick,
            onArtistClick = onArtistClick
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(YTMusicBackground),
        contentPadding = PaddingValues(bottom = 160.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Explorar",
                    style = MaterialTheme.typography.headlineMedium,
                    color = YTMusicOnSurface,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        item {
            ChartBanner(
                isLoading = uiState.isLoading,
                chartSongs = uiState.chartSongs,
                onClick = { uiState.chartSongs.firstOrNull()?.let(onSongClick) }
            )
        }

        item { SectionHeader(title = "Generos") }

        item {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                userScrollEnabled = false
            ) {
                items(genres) { genre ->
                    GenreCard(
                        genre = genre,
                        selected = uiState.selectedGenre?.name == genre.name,
                        onClick = { viewModel.selectGenre(genre) }
                    )
                }
            }
        }

        uiState.sections.forEach { section ->
            val songs = section.contents.filterIsInstance<Song>()
            if (songs.isNotEmpty()) {
                item { SectionHeader(title = section.title) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(songs, key = { it.videoId }) { song ->
                            MusicCard(
                                title = song.title,
                                subtitle = song.artistsText,
                                thumbnailUrl = song.thumbnailUrl,
                                onClick = { onSongClick(song) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreGenreDetail(
    genre: GenreItem,
    songs: List<Song>,
    isLoading: Boolean,
    onBack: () -> Unit,
    onSongClick: (Song) -> Unit,
    onArtistClick: (String) -> Unit
) {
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
                    genre.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = YTMusicOnSurface,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (isLoading) {
            items(8) { SongRowSkeletonLine() }
        } else {
            items(songs, key = { it.videoId }) { song ->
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
private fun ChartBanner(
    isLoading: Boolean,
    chartSongs: List<Song>,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(YTMusicRed)
            .clickable(enabled = chartSongs.isNotEmpty(), onClick = onClick)
    ) {
        if (isLoading) {
            ShimmerBox(modifier = Modifier.fillMaxSize())
            return@Box
        }

        AsyncImage(
            model = chartSongs.firstOrNull()?.thumbnailUrl ?: "https://picsum.photos/seed/charts/600/400",
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.42f }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            Text(
                "TOP CHILE",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(0.82f)
            )
            Text(
                "Charts",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(
                    Icons.Rounded.PlayArrow,
                    null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    " Escuchar ahora",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun GenreCard(
    genre: GenreItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(genre.color)
            .border(
                width = if (selected) 2.dp else 0.dp,
                color = if (selected) Color.White else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
    ) {
        AsyncImage(
            model = genre.imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.35f }
        )
        Text(
            text = genre.name,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
        )
    }
}

@Composable
private fun SongRowSkeletonLine() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShimmerBox(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(4.dp)))
        Spacer(modifier = Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            ShimmerBox(modifier = Modifier.fillMaxWidth(0.7f).height(14.dp))
            Spacer(modifier = Modifier.height(6.dp))
            ShimmerBox(modifier = Modifier.fillMaxWidth(0.45f).height(12.dp))
        }
    }
}
