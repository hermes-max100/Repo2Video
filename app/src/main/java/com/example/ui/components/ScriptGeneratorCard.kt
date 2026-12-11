package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.NarrativeTemplate
import com.example.data.model.PromoScene
import com.example.data.model.ScriptGeneratorUiState
import com.example.data.model.ScriptPacingCalculator
import com.example.data.model.ScriptVibePreset
import com.example.data.model.ViralHookSuggestion
import com.example.data.model.VoiceActor
import com.example.data.model.VoiceoverRewriteStyle
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentRed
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
 * Interactive AI Script Generator Studio powered by Gemini 4 Hydrogen (via Firebase AI Logic).
 * Supports custom topic prompts, narrative arcs, creative vibes, viral opening hooks,
 * scene-by-scene inline editing, one-tap AI voiceover polishing, WPM pacing sync, and script copy.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScriptGeneratorCard(
    brandName: String,
    topicPrompt: String,
    selectedTemplate: NarrativeTemplate,
    selectedVibe: ScriptVibePreset,
    targetDurationSeconds: Int,
    generatorState: ScriptGeneratorUiState,
    viralHooks: List<ViralHookSuggestion>,
    isGeneratingHooks: Boolean,
    scenes: List<PromoScene>,
    activeSceneIndex: Int,
    voiceActor: VoiceActor,
    rewritingSceneIndex: Int?,
    onTopicPromptChange: (String) -> Unit,
    onSelectTemplate: (NarrativeTemplate) -> Unit,
    onSelectVibe: (ScriptVibePreset) -> Unit,
    onSelectDuration: (Int) -> Unit,
    onGenerateScript: () -> Unit,
    onGenerateViralHooks: () -> Unit,
    onApplyViralHook: (ViralHookSuggestion) -> Unit,
    onSelectScene: (Int) -> Unit,
    onUpdateSceneVoiceover: (Int, String) -> Unit,
    onRewriteSceneVoiceover: (Int, VoiceoverRewriteStyle) -> Unit,
    onSpeakScene: (PromoScene) -> Unit,
    onAutoSyncTiming: () -> Unit,
    onBuildCopyTranscript: () -> String,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    val isGenerating = generatorState is ScriptGeneratorUiState.Generating
    var copiedFeedback by remember { mutableStateOf(false) }
    var expandedSceneIndex by remember { mutableIntStateOf(0) }

    val wpm = remember(scenes) { ScriptPacingCalculator.calculateWordsPerMinute(scenes) }
    val pacingText = remember(wpm) { ScriptPacingCalculator.pacingLabel(wpm) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("script_generator_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard.copy(alpha = 0.94f)),
        border = BorderStroke(1.dp, PrimaryLight.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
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
                            .background(PrimaryIndigo.copy(alpha = 0.24f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.EditNote,
                            contentDescription = null,
                            tint = PrimaryLight,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.script_studio_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.script_studio_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryLight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Topic / Product Pitch Input
            OutlinedTextField(
                value = topicPrompt,
                onValueChange = onTopicPromptChange,
                enabled = !isGenerating,
                label = { Text(stringResource(R.string.script_topic_label)) },
                placeholder = { Text(stringResource(R.string.script_topic_placeholder)) },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryLight,
                    unfocusedBorderColor = GlassBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedLabelColor = PrimaryLight,
                    unfocusedLabelColor = TextSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("script_topic_input")
            )

            // Quick-start prompt chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "SaaS Launch" to "Launch our all-in-one SaaS platform that automates customer onboarding in 60 seconds",
                    "Mobile App" to "Showcase our new iOS and Android app with instant offline sync and dark-mode polish",
                    "AI Feature Drop" to "Announce our new real-time AI copilot that eliminates manual spreadsheet work",
                    "Dev Tool CLI" to "Show how developers deploy zero-config preview environments with one terminal command"
                ).forEach { (label, idea) ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = GlassBackground,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier
                            .clickable(enabled = !isGenerating) { onTopicPromptChange(idea) }
                            .testTag("script_idea_chip_${label.lowercase().replace(" ", "_")}")
                    ) {
                        Text(
                            text = "+ $label",
                            fontSize = 11.sp,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Narrative Arc Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Narrative Arc",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NarrativeTemplate.entries.forEach { template ->
                        val isSelected = template == selectedTemplate
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) PrimaryIndigo.copy(alpha = 0.28f) else SurfaceDark.copy(alpha = 0.85f),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) PrimaryLight else GlassBorder
                            ),
                            modifier = Modifier
                                .width(154.dp)
                                .heightIn(min = 66.dp)
                                .clickable(enabled = !isGenerating) { onSelectTemplate(template) }
                                .testTag("script_template_${template.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = template.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = template.arc,
                                    fontSize = 10.sp,
                                    color = if (isSelected) AccentCyan else TextMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 13.sp
                                )
                            }
                        }
                    }
                }
            }

            // Creative Vibe + Duration Selectors
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Creative Vibe & Duration",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(15, 30, 45, 60).forEach { sec ->
                            val selected = targetDurationSeconds == sec
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) AccentCyan.copy(alpha = 0.24f) else GlassBackground,
                                border = BorderStroke(1.dp, if (selected) AccentCyan else GlassBorder),
                                modifier = Modifier
                                    .clickable(enabled = !isGenerating) { onSelectDuration(sec) }
                                    .testTag("script_duration_${sec}s")
                            ) {
                                Text(
                                    text = "${sec}s",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (selected) AccentCyan else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScriptVibePreset.entries.forEach { vibe ->
                        val selected = vibe == selectedVibe
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) SecondaryViolet.copy(alpha = 0.28f) else GlassBackground,
                            border = BorderStroke(1.dp, if (selected) SecondaryViolet else GlassBorder),
                            modifier = Modifier
                                .clickable(enabled = !isGenerating) { onSelectVibe(vibe) }
                                .testTag("script_vibe_${vibe.name.lowercase()}")
                        ) {
                            Text(
                                text = vibe.label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Primary Action Row: Generate Script + 3 Viral Hooks
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onGenerateScript,
                    enabled = !isGenerating,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryIndigo),
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 50.dp)
                        .testTag("generate_ai_script_button")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.script_generating_cta),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.script_generate_cta),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = onGenerateViralHooks,
                    enabled = !isGenerating && !isGeneratingHooks,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(0.95f)
                        .heightIn(min = 50.dp)
                        .testTag("generate_viral_hooks_button")
                ) {
                    if (isGeneratingHooks) {
                        CircularProgressIndicator(
                            color = AccentAmber,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = stringResource(R.string.script_hooks_cta),
                            tint = AccentAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.script_hooks_cta),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Status / Progress / Error Banner
            when (generatorState) {
                is ScriptGeneratorUiState.Generating -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = generatorState.stageMessage,
                            fontSize = 11.sp,
                            color = AccentCyan,
                            fontWeight = FontWeight.Medium
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(999.dp)),
                            color = PrimaryLight,
                            trackColor = Color.White.copy(alpha = 0.14f)
                        )
                    }
                }

                is ScriptGeneratorUiState.Success -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AccentEmerald.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Script ready",
                                tint = AccentEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = generatorState.summary,
                                fontSize = 12.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                is ScriptGeneratorUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AccentRed.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("script_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Error",
                                tint = AccentRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = generatorState.message,
                                fontSize = 12.sp,
                                color = Color.White
                            )
                        }
                    }
                }

                ScriptGeneratorUiState.Idle -> Unit
            }

            // Viral Opening Hook Suggestions
            AnimatedVisibility(visible = viralHooks.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("viral_hooks_section")
                ) {
                    Text(
                        text = "Tap a Viral Hook to Apply to Scene 1",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = AccentAmber
                    )
                    viralHooks.forEachIndexed { idx, hook ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SurfaceDark.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onApplyViralHook(hook) }
                                .testTag("viral_hook_option_$idx")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = hook.angleTag,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = AccentAmber,
                                        letterSpacing = 1.sp
                                    )
                                    Text(
                                        text = "Apply →",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentCyan
                                    )
                                }
                                Text(
                                    text = hook.headline,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "\"${hook.voiceoverLine}\"",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Scene-by-Scene Interactive Script Breakdown
            if (scenes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Storyboard Script (${scenes.size} Scenes)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Pacing: $pacingText • Voice: ${voiceActor.voiceName}",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = GlassBackground,
                                border = BorderStroke(1.dp, GlassBorder),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clickable(onClick = onAutoSyncTiming)
                                    .testTag("script_auto_sync_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = stringResource(R.string.script_auto_sync),
                                        tint = AccentCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.script_auto_sync),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AccentCyan
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = GlassBackground,
                                border = BorderStroke(1.dp, GlassBorder),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clickable {
                                        val transcript = onBuildCopyTranscript()
                                        if (transcript.isNotBlank()) {
                                            clipboardManager.setText(AnnotatedString(transcript))
                                            copiedFeedback = true
                                        }
                                    }
                                    .testTag("script_copy_all_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = stringResource(R.string.script_copy_all),
                                        tint = if (copiedFeedback) AccentEmerald else TextPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (copiedFeedback) "Copied" else "Copy",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (copiedFeedback) AccentEmerald else TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    scenes.forEachIndexed { index, scene ->
                        val isExpanded = expandedSceneIndex == index
                        val isActive = activeSceneIndex == index
                        val isRewriting = rewritingSceneIndex == index

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) PrimaryIndigo.copy(alpha = 0.14f) else SurfaceDark.copy(alpha = 0.85f),
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) PrimaryLight else GlassBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("script_scene_row_$index")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectScene(index)
                                            expandedSceneIndex = if (isExpanded) -1 else index
                                        },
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
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(if (isActive) PrimaryIndigo else GlassBackground),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${index + 1}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = scene.title,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${String.format(Locale.US, "%.1fs", scene.durationSeconds)} • ${scene.emotionalPreset.label}",
                                                fontSize = 10.sp,
                                                color = TextSecondary
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { onSpeakScene(scene) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("script_speak_scene_$index")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = "Speak scene ${index + 1}",
                                                tint = AccentCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = if (isExpanded) "Collapse scene" else "Expand scene",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                if (!isExpanded) {
                                    Text(
                                        text = "\"${scene.voiceover}\"",
                                        fontSize = 12.sp,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                AnimatedVisibility(visible = isExpanded) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = scene.voiceover,
                                            onValueChange = { onUpdateSceneVoiceover(index, it) },
                                            label = { Text("Scene ${index + 1} Voiceover (${ScriptPacingCalculator.countWords(scene.voiceover)} words)") },
                                            minLines = 2,
                                            maxLines = 4,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = AccentCyan,
                                                unfocusedBorderColor = GlassBorder,
                                                focusedTextColor = TextPrimary,
                                                unfocusedTextColor = TextPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("script_scene_editor_$index")
                                        )

                                        // One-tap AI Polish chips
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoFixHigh,
                                                contentDescription = null,
                                                tint = AccentAmber,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isRewriting) "Polishing…" else "AI Polish:",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = AccentAmber
                                            )
                                            VoiceoverRewriteStyle.entries.forEach { style ->
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = GlassBackground,
                                                    border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.4f)),
                                                    modifier = Modifier
                                                        .clickable(enabled = rewritingSceneIndex == null) {
                                                            onRewriteSceneVoiceover(index, style)
                                                        }
                                                        .testTag("ai_polish_${index}_${style.name.lowercase()}")
                                                ) {
                                                    Text(
                                                        text = style.label,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
