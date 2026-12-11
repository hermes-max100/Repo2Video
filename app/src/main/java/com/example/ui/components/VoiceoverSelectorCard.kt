package com.example.ui.components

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.EmotionalPreset
import com.example.data.model.MusicTrackOption
import com.example.data.model.VoiceActor
import com.example.data.model.VoiceoverTuningConfig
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
import java.util.Locale

/**
 * Interactive Voiceover Selector & Audio Booth right on the main screen.
 * Features talent selection with one-tap live auditioning, emotional delivery presets,
 * speech speed & pitch sliders, background music bed mixer, and batch voice synthesis.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceoverSelectorCard(
    selectedActor: VoiceActor,
    auditioningActor: VoiceActor?,
    tuning: VoiceoverTuningConfig,
    selectedMusicTrack: MusicTrackOption,
    isMusicPreviewing: Boolean,
    isElevenLabsConfigured: Boolean,
    isVoiceSynthesizing: Boolean,
    voiceSynthesisStage: String,
    sceneCount: Int,
    onSelectActor: (VoiceActor) -> Unit,
    onAuditionActor: (VoiceActor, EmotionalPreset) -> Unit,
    onSelectPreviewEmotion: (EmotionalPreset) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onResetTuning: () -> Unit,
    onSelectMusicTrack: (MusicTrackOption) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onToggleMusicPreview: () -> Unit,
    onStopAudio: () -> Unit,
    onSynthesizeAllScenes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "voice_wave")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave_phase"
    )

    val isAnyAudioActive = auditioningActor != null || isMusicPreviewing

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("voiceover_selector_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard.copy(alpha = 0.94f)),
        border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Engine Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentEmerald.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = AccentEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.voice_booth_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = if (isElevenLabsConfigured) "ElevenLabs Studio HD Ready" else "On-Device Neural TTS Ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentEmerald
                        )
                    }
                }

                if (isAnyAudioActive) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AccentRose.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, AccentRose),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clickable(onClick = onStopAudio)
                            .testTag("voice_stop_all_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = stringResource(R.string.voice_audition_stop),
                                tint = AccentRose,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.voice_audition_stop),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentRose
                            )
                        }
                    }
                }
            }

            // Voice Actor Cards Grid / List
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Select Narrator (${selectedActor.voiceName} active)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondary
                )

                val avatarColors = listOf(PrimaryIndigo, SecondaryViolet, AccentCyan, AccentEmerald, AccentAmber)
                VoiceActor.entries.forEachIndexed { idx, actor ->
                    val isSelected = actor == selectedActor
                    val isAuditioning = actor == auditioningActor
                    val badgeColor = avatarColors[idx % avatarColors.size]

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) PrimaryIndigo.copy(alpha = 0.22f) else SurfaceDark.copy(alpha = 0.85f),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = when {
                                isAuditioning -> AccentEmerald
                                isSelected -> PrimaryLight
                                else -> GlassBorder
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectActor(actor) }
                            .testTag("voice_actor_card_${actor.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(badgeColor.copy(alpha = 0.28f))
                                        .border(1.dp, badgeColor.copy(alpha = 0.7f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isAuditioning) {
                                        LiveMiniWaveform(
                                            phase = wavePhase,
                                            color = AccentEmerald,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        Text(
                                            text = actor.voiceName.take(1),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = actor.voiceName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = GlassBackground
                                        ) {
                                            Text(
                                                text = if (actor.isMale) "MALE" else "FEMALE",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextSecondary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${actor.style} • ${actor.bestFor}",
                                        fontSize = 11.sp,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    if (isAuditioning) {
                                        onStopAudio()
                                    } else {
                                        onSelectActor(actor)
                                        onAuditionActor(actor, tuning.previewEmotion)
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (isAuditioning) AccentEmerald.copy(alpha = 0.22f) else GlassBackground)
                                    .testTag("voice_audition_btn_${actor.name.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = if (isAuditioning) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isAuditioning) {
                                        "Stop ${actor.voiceName}"
                                    } else {
                                        "Audition ${actor.voiceName}"
                                    },
                                    tint = if (isAuditioning) AccentEmerald else AccentCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Emotional Delivery Presets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Delivery Emotion Preset",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EmotionalPreset.entries.forEach { preset ->
                        val selected = preset == tuning.previewEmotion
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) AccentCyan.copy(alpha = 0.24f) else GlassBackground,
                            border = BorderStroke(1.dp, if (selected) AccentCyan else GlassBorder),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .clickable {
                                    onSelectPreviewEmotion(preset)
                                    onAuditionActor(selectedActor, preset)
                                }
                                .testTag("voice_emotion_${preset.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = preset.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else TextSecondary
                                )
                            }
                        }
                    }
                }
                Text(
                    text = tuning.previewEmotion.sampleQuote,
                    fontSize = 11.sp,
                    color = TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Speech Speed & Pitch Sliders
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceDark.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, GlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Vocal Cadence Tuning",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = GlassBackground,
                            modifier = Modifier
                                .clickable(onClick = onResetTuning)
                                .testTag("voice_reset_tuning_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Reset vocal tuning",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Reset",
                                    fontSize = 10.sp,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Speed Slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.voice_speed_label),
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                        Text(
                            text = String.format(Locale.US, "%.2fx", tuning.speedMultiplier),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = AccentCyan
                        )
                    }
                    Slider(
                        value = tuning.speedMultiplier,
                        onValueChange = onSpeedChange,
                        valueRange = 0.75f..1.40f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_speed_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = AccentCyan,
                            activeTrackColor = AccentCyan,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        )
                    )

                    // Pitch Slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.voice_pitch_label),
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                        Text(
                            text = String.format(Locale.US, "%.2fx", tuning.pitchMultiplier),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryLight
                        )
                    }
                    Slider(
                        value = tuning.pitchMultiplier,
                        onValueChange = onPitchChange,
                        valueRange = 0.75f..1.30f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_pitch_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = PrimaryLight,
                            activeTrackColor = PrimaryIndigo,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        )
                    )
                }
            }

            // Background Music Bed Mixer
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = AccentAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Background Music Bed",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isMusicPreviewing) AccentAmber.copy(alpha = 0.25f) else GlassBackground,
                        border = BorderStroke(1.dp, if (isMusicPreviewing) AccentAmber else GlassBorder),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clickable(onClick = onToggleMusicPreview)
                            .testTag("music_preview_toggle_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isMusicPreviewing) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = if (isMusicPreviewing) "Stop music preview" else "Preview music bed",
                                tint = AccentAmber,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (isMusicPreviewing) "Stop Track" else "Preview Track",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentAmber
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MusicTrackOption.entries.forEach { track ->
                        val selected = track == selectedMusicTrack
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) AccentAmber.copy(alpha = 0.22f) else GlassBackground,
                            border = BorderStroke(1.dp, if (selected) AccentAmber else GlassBorder),
                            modifier = Modifier
                                .clickable { onSelectMusicTrack(track) }
                                .testTag("music_track_${track.name.lowercase()}")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = track.trackTitle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else TextPrimary
                                )
                                Text(
                                    text = if (track.bpm > 0) "${track.bpm} BPM • ${track.vibe}" else track.vibe,
                                    fontSize = 10.sp,
                                    color = if (selected) AccentAmber else TextMuted,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Music Bed Volume Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.voice_music_volume_label),
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                    Slider(
                        value = tuning.musicVolume,
                        onValueChange = onMusicVolumeChange,
                        valueRange = 0f..1f,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_volume_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = AccentAmber,
                            activeTrackColor = AccentAmber,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        )
                    )
                    Text(
                        text = "${(tuning.musicVolume * 100).toInt()}%",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = AccentAmber
                    )
                }
            }

            // Synthesize All Scenes CTA
            Button(
                onClick = onSynthesizeAllScenes,
                enabled = sceneCount > 0 && !isVoiceSynthesizing,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("synthesize_all_voiceovers_button")
            ) {
                if (isVoiceSynthesizing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = voiceSynthesisStage.ifBlank { "Synthesizing scene voiceovers…" },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = Color(0xFF04140D),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${stringResource(R.string.voice_synthesize_all)} (${selectedActor.voiceName} • $sceneCount clips)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF04140D)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveMiniWaveform(
    phase: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val bars = 4
        val step = size.width / bars
        for (i in 0 until bars) {
            val weight = if (i % 2 == 0) phase else (1f - phase)
            val h = size.height * (0.28f + weight * 0.62f)
            val x = i * step + step / 2f
            drawLine(
                color = color,
                start = Offset(x, (size.height - h) / 2f),
                end = Offset(x, (size.height + h) / 2f),
                strokeWidth = 2.5.dp.toPx()
            )
        }
    }
}
