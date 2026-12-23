package com.darkrai.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkrai.app.data.local.SocialAccountEntity
import com.darkrai.app.data.local.VideoJobEntity
import com.darkrai.app.data.model.PublishedLink
import com.darkrai.app.data.model.QueueStatus
import com.darkrai.app.domain.TimeFormatters
import com.darkrai.app.network.HttpSupport
import com.darkrai.app.ui.DarkraiViewModel
import com.darkrai.app.ui.theme.DarkraiCard
import com.darkrai.app.ui.theme.DarkraiColors
import com.darkrai.app.ui.theme.DarkraiEmptyState
import com.darkrai.app.ui.theme.DarkraiPrimaryButton
import com.darkrai.app.ui.theme.DarkraiScreenHeader
import com.darkrai.app.ui.theme.DarkraiSecondaryButton
import com.darkrai.app.ui.theme.DarkraiSectionLabel
import com.darkrai.app.ui.theme.DarkraiSoftChip
import com.darkrai.app.ui.theme.DarkraiStatusPill
import com.darkrai.app.ui.theme.DarkraiUnderlineTabs
import com.darkrai.app.ui.theme.InlineVideoPreview
import kotlinx.serialization.decodeFromString
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QueueDashboardScreen(viewModel: DarkraiViewModel) {
    val jobs by viewModel.jobs.collectAsState()
    val accounts by viewModel.accounts.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var previewJobId by remember { mutableStateOf<String?>(null) }
    var editingJob by remember { mutableStateOf<VideoJobEntity?>(null) }

    val activeJob = jobs.firstOrNull {
        it.status == QueueStatus.RENDERING.name || it.status == QueueStatus.UPLOADING.name
    }
    val pendingJobs = jobs.filter {
        it.status == QueueStatus.PENDING.name || it.status == QueueStatus.FAILED.name || it.status == QueueStatus.RENDERING.name || it.status == QueueStatus.UPLOADING.name
    }
    val batchJobs = jobs.filter { it.status == QueueStatus.BATCH.name }
    val scheduledJobs = jobs.filter { it.status == QueueStatus.SCHEDULED.name }
    val publishedJobs = jobs.filter { it.status == QueueStatus.PUBLISHED.name }

    val visibleJobs = when (selectedTab) {
        0 -> pendingJobs
        1 -> batchJobs
        2 -> scheduledJobs
        else -> publishedJobs
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkraiColors.Background)
    ) {
        DarkraiScreenHeader(
            title = "Queue",
            subtitle = "Approval & Batch Dashboard",
            trailing = {
                DarkraiStatusPill(
                    text = "${jobs.size} total",
                    backgroundColor = DarkraiColors.SubtleSurface,
                    textColor = DarkraiColors.Ink
                )
            }
        )

        DarkraiUnderlineTabs(
            tabs = listOf("Pending", "Batch", "Scheduled", "Published"),
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeJob != null) {
                item {
                    DarkraiCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DarkraiSectionLabel(
                                if (activeJob.status == QueueStatus.RENDERING.name) "Rendering Clip" else "Uploading Clip"
                            )
                            Text(
                                text = "${activeJob.progress}%",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkraiColors.Accent
                            )
                        }
                        Text(
                            text = "${activeJob.title} • ${activeJob.progress}%",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkraiColors.Ink
                        )
                        LinearProgressIndicator(
                            progress = { (activeJob.progress / 100f).coerceIn(0f, 1f) },
                            color = DarkraiColors.Accent,
                            trackColor = DarkraiColors.SubtleSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "Sequential 6GB RAM-safe pipeline • Temp cache cleaned on finish",
                            fontSize = 11.sp,
                            color = DarkraiColors.Muted
                        )
                    }
                }
            }

            if (selectedTab == 1 && batchJobs.isNotEmpty()) {
                item {
                    DarkraiPrimaryButton(
                        text = "Start Batch (${batchJobs.size} clips)",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = { viewModel.startBatch() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (visibleJobs.isEmpty()) {
                item {
                    DarkraiEmptyState(
                        icon = Icons.Rounded.ViewAgenda,
                        title = "Nothing in ${listOf("Pending", "Batch", "Scheduled", "Published")[selectedTab]}",
                        subtitle = "Send clips from Studio using 'Render & Queue' or '+ Add to Batch'."
                    )
                }
            } else {
                items(visibleJobs, key = { it.id }) { job ->
                    QueueJobCard(
                        job = job,
                        accounts = accounts,
                        isPreviewOpen = previewJobId == job.id,
                        onTogglePreview = { previewJobId = if (previewJobId == job.id) null else job.id },
                        onEdit = { editingJob = job },
                        onApprovePost = { viewModel.approveAndPostNow(job) },
                        onSchedule = { viewModel.scheduleJobPlusHours(job, 2) },
                        onRetry = { viewModel.retryJob(job) },
                        onDelete = { viewModel.deleteJob(job) }
                    )
                }
            }
        }
    }

    editingJob?.let { target ->
        EditJobMetadataSheet(
            job = target,
            accounts = accounts,
            onDismiss = { editingJob = null },
            onSave = { hook, ytTitle, igCap, fbCap, tags, selectedIds ->
                viewModel.updateJobMetadata(target, hook, ytTitle, igCap, fbCap, tags, selectedIds)
                editingJob = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueueJobCard(
    job: VideoJobEntity,
    accounts: List<SocialAccountEntity>,
    isPreviewOpen: Boolean,
    onTogglePreview: () -> Unit,
    onEdit: () -> Unit,
    onApprovePost: () -> Unit,
    onSchedule: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val targetIds = remember(job.targetAccountIdsJson) {
        runCatching { HttpSupport.json.decodeFromString<List<String>>(job.targetAccountIdsJson) }.getOrDefault(emptyList())
    }
    val publishedLinks = remember(job.publishedLinksJson) {
        runCatching { HttpSupport.json.decodeFromString<List<PublishedLink>>(job.publishedLinksJson) }.getOrDefault(emptyList())
    }
    val playableUri = remember(job.renderedPath, job.sourceUri) {
        when {
            !job.renderedPath.isNullOrBlank() && File(job.renderedPath).exists() -> Uri.fromFile(File(job.renderedPath))
            job.sourceUri.isNotBlank() -> Uri.parse(job.sourceUri)
            else -> null
        }
    }

    val (pillBg, pillFg) = when (job.status) {
        QueueStatus.PUBLISHED.name -> DarkraiColors.SuccessBg to DarkraiColors.SuccessText
        QueueStatus.FAILED.name -> DarkraiColors.ErrorBg to DarkraiColors.ErrorText
        QueueStatus.SCHEDULED.name -> DarkraiColors.InfoBg to DarkraiColors.InfoText
        QueueStatus.RENDERING.name, QueueStatus.UPLOADING.name -> DarkraiColors.AccentSoft to DarkraiColors.AccentDark
        else -> DarkraiColors.SubtleSurface to DarkraiColors.Muted
    }

    DarkraiCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = job.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DarkraiColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${job.targetHeight}p • ${if (job.durationMs > 0L) TimeFormatters.formatMs(job.durationMs) else "Auto"} • ${job.effectPreset.replace("_", " ")}",
                    fontSize = 11.sp,
                    color = DarkraiColors.Muted
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (job.viralScore > 0) {
                    DarkraiStatusPill(
                        text = "Viral ${job.viralScore}",
                        backgroundColor = DarkraiColors.SuccessBg,
                        textColor = DarkraiColors.SuccessText
                    )
                }
                DarkraiStatusPill(text = job.status, backgroundColor = pillBg, textColor = pillFg)
            }
        }

        if (isPreviewOpen && playableUri != null) {
            InlineVideoPreview(uri = playableUri, heightDp = 190)
        }

        if (job.hookText.isNotBlank()) {
            Text(
                text = "\"${job.hookText}\"",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = DarkraiColors.Ink
            )
        }

        if (job.hashtags.isNotBlank()) {
            Text(job.hashtags, fontSize = 11.sp, color = DarkraiColors.Accent, maxLines = 2)
        }

        if (accounts.isNotEmpty()) {
            val activeAccs = accounts.filter { targetIds.isEmpty() || it.id in targetIds }
            if (activeAccs.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    activeAccs.forEach { acc ->
                        DarkraiStatusPill(
                            text = acc.handle,
                            backgroundColor = DarkraiColors.SubtleSurface,
                            textColor = DarkraiColors.Ink
                        )
                    }
                }
            }
        }

        job.scheduledAtMs?.let { scheduledMs ->
            val formatted = remember(scheduledMs) {
                SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault()).format(Date(scheduledMs))
            }
            Text("Scheduled: $formatted", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = DarkraiColors.InfoText)
        }

        if (!job.errorMessage.isNullOrBlank()) {
            Text(
                text = job.errorMessage,
                fontSize = 11.sp,
                color = DarkraiColors.ErrorText
            )
        }

        if (publishedLinks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                publishedLinks.forEach { link ->
                    Text("${link.platform.shortLabel} ${link.handle}: ${link.url}", fontSize = 11.sp, color = DarkraiColors.SuccessText)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (playableUri != null) {
                    IconButton(onClick = onTogglePreview, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview", tint = DarkraiColors.Ink)
                    }
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit copy", tint = DarkraiColors.Ink)
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = DarkraiColors.Muted)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (job.status) {
                    QueueStatus.FAILED.name -> {
                        DarkraiSecondaryButton("Retry", icon = Icons.Rounded.Refresh, onClick = onRetry)
                    }
                    QueueStatus.PENDING.name, QueueStatus.SCHEDULED.name -> {
                        DarkraiSecondaryButton("+2h", icon = Icons.Rounded.Schedule, onClick = onSchedule)
                        DarkraiPrimaryButton("Post Now", icon = Icons.Rounded.Send, onClick = onApprovePost)
                    }
                    else -> Unit
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditJobMetadataSheet(
    job: VideoJobEntity,
    accounts: List<SocialAccountEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, Set<String>) -> Unit
) {
    val initialIds = remember(job.targetAccountIdsJson) {
        runCatching { HttpSupport.json.decodeFromString<List<String>>(job.targetAccountIdsJson).toSet() }.getOrDefault(emptySet())
    }
    var hook by remember { mutableStateOf(job.hookText) }
    var ytTitle by remember { mutableStateOf(job.ytTitle) }
    var igCaption by remember { mutableStateOf(job.igCaption) }
    var fbCaption by remember { mutableStateOf(job.fbCaption) }
    var hashtags by remember { mutableStateOf(job.hashtags) }
    var selectedIds by remember { mutableStateOf(initialIds) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DarkraiColors.Card
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Edit Post Metadata", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DarkraiColors.Ink)
            val colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = DarkraiColors.Accent,
                unfocusedBorderColor = DarkraiColors.Border
            )
            OutlinedTextField(value = hook, onValueChange = { hook = it }, label = { Text("Hook") }, colors = colors, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = ytTitle, onValueChange = { ytTitle = it }, label = { Text("YouTube Title") }, colors = colors, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = igCaption, onValueChange = { igCaption = it }, label = { Text("Instagram Caption") }, colors = colors, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = fbCaption, onValueChange = { fbCaption = it }, label = { Text("Facebook Caption") }, colors = colors, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = hashtags, onValueChange = { hashtags = it }, label = { Text("Hashtags") }, colors = colors, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())

            if (accounts.isNotEmpty()) {
                DarkraiSectionLabel("Target Accounts")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { acc ->
                        DarkraiSoftChip(
                            label = acc.handle,
                            selected = acc.id in selectedIds,
                            onClick = {
                                selectedIds = if (acc.id in selectedIds) selectedIds - acc.id else selectedIds + acc.id
                            }
                        )
                    }
                }
            }

            DarkraiPrimaryButton(
                text = "Save Metadata",
                onClick = { onSave(hook, ytTitle, igCaption, fbCaption, hashtags, selectedIds) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}
