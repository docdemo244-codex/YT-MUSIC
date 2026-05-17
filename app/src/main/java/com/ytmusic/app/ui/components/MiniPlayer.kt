package com.ytmusic.app.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.ui.theme.*

/**
 * Mini-player que aparece en la parte inferior — replica exacta de YT Music
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayer(
    song: Song?,
    isPlaying: Boolean,
    progress: Float,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (song == null) return

    val scale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.98f,
        animationSpec = tween(200),
        label = "mini_scale"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
    ) {
        // Background card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() },
            color = YTMusicPlayerBar,
            shape = RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Thumbnail
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(4.dp))
                    ) {
                        AsyncImage(
                            model = song.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Song info
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = YTMusicOnSurface,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = song.artistsText,
                            style = MaterialTheme.typography.bodySmall,
                            color = YTMusicOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Like button
                    IconButton(onClick = { /* like */ }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Rounded.FavoriteBorder,
                            contentDescription = "Me gusta",
                            tint = YTMusicOnSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Play/Pause
                    IconButton(onClick = onPlayPause, modifier = Modifier.size(40.dp)) {
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                scaleIn(tween(150)) togetherWith scaleOut(tween(150))
                            },
                            label = "play_pause_icon"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pausar" else "Reproducir",
                                tint = YTMusicOnSurface,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Skip next
                    IconButton(onClick = onSkipNext, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            contentDescription = "Siguiente",
                            tint = YTMusicOnSurface,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Progress bar thin
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = YTMusicRed,
                    trackColor = YTMusicDivider,
                )
            }
        }
    }
}
