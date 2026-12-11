package com.example.ui.components

import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.StayCurrentLandscape
import androidx.compose.material.icons.filled.StayCurrentPortrait
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.model.AspectRatioFormat
import com.example.data.model.GeneratedAnimatedVideo
import com.example.data.model.MusicTrackOption
import com.example.data.model.PromoScene
import com.example.data.model.ScriptPacingCalculator
import com.example.data.model.VoiceActor
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentRose
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryLight
import com.example.ui.theme.SecondaryViolet
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

/**
 * Main screen video workspace featuring:
 * 1. Promo Video Preview Area (supports 16:9 & 9:16, animated MP4 playback, live scenes, or placeholder)
 * 2. Playback Controls (previous, play/pause, next, scrubber slider, timecode, 16:9 / 9:16 toggle)
 * 3. Interactive Multi-Track Video Timeline (Video/Scenes track + Audio/Voiceover track + playhead)
 */
@Composable
fun MainStudioWorkspaceCard(
    brandName: String,
    primaryColorHex: String,
    secondaryColorHex: String,
    scenes: List<PromoScene>,
    activeSceneIndex: Int,
    activeAspectRatio: AspectRatioFormat,
    isPlaying: Boolean,
    scrubPosition: Float,
    voiceActor: VoiceActor,
    musicTrack: MusicTrackOption,
    activeAnimatedVideo: GeneratedAnimatedVideo?,
    captionsEnabled: Boolean = true,
    onToggleCaptions: () -> Unit = {},
    onTogglePlayPause: (Boolean) -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onSeek: (Float) -> Unit,
    onSelectScene: (Int) -> Unit,
    onSelectAspectRatio: (AspectRatioFormat) -> Unit,
    onClearAnimatedVideo: () -> Unit,
    onOpenFullStudio: () -> Unit,
    onQuickExport: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val totalSceneSeconds = remember(scenes) {
        if (scenes.isEmpty()) 15f
        else scenes.sumOf { it.durationSeconds.toDouble() }.toFloat().coerceAtLeast(1f)
    }

    var animatedVideoDurationMs by remember(activeAnimatedVideo?.localFilePath) {
        mutableIntStateOf(5000)
    }
    var animatedVideoPositionMs by remember(activeAnimatedVideo?.localFilePath) {
        mutableIntStateOf(0)
    }

    // Drive timeline scrub progress smoothly when playing scene previews
    LaunchedEffect(isPlaying, scenes, activeAnimatedVideo) {
        if (!isPlaying || activeAnimatedVideo != null || scenes.isEmpty()) return@LaunchedEffect
        var currentFraction = scrubPosition
        val stepMs = 100L
        val stepFraction = (stepMs / 1000f) / totalSceneSeconds
        while (isPlaying) {
            delay(stepMs)
            currentFraction += stepFraction
            if (currentFraction >= 1f) {
                currentFraction = 0f
            }
            onSeek(currentFraction)
        }
    }

    val effectiveProgress = if (activeAnimatedVideo != null && animatedVideoDurationMs > 0) {
        (animatedVideoPositionMs.toFloat() / animatedVideoDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        scrubPosition.coerceIn(0f, 1f)
    }

    val totalDurationSeconds = if (activeAnimatedVideo != null) {
        (animatedVideoDurationMs / 1000f).coerceAtLeast(1f)
    } else {
        totalSceneSeconds
    }
    val elapsedSeconds = (effectiveProgress * totalDurationSeconds)

    val primaryBrandColor = remember(primaryColorHex) { parseHexColorSafe(primaryColorHex, PrimaryIndigo) }
    val secondaryBrandColor = remember(secondaryColorHex) { parseHexColorSafe(secondaryColorHex, SecondaryViolet) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("main_studio_workspace_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard.copy(alpha = 0.92f)),
        border = BorderStroke(1.dp, GlassBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PrimaryIndigo.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (activeAnimatedVideo != null) Icons.Default.AutoAwesome else Icons.Default.Movie,
                            contentDescription = null,
                            tint = if (activeAnimatedVideo != null) AccentCyan else PrimaryLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.workspace_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                activeAnimatedVideo != null -> "Gemini Omni 1.2 Flash • ${activeAnimatedVideo.aspectRatio.shortLabel}"
                                scenes.isNotEmpty() -> "$brandName • ${scenes.size} scenes • ${activeAspectRatio.label}"
                                else -> "Ready for storyboard or animated photo clip"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onToggleCaptions,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("workspace_captions_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ClosedCaption,
                            contentDescription = stringResource(R.string.workspace_captions_toggle),
                            tint = if (captionsEnabled) AccentCyan else TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onQuickExport,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("workspace_quick_export_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = stringResource(R.string.workspace_export_quick),
                            tint = AccentEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    TextButton(
                        onClick = onOpenFullStudio,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("workspace_open_studio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = stringResource(R.string.workspace_open_studio),
                            tint = AccentCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.workspace_open_studio),
                            color = AccentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // 1. PROMO VIDEO PREVIEW AREA
            PromoVideoPreviewStage(
                brandName = brandName,
                primaryColor = primaryBrandColor,
                secondaryColor = secondaryBrandColor,
                scenes = scenes,
                activeSceneIndex = activeSceneIndex,
                activeAspectRatio = activeAspectRatio,
                isPlaying = isPlaying,
                captionsEnabled = captionsEnabled,
                activeAnimatedVideo = activeAnimatedVideo,
                onVideoProgress = { posMs, durMs ->
                    animatedVideoPositionMs = posMs
                    if (durMs > 0) animatedVideoDurationMs = durMs
                },
                onClearAnimatedVideo = onClearAnimatedVideo,
                onTapTogglePlay = { onTogglePlayPause(!isPlaying) }
            )

            // 2. PLAYBACK CONTROLS
            PlaybackControlsPanel(
                isPlaying = isPlaying,
                progress = effectiveProgress,
                elapsedSeconds = elapsedSeconds,
                totalSeconds = totalDurationSeconds,
                activeAspectRatio = activeAspectRatio,
                onTogglePlayPause = { onTogglePlayPause(!isPlaying) },
                onPreviousClick = onPreviousClick,
                onNextClick = onNextClick,
                onSeek = onSeek,
                onSelectAspectRatio = onSelectAspectRatio
            )

            // 3. VIDEO TIMELINE
            PromoVideoTimelinePanel(
                scenes = scenes,
                activeSceneIndex = activeSceneIndex,
                progress = effectiveProgress,
                totalDurationSeconds = totalDurationSeconds,
                voiceActor = voiceActor,
                musicTrack = musicTrack,
                activeAnimatedVideo = activeAnimatedVideo,
                onSelectScene = onSelectScene
            )
        }
    }
}

@Composable
private fun PromoVideoPreviewStage(
    brandName: String,
    primaryColor: Color,
    secondaryColor: Color,
    scenes: List<PromoScene>,
    activeSceneIndex: Int,
    activeAspectRatio: AspectRatioFormat,
    isPlaying: Boolean,
    captionsEnabled: Boolean,
    activeAnimatedVideo: GeneratedAnimatedVideo?,
    onVideoProgress: (positionMs: Int, durationMs: Int) -> Unit,
    onClearAnimatedVideo: () -> Unit,
    onTapTogglePlay: () -> Unit
) {
    val isPortrait = activeAspectRatio == AspectRatioFormat.PORTRAIT_9_16
    val activeScene = scenes.getOrNull(activeSceneIndex)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF07090F))
            .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
            .padding(if (isPortrait) 10.dp else 0.dp)
            .testTag("main_video_preview_area"),
        contentAlignment = Alignment.Center
    ) {
        val frameModifier = if (isPortrait) {
            Modifier
                .widthIn(max = 210.dp)
                .fillMaxWidth(0.58f)
                .aspectRatio(9f / 16f)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        }

        Box(
            modifier = frameModifier
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            primaryColor.copy(alpha = 0.28f),
                            Color(0xFF0B1020),
                            secondaryColor.copy(alpha = 0.24f)
                        )
                    )
                )
                .clickable(onClick = onTapTogglePlay),
            contentAlignment = Alignment.Center
        ) {
            when {
                activeAnimatedVideo != null && File(activeAnimatedVideo.localFilePath).exists() -> {
                    AnimatedMp4VideoSurface(
                        filePath = activeAnimatedVideo.localFilePath,
                        isPlaying = isPlaying,
                        onProgress = onVideoProgress,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top overlay badge + switch back to scenes chip
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color(0xB3050810),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = AccentCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "AI VIDEO • ${activeAnimatedVideo.aspectRatio.shortLabel}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Surface(
                            color = Color(0xB3050810),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, GlassBorder),
                            modifier = Modifier
                                .size(36.dp)
                                .clickable(onClick = onClearAnimatedVideo)
                                .testTag("clear_animated_video_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.animate_switch_to_scenes),
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                activeScene != null -> {
                    SceneStagePreviewContent(
                        brandName = brandName,
                        scene = activeScene,
                        sceneNumber = activeSceneIndex + 1,
                        totalScenes = scenes.size,
                        aspectRatioLabel = activeAspectRatio.label,
                        isPlaying = isPlaying,
                        captionsEnabled = captionsEnabled,
                        primaryColor = primaryColor,
                        accentColor = AccentCyan
                    )
                }

                else -> {
                    PreviewPlaceholderContent(aspectRatioLabel = activeAspectRatio.label)
                }
            }
        }
    }
}

@Composable
private fun AnimatedMp4VideoSurface(
    filePath: String,
    isPlaying: Boolean,
    onProgress: (positionMs: Int, durationMs: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var videoViewRef by remember(filePath) { mutableStateOf<VideoView?>(null) }

    LaunchedEffect(videoViewRef, isPlaying) {
        val vv = videoViewRef ?: return@LaunchedEffect
        if (isPlaying) {
            if (!vv.isPlaying) vv.start()
        } else {
            if (vv.isPlaying) vv.pause()
        }
        while (isPlaying) {
            val dur = vv.duration.takeIf { it > 0 } ?: 5000
            val pos = vv.currentPosition.coerceAtLeast(0)
            onProgress(pos, dur)
            delay(200)
        }
    }

    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                setVideoURI(Uri.fromFile(File(filePath)))
                setOnPreparedListener { mp ->
                    mp.isLooping = true
                    onProgress(0, mp.duration.takeIf { it > 0 } ?: 5000)
                    if (isPlaying) start()
                }
                videoViewRef = this
            }
        },
        update = { view ->
            videoViewRef = view
            if (isPlaying && !view.isPlaying) {
                view.start()
            } else if (!isPlaying && view.isPlaying) {
                view.pause()
            }
        },
        modifier = modifier.testTag("animated_mp4_video_view")
    )
}

@Composable
private fun SceneStagePreviewContent(
    brandName: String,
    scene: PromoScene,
    sceneNumber: Int,
    totalScenes: Int,
    aspectRatioLabel: String,
    isPlaying: Boolean,
    captionsEnabled: Boolean,
    primaryColor: Color,
    accentColor: Color
) {
    val infiniteTransition = rememberInfiniteTransition(label = "stage_shimmer")
    val sweepAlpha by infiniteTransition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sweep_alpha"
    )

    Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        // Subtle cinema corner framing lines
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cornerLen = 14.dp.toPx()
            val stroke = 1.5.dp.toPx()
            val guideColor = Color.White.copy(alpha = if (isPlaying) sweepAlpha else 0.18f)
            // Top-left
            drawLine(guideColor, Offset(0f, 0f), Offset(cornerLen, 0f), stroke)
            drawLine(guideColor, Offset(0f, 0f), Offset(0f, cornerLen), stroke)
            // Top-right
            drawLine(guideColor, Offset(size.width, 0f), Offset(size.width - cornerLen, 0f), stroke)
            drawLine(guideColor, Offset(size.width, 0f), Offset(size.width, cornerLen), stroke)
            // Bottom-left
            drawLine(guideColor, Offset(0f, size.height), Offset(cornerLen, size.height), stroke)
            drawLine(guideColor, Offset(0f, size.height), Offset(0f, size.height - cornerLen), stroke)
            // Bottom-right
            drawLine(guideColor, Offset(size.width, size.height), Offset(size.width - cornerLen, size.height), stroke)
            drawLine(guideColor, Offset(size.width, size.height), Offset(size.width, size.height - cornerLen), stroke)
        }

        // Top meta pills
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = primaryColor.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.7f))
            ) {
                Text(
                    text = "SCENE $sceneNumber/$totalScenes • ${scene.visualType.displayName}",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0x99050810)
            ) {
                Text(
                    text = aspectRatioLabel,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // Center headline stage
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = brandName.uppercase(Locale.US),
                fontSize = 9.sp,
                letterSpacing = 1.6.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = scene.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (scene.subtitle.isNotBlank()) {
                Text(
                    text = scene.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Bottom live caption bar (toggleable via CC button)
        if (captionsEnabled && scene.voiceover.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .testTag("preview_live_caption_overlay"),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xCC050810),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
            ) {
                Text(
                    text = "\"${scene.voiceover}\"",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.94f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun PreviewPlaceholderContent(aspectRatioLabel: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(PrimaryIndigo.copy(alpha = 0.25f))
                .border(1.dp, PrimaryLight.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Videocam,
                contentDescription = stringResource(R.string.workspace_preview_placeholder_title),
                tint = PrimaryLight,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.workspace_preview_placeholder_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.workspace_preview_placeholder_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = GlassBackground,
            border = BorderStroke(1.dp, GlassBorder)
        ) {
            Text(
                text = "FRAME • $aspectRatioLabel",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = AccentCyan,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun PlaybackControlsPanel(
    isPlaying: Boolean,
    progress: Float,
    elapsedSeconds: Float,
    totalSeconds: Float,
    activeAspectRatio: AspectRatioFormat,
    onTogglePlayPause: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onSeek: (Float) -> Unit,
    onSelectAspectRatio: (AspectRatioFormat) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceDark.copy(alpha = 0.85f))
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("main_playback_controls"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Scrubber + Timecode
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = formatTimecode(elapsedSeconds),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = AccentCyan
            )
            Slider(
                value = progress.coerceIn(0f, 1f),
                onValueChange = onSeek,
                modifier = Modifier
                    .weight(1f)
                    .testTag("main_playback_scrubber"),
                colors = SliderDefaults.colors(
                    thumbColor = PrimaryLight,
                    activeTrackColor = PrimaryIndigo,
                    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                )
            )
            Text(
                text = formatTimecode(totalSeconds),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = TextSecondary
            )
        }

        // Transport Buttons + 16:9 / 9:16 Aspect Ratio Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onPreviousClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("main_prev_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = stringResource(R.string.workspace_previous_desc),
                        tint = TextPrimary
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = PrimaryIndigo,
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("main_play_pause_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.workspace_pause_desc else R.string.workspace_play_desc
                            ),
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onNextClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("main_next_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = stringResource(R.string.workspace_next_desc),
                        tint = TextPrimary
                    )
                }
            }

            // Aspect Ratio Toggle (16:9 & 9:16)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AspectRatioPill(
                    label = "16:9",
                    isPortraitIcon = false,
                    selected = activeAspectRatio != AspectRatioFormat.PORTRAIT_9_16,
                    onClick = { onSelectAspectRatio(AspectRatioFormat.LANDSCAPE_16_9) },
                    testTag = "aspect_ratio_16_9"
                )
                AspectRatioPill(
                    label = "9:16",
                    isPortraitIcon = true,
                    selected = activeAspectRatio == AspectRatioFormat.PORTRAIT_9_16,
                    onClick = { onSelectAspectRatio(AspectRatioFormat.PORTRAIT_9_16) },
                    testTag = "aspect_ratio_9_16"
                )
            }
        }
    }
}

@Composable
private fun AspectRatioPill(
    label: String,
    isPortraitIcon: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) PrimaryIndigo.copy(alpha = 0.28f) else GlassBackground,
        border = BorderStroke(1.dp, if (selected) PrimaryLight else GlassBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isPortraitIcon) Icons.Default.StayCurrentPortrait else Icons.Default.StayCurrentLandscape,
                contentDescription = "Aspect ratio $label",
                tint = if (selected) Color.White else TextSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else TextSecondary
            )
        }
    }
}

@Composable
private fun PromoVideoTimelinePanel(
    scenes: List<PromoScene>,
    activeSceneIndex: Int,
    progress: Float,
    totalDurationSeconds: Float,
    voiceActor: VoiceActor,
    musicTrack: MusicTrackOption,
    activeAnimatedVideo: GeneratedAnimatedVideo?,
    onSelectScene: (Int) -> Unit
) {
    val trackScrollState = rememberScrollState()
    val clipColors = remember {
        listOf(PrimaryIndigo, SecondaryViolet, AccentCyan, AccentEmerald, AccentAmber, AccentRose)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceDark.copy(alpha = 0.9f))
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
            .padding(12.dp)
            .testTag("main_video_timeline"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Timeline Header + Ruler
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.workspace_timeline_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            val wpm = remember(scenes) { ScriptPacingCalculator.calculateWordsPerMinute(scenes) }
            Text(
                text = if (activeAnimatedVideo != null) {
                    "AI CLIP • ${formatTimecode(totalDurationSeconds)}"
                } else {
                    "${scenes.size.coerceAtLeast(3)} CLIPS • ${formatTimecode(totalDurationSeconds)}${if (wpm > 0) " • ${wpm}wpm" else ""}"
                },
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = TextSecondary
            )
        }

        // Ruler ticks
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val tickCount = 5
            for (i in 0 until tickCount) {
                val sec = (totalDurationSeconds * i / (tickCount - 1)).toInt()
                Text(
                    text = String.format(Locale.US, "00:%02d", sec),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted
                )
            }
        }

        // Multi-track region with synchronized Playhead Needle overlay
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Track V1: Video / Scenes
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.workspace_video_track_label),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryLight,
                        letterSpacing = 1.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(trackScrollState),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (activeAnimatedVideo != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AccentCyan.copy(alpha = 0.25f),
                                border = BorderStroke(1.5.dp, AccentCyan),
                                modifier = Modifier
                                    .width(240.dp)
                                    .height(48.dp)
                                    .testTag("timeline_animated_clip_block")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = AccentCyan,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Animated Photo (${activeAnimatedVideo.aspectRatio.shortLabel})",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "MP4",
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = AccentCyan
                                    )
                                }
                            }
                        } else if (scenes.isNotEmpty()) {
                            scenes.forEachIndexed { index, scene ->
                                val isSelected = index == activeSceneIndex
                                val chipColor = clipColors[index % clipColors.size]
                                val clipWidth = (scene.durationSeconds * 28f).coerceIn(88f, 160f).dp
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = chipColor.copy(alpha = if (isSelected) 0.36f else 0.16f),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) Color.White else chipColor.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier
                                        .width(clipWidth)
                                        .height(48.dp)
                                        .clickable { onSelectScene(index) }
                                        .testTag("timeline_scene_clip_$index")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${index + 1}. ${scene.title}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = String.format(Locale.US, "%.1fs", scene.durationSeconds),
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color.White.copy(alpha = 0.72f)
                                        )
                                    }
                                }
                            }
                        } else {
                            // Clean dashed placeholder slots when timeline is empty
                            listOf("Hook Clip", "Demo Clip", "CTA Outro").forEachIndexed { idx, label ->
                                Box(
                                    modifier = Modifier
                                        .width(104.dp)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GlassBackground)
                                        .testTag("timeline_placeholder_clip_$idx"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawRoundRect(
                                            color = Color.White.copy(alpha = 0.25f),
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                                width = 1.dp.toPx(),
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                                            ),
                                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx())
                                        )
                                    }
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        color = TextSecondary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                // Track A1: Audio / Voiceover Waveform Placeholder
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.workspace_audio_track_label),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentEmerald,
                        letterSpacing = 1.sp
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AccentEmerald.copy(alpha = 0.12f))
                            .border(1.dp, AccentEmerald.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        // Subtle waveform bars
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val barCount = 36
                            val step = size.width / barCount
                            for (i in 0 until barCount) {
                                val normalized = ((i * 7 + 3) % 10) / 10f
                                val barH = size.height * (0.2f + normalized * 0.55f)
                                val x = i * step + step * 0.5f
                                drawLine(
                                    color = AccentEmerald.copy(alpha = 0.28f),
                                    start = Offset(x, (size.height - barH) / 2f),
                                    end = Offset(x, (size.height + barH) / 2f),
                                    strokeWidth = 2.dp.toPx()
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = AccentEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${voiceActor.voiceName} • ${musicTrack.trackTitle}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Playhead vertical indicator line spanning tracks
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .testTag("timeline_playhead")
            ) {
                val x = (size.width * progress.coerceIn(0f, 1f)).coerceIn(4f, size.width - 4f)
                drawLine(
                    color = AccentRose,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 2.dp.toPx()
                )
                drawCircle(
                    color = AccentRose,
                    radius = 4.dp.toPx(),
                    center = Offset(x, 4.dp.toPx())
                )
            }
        }
    }
}

private fun formatTimecode(seconds: Float): String {
    val total = seconds.toInt().coerceAtLeast(0)
    val mins = total / 60
    val secs = total % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

private fun parseHexColorSafe(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}
