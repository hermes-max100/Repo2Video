package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.PrimaryIndigo
import com.example.ui.theme.PrimaryLight
import com.example.ui.theme.SecondaryViolet
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextSecondary

enum class StudioHubTab(
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
) {
    SCRIPT(R.string.hub_tab_script, Icons.Default.EditNote, "hub_tab_script"),
    VOICEOVER(R.string.hub_tab_voiceover, Icons.Default.Mic, "hub_tab_voiceover"),
    ANIMATE(R.string.hub_tab_animate, Icons.Default.AutoAwesome, "hub_tab_animate"),
    PROJECTS(R.string.hub_tab_projects, Icons.Default.FolderOpen, "hub_tab_projects")
}

/**
 * Segmented Studio Hub Tab Bar placed directly beneath the main video preview workspace,
 * giving creators one-tap switching between Script Generator, Voiceover Booth, Photo Animator,
 * and Projects without losing sight of the preview & timeline.
 */
@Composable
fun StudioHubTabBar(
    selectedTab: StudioHubTab,
    onSelectTab: (StudioHubTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_hub_tab_bar"),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceCard.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, GlassBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StudioHubTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val accent = when (tab) {
                    StudioHubTab.SCRIPT -> PrimaryLight
                    StudioHubTab.VOICEOVER -> AccentEmerald
                    StudioHubTab.ANIMATE -> AccentCyan
                    StudioHubTab.PROJECTS -> SecondaryViolet
                }
                val bgModifier = if (isSelected) {
                    Modifier.background(
                        Brush.horizontalGradient(
                            listOf(PrimaryIndigo.copy(alpha = 0.55f), accent.copy(alpha = 0.28f))
                        )
                    )
                } else {
                    Modifier.background(Color.Transparent)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .then(bgModifier)
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 4.dp, vertical = 7.dp)
                        .testTag(tab.testTag),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = stringResource(tab.labelRes),
                            tint = if (isSelected) Color.White else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(tab.labelRes),
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color.White else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
