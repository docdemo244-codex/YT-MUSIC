package com.ytmusic.app.ui.screens.search

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ytmusic.app.data.api.SearchFilter
import com.ytmusic.app.data.model.*
import com.ytmusic.app.ui.components.*
import com.ytmusic.app.ui.theme.*
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onSongClick: (Song) -> Unit,
    onArtistClick: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: SearchViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(YTMusicBackground)
            .statusBarsPadding()
    ) {
        // Search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, "Volver", tint = YTMusicOnSurface)
            }

            OutlinedTextField(
                value = uiState.query,
                onValueChange = { viewModel.onQueryChange(it) },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                placeholder = {
                    Text(
                        "Canciones, álbumes, artistas",
                        color = YTMusicOnSurfaceVariant
                    )
                },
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
                shape = RoundedCornerShape(50),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        viewModel.search()
                    }
                ),
                trailingIcon = {
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, "Limpiar", tint = YTMusicOnSurfaceVariant)
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.width(4.dp))
        }

        // Filter tabs
        if (uiState.query.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                val filters = listOf(
                    "Todo" to SearchFilter.ALL,
                    "Canciones" to SearchFilter.SONGS,
                    "Vídeos" to SearchFilter.VIDEOS,
                    "Álbumes" to SearchFilter.ALBUMS,
                    "Artistas" to SearchFilter.ARTISTS,
                    "Playlists" to SearchFilter.PLAYLISTS
                )
                items(filters) { (label, filter) ->
                    FilterChip(
                        label = label,
                        selected = uiState.activeFilter == filter,
                        onClick = { viewModel.setFilter(filter) }
                    )
                }
            }
        }

        HorizontalDivider(color = YTMusicDivider, thickness = 0.5.dp)

        when {
            uiState.query.isEmpty() -> SearchEmptyState()

            uiState.isLoading -> {
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(8) { SongRowSkeleton() }
                }
            }

            uiState.results.songs.isEmpty() && uiState.hasSearched -> {
                EmptyResults(query = uiState.query)
            }

            else -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 160.dp)) {
                    if (uiState.suggestions.isNotEmpty() && !uiState.hasSearched) {
                        item {
                            SuggestionsListInline(
                                suggestions = uiState.suggestions,
                                onSuggestionClick = {
                                    viewModel.onQueryChange(it)
                                    focusManager.clearFocus()
                                    viewModel.search()
                                }
                            )
                        }
                    }
                    if (uiState.results.songs.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Canciones")
                        }
                        items(uiState.results.songs, key = { it.videoId }) { song ->
                            SongRow(
                                song = song,
                                onClick = { onSongClick(song) },
                                onArtistClick = { artist ->
                                    val idOrName = artist.id ?: artist.name
                                    if (idOrName.isNotEmpty()) {
                                        onArtistClick(idOrName)
                                    }
                                },
                                onMoreClick = { /* bottom sheet */ }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionsListInline(
    suggestions: List<String>,
    onSuggestionClick: (String) -> Unit
) {
    Column {
        suggestions.forEach { suggestion ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSuggestionClick(suggestion) }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(Icons.Rounded.Search, null, tint = YTMusicOnSurfaceVariant, modifier = Modifier.size(20.dp))
                Text(
                    text = suggestion,
                    style = MaterialTheme.typography.bodyMedium,
                    color = YTMusicOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Rounded.NorthWest, null, tint = YTMusicOnSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun SearchEmptyState() {
    val categories = listOf(
        "Top 100" to YTMusicRed,
        "Pop" to Color(0xFF1DB954),
        "Rock" to Color(0xFFFF6B35),
        "Hip-Hop" to Color(0xFFFF3CAC),
        "Electrónica" to Color(0xFF784BA0),
        "Latina" to Color(0xFFFF8C00),
        "Reggaeton" to Color(0xFF00B4D8),
        "Baladas" to Color(0xFF6C757D),
        "Metal" to Color(0xFF343A40),
        "R&B" to Color(0xFF6F42C1)
    )
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Explorar géneros", style = MaterialTheme.typography.titleMedium, color = YTMusicOnSurface)
        Spacer(modifier = Modifier.height(12.dp))
        val chunked = categories.chunked(2)
        chunked.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { (name, color) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(color)
                            .clickable { },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EmptyResults(query: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.SearchOff, null, tint = YTMusicOnSurfaceVariant, modifier = Modifier.size(64.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "Sin resultados para \"$query\"",
            style = MaterialTheme.typography.bodyLarge,
            color = YTMusicOnSurface
        )
        Text(
            "Verifica la ortografía o prueba con términos más generales",
            style = MaterialTheme.typography.bodySmall,
            color = YTMusicOnSurfaceVariant
        )
    }
}

private val RoundedCornerShape_50 = RoundedCornerShape(50)
