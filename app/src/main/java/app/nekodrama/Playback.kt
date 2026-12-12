package app.nekodrama

import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.io.IOException

private val network = OkHttpClient.Builder()
    .followSslRedirects(false)
    .addInterceptor { chain ->
        if (!chain.request().url.isHttps) throw IOException("HTTPS required")
        chain.proceed(chain.request())
    }.build()

private fun chooseTrack(context: Context, player: Player, type: Int) {
    val video = type == C.TRACK_TYPE_VIDEO
    val names = mutableListOf(if (video) "Automatic" else "Off")
    val choices = mutableListOf<TrackSelectionOverride?>(null)
    player.currentTracks.groups.filter { it.type == type }.forEach { group ->
        for (index in 0 until group.length) {
            if (!group.isTrackSupported(index)) continue
            val f = group.getTrackFormat(index)
            val label = if (video) {
                if (f.height > 0) "${f.height}p" else "Video ${names.size}"
            } else f.label ?: f.language ?: "Subtitles ${names.size}"
            names += if (group.isTrackSelected(index)) "✓  $label" else label
            choices += TrackSelectionOverride(group.mediaTrackGroup, index)
        }
    }
    AlertDialog.Builder(context)
        .setTitle(if (video) "Quality" else "Subtitles")
        .setItems(names.toTypedArray()) { _, index ->
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(type)
                .setTrackTypeDisabled(type, !video && index == 0)
                .apply { choices[index]?.let { setOverrideForType(it) } }
                .build()
        }.show()
}

@OptIn(UnstableApi::class)
@Composable
fun Playback(item: Title, resume: Boolean, subtitles: Boolean, save: (Title) -> Unit, exit: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var failed by remember { mutableStateOf(false) }
    val player = remember(item.url) {
        val media = MediaItem.Builder().setUri(secureUrl(item.url))
        if (item.subtitle.isNotEmpty()) {
            val uri = Uri.parse(secureUrl(item.subtitle))
            val mime = if (uri.path.orEmpty().endsWith(".srt", true)) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT
            media.setSubtitleConfigurations(listOf(MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(mime).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()))
        }
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(network)))
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitles).build()
                setMediaItem(media.build(), if (resume) item.position else 0L)
            }
    }
    fun checkpoint() {
        if (player.duration > 0 && player.playerError == null) {
            save(item.copy(position = resumePoint(player.currentPosition, player.duration), duration = player.duration))
        }
    }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failed = true }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) checkpoint()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) { player.pause(); checkpoint() }
        }
        lifecycle.addObserver(observer)
        player.addListener(listener)
        player.prepare()
        player.play()
        onDispose {
            checkpoint()
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player) {
        while (true) {
            delay(5000)
            if (player.isPlaying) checkpoint()
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = exit) { Text("Back") }
            TextButton(onClick = { chooseTrack(context, player, C.TRACK_TYPE_VIDEO) }) { Text("Quality") }
            TextButton(onClick = { chooseTrack(context, player, C.TRACK_TYPE_TEXT) }) { Text("Subtitles") }
        }
        if (failed) {
            Text("Playback failed. Check the link, network and device codecs.", Modifier.padding(16.dp))
            Button(onClick = { failed = false; player.prepare(); player.play() }) { Text("Retry") }
        } else AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(-1, -1)
                    this.player = player
                    keepScreenOn = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    requestFocus()
                }
            }, modifier = Modifier.fillMaxSize()
        )
    }
}
