package com.bedrockcraft.launcher.ui.components

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.bedrockcraft.launcher.core.model.BackgroundConfig
import com.bedrockcraft.launcher.core.model.BackgroundMediaType
import com.bedrockcraft.launcher.core.model.BackgroundScaleMode
import java.io.File

/**
 * Renders a user-configured photo or hardware-accelerated video background behind any
 * launcher screen using Android MediaPlayer (MediaCodec) + TextureView.
 * Strictly pauses video when the app moves to background (`ON_PAUSE`/`ON_STOP`) and
 * releases cleanly on dispose. Supports clipping, zoom/pan, dim, brightness, opacity,
 * trim start/end, loop, mute, and Android 12+ blur.
 */
@Composable
fun CustomBackgroundLayer(
    config: BackgroundConfig,
    modifier: Modifier = Modifier,
    playVideo: Boolean = true,
    fallbackColor: Color = Color(0xFF0B0D10)
) {
    val file = remember(config.localPath) {
        config.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0 }
    }

    Box(modifier = modifier.fillMaxSize().clipToBounds().background(fallbackColor)) {
        if (file == null || config.type == BackgroundMediaType.NONE) {
            return@Box
        }

        val mediaModifier = Modifier
            .fillMaxSize()
            .then(
                if (config.blurRadiusDp > 0.5f && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    Modifier.blur(config.blurRadiusDp.dp)
                } else Modifier
            )
            .graphicsLayer {
                alpha = config.opacity.coerceIn(0.05f, 1f)
                val z = config.zoom.coerceIn(1f, 3.5f)
                scaleX = z
                scaleY = z
                translationX = config.panX.coerceIn(-1f, 1f) * size.width * 0.45f
                translationY = config.panY.coerceIn(-1f, 1f) * size.height * 0.45f
            }

        when (config.type) {
            BackgroundMediaType.IMAGE -> {
                val matrix = remember(config.brightness) {
                    val b = config.brightness.coerceIn(0.25f, 1.8f)
                    ColorMatrix(
                        floatArrayOf(
                            b, 0f, 0f, 0f, 0f,
                            0f, b, 0f, 0f, 0f,
                            0f, 0f, b, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                }
                AsyncImage(
                    model = file,
                    contentDescription = null,
                    contentScale = config.scaleMode.toContentScale(),
                    colorFilter = ColorFilter.colorMatrix(matrix),
                    modifier = mediaModifier
                )
            }
            BackgroundMediaType.VIDEO -> {
                if (config.videoEnabled) {
                    Media3VideoSurface(
                        filePath = file.absolutePath,
                        scaleMode = config.scaleMode,
                        loop = config.videoLoop,
                        muted = config.videoMuted,
                        playing = playVideo,
                        startMs = config.videoStartMs,
                        endMs = config.videoEndMs,
                        modifier = mediaModifier
                    )
                    val b = config.brightness.coerceIn(0.25f, 1.8f)
                    if (b < 0.99f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = (1f - b).coerceIn(0f, 0.78f)))
                        )
                    } else if (b > 1.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White.copy(alpha = ((b - 1f) * 0.35f).coerceIn(0f, 0.4f)))
                        )
                    }
                }
            }
            BackgroundMediaType.NONE -> Unit
        }

        if (config.dimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = config.dimAlpha.coerceIn(0f, 0.92f)))
            )
        }
    }
}

@Composable
fun Media3VideoSurface(
    filePath: String,
    scaleMode: BackgroundScaleMode,
    loop: Boolean,
    muted: Boolean,
    playing: Boolean,
    startMs: Long = 0L,
    endMs: Long = 0L,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    var preparedPlayer by remember(filePath) { mutableStateOf<MediaPlayer?>(null) }
    var videoW by remember(filePath) { mutableStateOf(0) }
    var videoH by remember(filePath) { mutableStateOf(0) }
    var textureRef by remember { mutableStateOf<TextureView?>(null) }

    val trimChecker = remember(filePath, startMs, endMs, loop, playing) {
        object : Runnable {
            override fun run() {
                val p = preparedPlayer ?: return
                runCatching {
                    if (endMs > startMs && endMs > 0L && p.isPlaying) {
                        val pos = p.currentPosition.toLong()
                        if (pos >= endMs) {
                            if (loop) {
                                p.seekTo(startMs.toInt().coerceAtLeast(0))
                            } else {
                                p.pause()
                                p.seekTo(startMs.toInt().coerceAtLeast(0))
                            }
                        }
                    }
                }
                handler.postDelayed(this, 180L)
            }
        }
    }

    LaunchedEffect(preparedPlayer, loop, muted, playing, startMs, endMs) {
        val p = preparedPlayer ?: return@LaunchedEffect
        runCatching {
            p.isLooping = loop && (endMs <= startMs || endMs <= 0L)
            val vol = if (muted) 0f else 1f
            p.setVolume(vol, vol)
            if (playing) {
                if (startMs > 0L && p.currentPosition < startMs - 250L) {
                    p.seekTo(startMs.toInt())
                }
                p.start()
            } else {
                if (p.isPlaying) p.pause()
            }
        }
    }

    LaunchedEffect(scaleMode, videoW, videoH, textureRef) {
        textureRef?.let { applyTextureScale(it, videoW, videoH, scaleMode) }
    }

    DisposableEffect(lifecycleOwner, filePath, trimChecker) {
        handler.post(trimChecker)
        val observer = LifecycleEventObserver { _, event ->
            val p = preparedPlayer ?: return@LifecycleEventObserver
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> if (p.isPlaying) p.pause()
                    Lifecycle.Event.ON_RESUME -> if (playing) p.start()
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            handler.removeCallbacks(trimChecker)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(filePath) {
        onDispose {
            preparedPlayer?.let { runCatching { it.stop(); it.release() } }
            preparedPlayer = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                textureRef = this
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        val tvRef = this@apply
                        runCatching {
                            val surface = Surface(st)
                            val mp = MediaPlayer().apply {
                                setSurface(surface)
                                setDataSource(filePath)
                                isLooping = loop && (endMs <= startMs || endMs <= 0L)
                                val vol = if (muted) 0f else 1f
                                setVolume(vol, vol)
                                setOnVideoSizeChangedListener { _, vw, vh ->
                                    videoW = vw; videoH = vh
                                    applyTextureScale(tvRef, vw, vh, scaleMode)
                                }
                                setOnPreparedListener { p ->
                                    preparedPlayer = p
                                    if (startMs > 0L) p.seekTo(startMs.toInt())
                                    if (playing) p.start()
                                }
                                prepareAsync()
                            }
                            preparedPlayer = mp
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                        applyTextureScale(this@apply, videoW, videoH, scaleMode)
                    }

                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        preparedPlayer?.let { runCatching { it.stop(); it.release() } }
                        preparedPlayer = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        }
    )
}

private fun applyTextureScale(view: TextureView, videoW: Int, videoH: Int, scaleMode: BackgroundScaleMode) {
    if (videoW <= 0 || videoH <= 0 || view.width <= 0 || view.height <= 0) return
    val vw = videoW.toFloat()
    val vh = videoH.toFloat()
    val tw = view.width.toFloat()
    val th = view.height.toFloat()
    val matrix = android.graphics.Matrix()
    when (scaleMode) {
        BackgroundScaleMode.CROP -> {
            val scale = maxOf(tw / vw, th / vh)
            matrix.setScale((vw * scale) / tw, (vh * scale) / th, tw / 2f, th / 2f)
        }
        BackgroundScaleMode.FIT -> {
            val scale = minOf(tw / vw, th / vh)
            matrix.setScale((vw * scale) / tw, (vh * scale) / th, tw / 2f, th / 2f)
        }
        BackgroundScaleMode.STRETCH -> Unit
    }
    view.setTransform(matrix)
}

fun BackgroundScaleMode.toContentScale(): ContentScale = when (this) {
    BackgroundScaleMode.CROP -> ContentScale.Crop
    BackgroundScaleMode.FIT -> ContentScale.Fit
    BackgroundScaleMode.STRETCH -> ContentScale.FillBounds
}
