package me.jitish.gymuu.ui.exercise

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

@Composable
internal fun CustomExerciseVideoPlayer(url: String, modifier: Modifier, fullscreen: Boolean = false) {
    var visible by remember { mutableStateOf(false) }
    var requested by remember(url) { mutableStateOf(false) }
    var muted by remember(url) { mutableStateOf(true) }
    val bounds = if (fullscreen) modifier else modifier
        .onVisibilityChanged(minFractionVisible = 0.6f) {
            visible = it
            if (it) requested = false
        }
        // Tapping a partially visible preview starts it until it leaves the viewport.
        .onVisibilityChanged(minFractionVisible = 0f) { if (!it) requested = false }
    Box(bounds.background(Color.Black), contentAlignment = Alignment.Center) {
        if (!fullscreen && !visible && !requested) {
            Icon(
                Icons.Default.PlayArrow, contentDescription = "Play media", tint = Color.White,
                modifier = Modifier.size(48.dp).clickable { requested = true }
            )
            return@Box
        }

        val context = LocalContext.current.applicationContext
        val player = remember(url, fullscreen) { ExoPlayer.Builder(context).build() }
        var loading by remember(player) { mutableStateOf(true) }
        var failed by remember(player) { mutableStateOf(false) }
        var resumePlayback by remember(player) { mutableStateOf(true) }
        var playbackHint by remember(player) { mutableStateOf<Boolean?>(null) }

        DisposableEffect(player) {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    loading = playbackState == Player.STATE_BUFFERING
                }

                override fun onPlayerError(error: PlaybackException) {
                    failed = true
                }
            }
            player.addListener(listener)
            player.setMediaItem(MediaItem.fromUri(url))
            player.repeatMode = if (fullscreen) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
            player.volume = if (muted) 0f else 1f
            player.prepare()
            onDispose {
                player.removeListener(listener)
                player.release()
            }
        }
        LifecycleResumeEffect(player) {
            player.playWhenReady = resumePlayback
            onPauseOrDispose {
                resumePlayback = player.playWhenReady
                player.pause()
                playbackHint = null
            }
        }

        PlayerViewSurface(player, fullscreen)
        if (failed) {
            Box(
                Modifier.fillMaxSize().background(Color.Black).clickable {
                    failed = false
                    player.prepare()
                    player.play()
                },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.FitnessCenter, contentDescription = "Video unavailable. Tap to retry",
                    tint = Color.White, modifier = Modifier.size(34.dp)
                )
            }
            return@Box
        }
        if (loading) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
        if (!fullscreen) {
            Box(Modifier.fillMaxSize().clickable(onClickLabel = "Play or pause media") {
                player.playWhenReady = !player.playWhenReady
                playbackHint = player.playWhenReady
            })
            playbackHint?.let { playing ->
                Icon(
                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playing) "Pause media" else "Play media",
                    tint = Color.White,
                    modifier = Modifier.size(62.dp).background(Color.Black.copy(alpha = 0.58f), CircleShape).padding(19.dp)
                )
                LaunchedEffect(playing) {
                    delay(850)
                    playbackHint = null
                }
            }
        }
        IconButton(
            onClick = {
                muted = !muted
                player.volume = if (muted) 0f else 1f
            },
            modifier = Modifier
                .align(if (fullscreen) Alignment.TopStart else Alignment.BottomEnd)
                .padding(if (fullscreen) 10.dp else 8.dp)
                .size(48.dp)
                .background(Color.Black.copy(alpha = 0.58f), CircleShape)
        ) {
            Icon(
                if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (muted) "Unmute media" else "Mute media",
                tint = Color.White, modifier = Modifier.size(22.dp)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerViewSurface(player: Player, showControls: Boolean) {
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            }
        },
        update = { view ->
            view.useController = showControls
            view.controllerAutoShow = showControls
            view.controllerHideOnTouch = showControls
            view.controllerShowTimeoutMs = if (showControls) 3000 else 0
            view.player = player
        },
        onReset = { it.player = null },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize()
    )
}
