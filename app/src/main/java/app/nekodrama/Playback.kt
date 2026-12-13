@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package app.nekodrama

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color as NativeColor
import android.graphics.Typeface
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.*
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.*
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.*
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.io.IOException

private val network = OkHttpClient.Builder().followSslRedirects(false)
    .addInterceptor { chain ->
        if (!chain.request().url.isHttps) throw IOException("HTTPS required")
        chain.proceed(chain.request())
    }.build()

@Composable
private fun Fullscreen(activity: Activity, tv: Boolean, landscape: Boolean) {
    val view = LocalView.current
    DisposableEffect(activity) {
        val previous = activity.requestedOrientation
        val window = activity.window
        val brightness = window.attributes.screenBrightness
        val bars = WindowCompat.getInsetsController(window, view)
        val oldBehavior = bars.systemBarsBehavior
        val flags = WindowInsetsCompat.Type.systemBars()
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(flags)
        if (!tv && landscape) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            bars.systemBarsBehavior = oldBehavior
            bars.show(flags)
            window.attributes = window.attributes.apply { screenBrightness = brightness }
            if (!tv) activity.requestedOrientation = previous
        }
    }
}

private fun buildPlayer(activity: Activity, item: Title, metrics: Metrics, resume: Boolean,
    subtitles: Boolean, tv: Boolean, prefs: Preferences, hosts: Set<String>?, verified: LocalTorrent?): ExoPlayer {
    val local = verified == null && downloadable(item) && activity.offline(item).isFile
    val media = MediaItem.Builder().setUri(verified?.uri ?: if (local) Uri.fromFile(activity.offline(item)) else Uri.parse(secureUrl(item.url)))
    if (item.subtitle.isNotEmpty()) {
        val uri = if (local) Uri.fromFile(activity.caption(item)) else Uri.parse(secureUrl(item.subtitle))
        val mime = if (Uri.parse(item.subtitle).path.orEmpty().endsWith(".srt", true)) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT
        media.setSubtitleConfigurations(listOf(MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mime).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()))
    }
    val restricted = item.category.startsWith(SIGNED)
    val upstream = if (restricted) mediaClient(hosts.orEmpty()) else network
    val personal = item.category in genres
    val gatewayMode = personal && prefs[gateway] == true
    val bound = verified == null && !local && requiresBinding(prefs[vpnOnly]==true,personal,prefs[gateway]==true)
    val client = if (bound) boundClient(upstream,activity,gatewayMode && prefs[wifiOnly]!=false,restricted) else upstream
    val source = OkHttpDataSource.Factory(client).setTransferListener(metrics)
    val renderers = DefaultRenderersFactory(activity).setEnableDecoderFallback(true)
        .setMediaCodecSelector { mime, secure, tunnel ->
            MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunnel)
                .sortedByDescending { prefs[preferHardware]!=0 && it.hardwareAccelerated }
        }
    return ExoPlayer.Builder(activity, renderers)
        .apply {
            bufferWindows[choice(if (gatewayMode && !local) prefs[gatewayBuffer] ?: 3 else prefs[bufferMode], bufferNames.size)]?.let { (min, max) ->
                setLoadControl(DefaultLoadControl.Builder()
                    .setBufferDurationsMs(min, max, 1500, 3000).build())
            }
        }
        .setMediaSourceFactory(DefaultMediaSourceFactory(when {
            verified != null -> androidx.media3.datasource.DataSource.Factory { PieceSource(activity, verified) }
            local -> androidx.media3.datasource.FileDataSource.Factory()
            else -> source
        }))
        .setAudioAttributes(AudioAttributes.DEFAULT, true)
        .setHandleAudioBecomingNoisy(true)
        .build().apply {
            addAnalyticsListener(metrics)
            setVideoChangeFrameRateStrategy(if (tv && prefs[matchFrames]!=0) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .apply { prefs[maxQuality]?.takeIf { it>0 }?.let { setMaxVideoSize(Int.MAX_VALUE,it) } }
                .setPreferredTextLanguage(preferredCaption(subtitles))
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitles).build()
            setMediaItem(media.build(), if (resume) item.position else 0L)
        }
}

private fun Player.phaseNow() = phase(playerError != null, playbackState == Player.STATE_ENDED,
    playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE, isPlaying)

@Composable
fun Playback(store: Store, item: Title, resume: Boolean, subtitles: Boolean, tv: Boolean, prefs: Preferences,
    hosts: Set<String>?, nextEpisode: (() -> Unit)?, save: (Title) -> Unit, verified: LocalTorrent? = null, exit: () -> Unit) {
    val activity = LocalContext.current as Activity
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    Fullscreen(activity, tv, prefs[autoLandscape] ?: true)
    val metrics = remember { Metrics() }
    val player = remember { buildPlayer(activity, item, metrics, resume, subtitles, tv, prefs, hosts, verified) }
    val seek = interval(prefs[seekSeconds])
    var state by remember { mutableStateOf(Phase.Loading) }
    var visible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableLongStateOf(0) }
    var rate by remember { mutableStateOf<Long?>(null) }
    var interaction by remember { mutableLongStateOf(0) }
    var drag by remember { mutableStateOf<Long?>(null) }
    var resize by remember { mutableIntStateOf(choice(prefs[defaultScale],3)) }
    var feedback by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val root = remember { FocusRequester() }
    fun wake() { visible = true; interaction++ }
    fun skip(seconds: Int) {
        if (!player.isCurrentMediaItemSeekable) return
        player.seekTo(skipTo(player.currentPosition, player.duration, seconds))
        feedback = (if (seconds > 0) "+" else "") + "$seconds s"
        tick++
        wake()
    }
    fun toggle() {
        wake()
        when (state) {
            Phase.Failed -> { player.prepare(); player.play() }
            Phase.Finished -> { player.seekTo(0); player.play() }
            else -> if (player.playWhenReady) player.pause() else player.play()
        }
    }
    fun checkpoint() {
        val pos = checkpointPosition(player.phaseNow(), player.currentPosition, player.duration) ?: return
        save(item.copy(position = pos, watched = player.phaseNow() == Phase.Finished, hidden = false, duration = player.duration.coerceAtLeast(0)))
    }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                val next = p.phaseNow()
                if (state != next) {
                    state = next
                    if (next == Phase.Failed || next == Phase.Finished) {
                        locked = false
                        menu = null
                        drag = null
                        wake()
                    }
                    if (next == Phase.Paused || next == Phase.Finished) checkpoint()
                }
                if (events.contains(Player.EVENT_POSITION_DISCONTINUITY) && next == Phase.Paused) checkpoint()
                tick++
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
            verified?.pieces?.clear()
        }
    }
    LaunchedEffect(player) {
        var start = SystemClock.elapsedRealtime()
        var total = metrics.bytes.get()
        var saved = start
        var previousCounters = player.videoDecoderCounters
        var previousRendered = previousCounters?.renderedOutputBufferCount
        while (true) {
            delay(250)
            tick++
            val now = SystemClock.elapsedRealtime()
            if (now - start >= 1000) {
                val counters = player.videoDecoderCounters?.apply { ensureUpdated() }
                val rendered = counters?.renderedOutputBufferCount
                metrics.renderedFps = if (previousCounters === counters)
                    renderedRate(previousRendered, rendered, now - start) else null
                previousCounters = counters
                previousRendered = rendered
                val bytes = metrics.bytes.get()
                rate = (bytes - total) * 8 / (now - start)
                start = now
                total = bytes
            }
            if (now - saved >= 2500 && player.isPlaying) { checkpoint(); saved = now }
        }
    }
    val accessible = LocalAccessibilityManager.current
    LaunchedEffect(state, visible, interaction, locked, menu, drag) {
        if (visible && canHide(state, locked, menu != null, drag != null)) {
            delay(accessible?.calculateRecommendedTimeoutMillis(4000L, true, true, true) ?: 4000L)
            visible = false
        }
    }
    LaunchedEffect(feedback, interaction) {
        if (feedback.isNotEmpty()) { delay(900); feedback = "" }
    }
    LaunchedEffect(visible, menu) {
        if (tv && menu == null) {
            if (visible) focus.requestFocus() else root.requestFocus()
        }
    }
    BackHandler {
        when {
            menu != null -> menu = null
            locked -> { locked = false; wake() }
            tv && visible && state == Phase.Running -> visible = false
            else -> exit()
        }
    }
    CompositionLocalProvider(LocalTV provides tv) {
        Box(Modifier.fillMaxSize().background(Color.Black).focusRequester(root)
            .onPreviewKeyEvent { key ->
                val code = key.nativeKeyEvent.keyCode
                if (!tv || menu != null || key.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                interaction++
                when (code) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { toggle(); true }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> { player.play(); true }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> { player.pause(); true }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { skip(seek); true }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> { skip(-seek); true }
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER ->
                        if (visible) false else {
                            if (code == KeyEvent.KEYCODE_DPAD_LEFT) skip(-seek)
                            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) skip(seek)
                            wake()
                            true
                        }
                    else -> false
                }
            }.focusable(tv)) {
            val face = captionFace(prefs)
            val subtitleStyle = remember(face, prefs) {
                val colors = listOf(NativeColor.WHITE, 0xfff9e2af.toInt(), 0xfff5c2e7.toInt(), 0xffa6e3a1.toInt())
                val edge = when {
                    prefs[shadow] == true -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
                    prefs[captionOutline] != false -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
                    else -> CaptionStyleCompat.EDGE_TYPE_NONE
                }
                CaptionStyleCompat(colors[choice(prefs[captionColor], colors.size)], captionBackground(prefs),
                    NativeColor.TRANSPARENT, edge, if (prefs[edgeColor] == 1) NativeColor.WHITE else NativeColor.BLACK, face)
            }
            AndroidView(factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    isFocusable = false
                    descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    this.player = player
                    keepScreenOn = true
                    subtitleView?.apply {
                        setApplyEmbeddedStyles(false)
                    }
                }
            }, modifier = Modifier.fillMaxSize(), update = { view ->
                view.subtitleView?.apply {
                        setFractionalTextSize(.053f * captionScale(prefs[textScale]) / 100)
                        setBottomPaddingFraction((listOf(.08f, .16f, .24f)[choice(prefs[captionPosition], 3)] + (prefs[verticalShift] ?: 0) / 100f).coerceIn(.02f,.45f))
                    setStyle(subtitleStyle)
                }
                view.subtitleView?.setPadding(0, 0, 0, if (visible && !locked)
                    (110 * view.resources.displayMetrics.density).toInt() else 0)
                view.resizeMode = listOf(AspectRatioFrameLayout.RESIZE_MODE_FIT,
                    AspectRatioFrameLayout.RESIZE_MODE_FILL, AspectRatioFrameLayout.RESIZE_MODE_ZOOM)[resize]
            })
            if (!tv) Gestures(activity, locked, seek, { if (visible) visible = false else wake() },
                ::skip) { feedback = it; interaction++ }
            if (state == Phase.Loading) CircularProgressIndicator(Modifier.align(Alignment.Center).padding(top = 70.dp).size(28.dp), color = pink)
            if (visible) PlayerChrome(item, player, state, tick, tv, locked, seek, focus, nextEpisode, drag,
                exit, ::toggle, ::skip, { locked = !locked; wake() },
                { menu = it; wake() }, { drag = it; wake() })
            if (feedback.isNotEmpty()) Feedback(feedback)
            menu?.let { PlayerPanel(store, prefs, it, player, metrics, rate, tick, tv, resize, { resize = it }, { menu = it }) { menu = null; wake() } }
        }
    }
}
