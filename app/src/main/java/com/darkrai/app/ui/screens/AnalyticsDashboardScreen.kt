package com.darkrai.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkrai.app.data.model.SocialPlatform
import com.darkrai.app.domain.TimeFormatters
import com.darkrai.app.ui.DarkraiViewModel
import com.darkrai.app.ui.theme.DarkraiCard
import com.darkrai.app.ui.theme.DarkraiColors
import com.darkrai.app.ui.theme.DarkraiEmptyState
import com.darkrai.app.ui.theme.DarkraiScreenHeader
import com.darkrai.app.ui.theme.DarkraiSectionLabel
import java.util.Calendar

@Composable
fun AnalyticsDashboardScreen(viewModel: DarkraiViewModel) {
    val snapshots by viewModel.analytics.collectAsState()
    val syncing by viewModel.isAnalyticsSyncing.collectAsState()

    val totalViews = snapshots.sumOf { it.views }
    val avgWatch = if (snapshots.isNotEmpty()) snapshots.map { it.avgWatchPct }.average().toFloat() else 0f
    val avgEng = if (snapshots.isNotEmpty()) snapshots.map { it.engagementPct }.average().toFloat() else 0f

    val ytViews = snapshots.filter { it.platform == SocialPlatform.YOUTUBE.name }.sumOf { it.views }
    val igViews = snapshots.filter { it.platform == SocialPlatform.INSTAGRAM.name }.sumOf { it.views }
    val fbViews = snapshots.filter { it.platform == SocialPlatform.FACEBOOK.name }.sumOf { it.views }
    val denom = totalViews.coerceAtLeast(1L).toFloat()

    // Bucket synced reach across weekdays (Mon..Sun)
    val dayBuckets = FloatArray(7)
    snapshots.forEach { snap ->
        val cal = Calendar.getInstance().apply { timeInMillis = snap.recordedAtMs }
        val dow = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            else -> 6
        }
        dayBuckets[dow] += snap.views.toFloat()
    }
    val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val topHooks = snapshots.filter { it.hookText.isNotBlank() }.sortedByDescending { it.views }.take(5)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkraiColors.Background)
    ) {
        DarkraiScreenHeader(
            title = "Stats",
            subtitle = "Platform KPIs & Reach",
            trailing = {
                IconButton(onClick = { viewModel.syncAnalyticsNow() }, enabled = !syncing) {
                    if (syncing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = DarkraiColors.Accent)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Sync Analytics", tint = DarkraiColors.Ink)
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // KPI Row
            item {
                DarkraiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        KpiMetric("Views", TimeFormatters.formatCompactCount(totalViews), Modifier.weight(1f))
                        KpiMetric("Avg Watch", "${avgWatch.toInt()}%", Modifier.weight(1f))
                        KpiMetric("Engagement", String.format("%.1f%%", avgEng), Modifier.weight(1f))
                    }
                }
            }

            if (snapshots.isEmpty()) {
                item {
                    DarkraiEmptyState(
                        icon = Icons.Rounded.BarChart,
                        title = "No Analytics Synced Yet",
                        subtitle = "Link YouTube or Instagram accounts in Vault, then tap Sync to populate real reach metrics and feed top hooks back into Viral Caretaker.",
                        actionLabel = "Sync Now",
                        onAction = { viewModel.syncAnalyticsNow() }
                    )
                }
            } else {
                // 7-Day Reach Bar Chart
                item {
                    DarkraiCard {
                        DarkraiSectionLabel("Reach by Weekday")
                        val maxVal = dayBuckets.maxOrNull()?.coerceAtLeast(1f) ?: 1f
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                        ) {
                            val barCount = 7
                            val slotW = size.width / barCount
                            val barW = slotW * 0.48f
                            dayBuckets.forEachIndexed { idx, value ->
                                val barH = ((value / maxVal) * (size.height - 10f)).coerceAtLeast(6f)
                                val left = idx * slotW + (slotW - barW) / 2f
                                val top = size.height - barH
                                drawRoundRect(
                                    color = if (value > 0f) DarkraiColors.Accent else DarkraiColors.SubtleSurface,
                                    topLeft = Offset(left, top),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(10f, 10f)
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            dayLabels.forEach { d ->
                                Text(d, fontSize = 11.sp, color = DarkraiColors.Muted)
                            }
                        }
                    }
                }

                // Platform Breakdown
                item {
                    DarkraiCard {
                        DarkraiSectionLabel("Platform Share")
                        PlatformShareRow("YouTube Shorts", ytViews / denom, ytViews)
                        PlatformShareRow("Instagram Reels", igViews / denom, igViews)
                        PlatformShareRow("Facebook Reels", fbViews / denom, fbViews)
                    }
                }

                // Top Hooks Leaderboard
                if (topHooks.isNotEmpty()) {
                    item {
                        DarkraiCard {
                            DarkraiSectionLabel("Top Hooks Leaderboard")
                            topHooks.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${idx + 1}  ${item.hookText}",
                                        fontSize = 12.sp,
                                        color = DarkraiColors.Ink,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${TimeFormatters.formatCompactCount(item.views)} views",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = DarkraiColors.Muted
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

@Composable
private fun KpiMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 11.sp, color = DarkraiColors.Muted)
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = DarkraiColors.Ink)
    }
}

@Composable
private fun PlatformShareRow(label: String, fraction: Float, views: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$label (${(fraction * 100).toInt()}%)", fontSize = 12.sp, color = DarkraiColors.Ink)
            Text(TimeFormatters.formatCompactCount(views), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Muted)
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            color = DarkraiColors.Accent,
            trackColor = DarkraiColors.SubtleSurface,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}
