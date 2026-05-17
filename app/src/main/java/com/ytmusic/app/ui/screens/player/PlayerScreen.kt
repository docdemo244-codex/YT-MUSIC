package com.ytmusic.app.ui.screens.player

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ytmusic.app.data.api.LyricsUtils
import com.ytmusic.app.data.model.*
import com.ytmusic.app.ui.theme.*
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    onCollapse: () -> Unit,
    onArtistClick: (String) -> Unit,
    viewModel: PlayerViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val song = uiState.currentSong ?: return

    var activeTab by remember { mutableStateOf(PlayerTab.Player) }
    var dragOffset by remember { mutableStateOf(0f) }

    val alpha by animateFloatAsState(
        targetValue = 1f - (dragOffset / 400f).coerceIn(0f, 1f),
        label = "alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .graphicsLayer { this.alpha = alpha }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragOffset > 120f) onCollapse()
                        else dragOffset = 0f
                    }
                ) { _, dragAmount ->
                    if (dragAmount > 0) dragOffset += dragAmount
                }
            }
    ) {
        AsyncImage(
            model = song.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(36.dp)
                .graphicsLayer {
                    scaleX = 1.18f
                    scaleY = 1.18f
                    this.alpha = 0.58f
                }
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.38f))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color(0xFF102433).copy(alpha = 0.64f),
                            Color.Black.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            PlayerTopBar(
                onCollapse = onCollapse
            )

            Box(modifier = Modifier.weight(1f)) {
                when (activeTab) {
                    PlayerTab.Player -> {
                        PlayerMainContent(
                            song = song,
                            uiState = uiState,
                            onPlayPause = { viewModel.togglePlayPause() },
                            onSkipPrev = { viewModel.skipPrevious() },
                            onSkipNext = { viewModel.skipNext() },
                            onSeek = { viewModel.seekTo(it) },
                            onShuffleToggle = { viewModel.toggleShuffle() },
                            onRepeatToggle = { viewModel.toggleRepeat() },
                            onLikeToggle = { viewModel.toggleFavorite() },
                            onDownload = { viewModel.toggleDownload() },
                            onCast = { viewModel.openCastSettings() },
                            onLyricsClick = { activeTab = PlayerTab.Lyrics },
                            onQueueClick = { activeTab = PlayerTab.Related },
                            onArtistClick = {
                                val artist = song.artists.firstOrNull()
                                val idOrName = artist?.id ?: artist?.name ?: song.artistsText
                                if (idOrName.isNotEmpty()) {
                                    onCollapse()
                                    onArtistClick(idOrName)
                                }
                            }
                        )
                    }
                    PlayerTab.Lyrics -> LyricsContent(
                        uiState = uiState,
                        onLineClick = { positionMs -> viewModel.seekToPosition(positionMs) }
                    )
                    PlayerTab.Related -> RelatedContent(
                        songs = uiState.queue,
                        onSongClick = { viewModel.playFromQueue(it) }
                    )
                    PlayerTab.Video -> VideoContent(song = song)
                }
            }
            PlayerBottomNav(activeTab = activeTab, onTabSelected = { activeTab = it })
        }
    }
}

@Composable
private fun PlayerTopBar(onCollapse: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onCollapse) {
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                "Minimizar",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Headphones, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text(
                    text = "Dispositivo",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    letterSpacing = 0.sp
                )
            }
        }
        IconButton(onClick = { }) {
            Icon(Icons.Rounded.MoreVert, "Opciones", tint = Color.White)
        }
    }
}

@Composable
private fun PlayerTabRow(
    activeTab: PlayerTab,
    onTabSelected: (PlayerTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        PlayerTab.values().forEach { tab ->
            val selected = tab == activeTab
            Column(
                modifier = Modifier
                    .clickable { onTabSelected(tab) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    tab.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.5f),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
                AnimatedVisibility(visible = selected) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.dp)
                            .background(YTMusicRed, RoundedCornerShape(1.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerMainContent(
    song: Song,
    uiState: PlayerUiState,
    onPlayPause: () -> Unit,
    onSkipPrev: () -> Unit,
    onSkipNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onLikeToggle: () -> Unit,
    onDownload: () -> Unit,
    onCast: () -> Unit,
    onLyricsClick: () -> Unit,
    onQueueClick: () -> Unit,
    onArtistClick: () -> Unit
) {
    val isCurrentSongDownloading = uiState.isDownloading && uiState.downloadVideoId == song.videoId

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        // Album art - big with subtle shadow
        val artScale by animateFloatAsState(
            targetValue = if (uiState.isPlaying) 1f else 0.88f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "art_scale"
        )
        Box(
            modifier = Modifier
                .weight(0.45f)
                .aspectRatio(1f)
                .graphicsLayer { scaleX = artScale; scaleY = artScale }
                .clip(RoundedCornerShape(12.dp))
        ) {
            AsyncImage(
                model = song.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Song info
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    song.artistsText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onArtistClick() }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        PlayerActionPills(
            song = song,
            uiState = uiState,
            isCurrentSongDownloading = isCurrentSongDownloading,
            onLikeToggle = onLikeToggle,
            onLyricsClick = onLyricsClick,
            onCast = onCast,
            onDownload = onDownload
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Progress bar
        Slider(
            value = uiState.progress,
            onValueChange = onSeek,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(uiState.positionFormatted, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(0.6f))
            Text(uiState.durationFormatted, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(0.6f))
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Shuffle
            IconButton(onClick = onShuffleToggle) {
                Icon(
                    Icons.Rounded.Shuffle,
                    "Aleatorio",
                    tint = if (uiState.isShuffled) YTMusicRed else Color.White.copy(0.7f),
                    modifier = Modifier.size(24.dp)
                )
            }

            // Previous
            IconButton(onClick = onSkipPrev, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "Anterior", tint = Color.White, modifier = Modifier.size(36.dp))
            }

            // Play/Pause — big button
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable { onPlayPause() },
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = uiState.isPlaying,
                    transitionSpec = { scaleIn(tween(150)) togetherWith scaleOut(tween(150)) },
                    label = "play_pause"
                ) { playing ->
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (playing) "Pausar" else "Reproducir",
                        tint = Color.Black,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            // Next
            IconButton(onClick = onSkipNext, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipNext, "Siguiente", tint = Color.White, modifier = Modifier.size(36.dp))
            }

            // Repeat
            IconButton(onClick = onRepeatToggle) {
                Icon(
                    when (uiState.repeatMode) {
                        RepeatMode.OFF -> Icons.Rounded.Repeat
                        RepeatMode.ALL -> Icons.Rounded.Repeat
                        RepeatMode.ONE -> Icons.Rounded.RepeatOne
                    },
                    "Repetir",
                    tint = if (uiState.repeatMode != RepeatMode.OFF) YTMusicRed else Color.White.copy(0.7f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        if (!isCurrentSongDownloading && uiState.downloadError != null) {
            Text(
                text = uiState.downloadError,
                style = MaterialTheme.typography.labelSmall,
                color = YTMusicRed
            )
        }

        if (uiState.playbackError != null) {
            Text(
                text = uiState.playbackError,
                style = MaterialTheme.typography.labelSmall,
                color = YTMusicRed,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(2.dp))
    }
}

@Composable
private fun PlayerActionPills(
    song: Song,
    uiState: PlayerUiState,
    isCurrentSongDownloading: Boolean,
    onLikeToggle: () -> Unit,
    onLyricsClick: () -> Unit,
    onCast: () -> Unit,
    onDownload: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ActionPill(
            modifier = Modifier.weight(1f),
            selected = uiState.isLiked,
            onClick = onLikeToggle
        ) {
            Icon(
                if (uiState.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                "Me gusta",
                tint = if (uiState.isLiked) Color.White else Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(19.dp)
            )
        }
        ActionPill(modifier = Modifier.weight(1f), onClick = onLyricsClick) {
            Icon(Icons.Rounded.ChatBubbleOutline, "Letras", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(19.dp))
        }
        ActionPill(modifier = Modifier.weight(1f), onClick = onCast) {
            Icon(Icons.Rounded.Cast, "Transmitir", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(19.dp))
        }
        ActionPill(
            modifier = Modifier.weight(1f),
            selected = song.isDownloaded,
            onClick = onDownload
        ) {
            if (isCurrentSongDownloading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            } else {
                Icon(
                    if (song.isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                    "Descargar",
                    tint = if (song.isDownloaded) Color.White else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun ActionPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.14f))
            .clickable { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun LyricsContent(
    uiState: PlayerUiState,
    onLineClick: (Long) -> Unit
) {
    val lyrics = uiState.lyrics
    if (lyrics == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Letra no disponible", color = Color.White.copy(0.5f), style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    val listState = rememberLazyListState()
    val isSynced = lyrics.syncMode == LyricsSyncMode.Synced
    val activeIndex = remember(lyrics.lines, uiState.positionMs) {
        if (isSynced) LyricsUtils.activeLineIndex(lyrics.lines, uiState.positionMs) else -1
    }

    LaunchedEffect(activeIndex) {
        if (isSynced && activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp)
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            val active = index == activeIndex
            val lineModifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isSynced && line.startTimeMs >= 0L) {
                        Modifier.clickable { onLineClick(line.startTimeMs) }
                    } else {
                        Modifier
                    }
                )
                .padding(vertical = 8.dp)
            Text(
                text = line.text,
                style = if (active) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                color = when {
                    line.text.isBlank() -> Color.White.copy(alpha = 0.25f)
                    active -> Color.White
                    isSynced -> Color.White.copy(alpha = 0.42f)
                    else -> Color.White.copy(alpha = 0.9f)
                },
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                modifier = lineModifier,
                lineHeight = if (active) 34.sp else 30.sp
            )
        }
    }
}

@Composable
private fun RelatedContent(songs: List<Song>, onSongClick: (Int) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item {
            Text(
                "A continuacion",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White.copy(0.7f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
        itemsIndexed(songs) { index, song ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSongClick(index) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = song.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(4.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artistsText, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = {}) {
                    Icon(Icons.Rounded.MoreVert, null, tint = Color.White.copy(0.6f), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun VideoContent(song: Song) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp)),
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webChromeClient = WebChromeClient()
                    webViewClient = WebViewClient()
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    loadUrl("https://www.youtube.com/embed/${song.videoId}?playsinline=1&rel=0")
                }
            },
            update = { webView ->
                val target = "https://www.youtube.com/embed/${song.videoId}?playsinline=1&rel=0"
                if (webView.url != target) webView.loadUrl(target)
            }
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            song.title,
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            song.artistsText,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.68f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PlayerBottomNav(
    activeTab: PlayerTab,
    onTabSelected: (PlayerTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 72.dp, vertical = 10.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.13f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlayerTab.values().forEach { tab ->
            val selected = tab == activeTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) Color(0xFF67B7F7) else Color.Transparent)
                    .clickable { onTabSelected(tab) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (tab) {
                        PlayerTab.Player -> Icons.Rounded.MusicNote
                        PlayerTab.Lyrics -> Icons.Rounded.ChatBubbleOutline
                        PlayerTab.Related -> Icons.Rounded.QueueMusic
                        PlayerTab.Video -> Icons.Rounded.SmartDisplay
                    },
                    contentDescription = tab.label,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

enum class PlayerTab(val label: String) {
    Player("Cancion"),
    Lyrics("Letras"),
    Related("Relacionados"),
    Video("Video")
}

enum class RepeatMode { OFF, ALL, ONE }
