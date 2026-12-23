package com.darkrai.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkrai.app.data.model.AspectPreset
import com.darkrai.app.data.model.EffectPreset
import com.darkrai.app.data.model.VideoSourceType
import com.darkrai.app.domain.HexColorParser
import com.darkrai.app.domain.TimeFormatters
import com.darkrai.app.ui.DarkraiViewModel
import com.darkrai.app.ui.theme.DarkraiCard
import com.darkrai.app.ui.theme.DarkraiChip
import com.darkrai.app.ui.theme.DarkraiColors
import com.darkrai.app.ui.theme.DarkraiPrimaryButton
import com.darkrai.app.ui.theme.DarkraiScreenHeader
import com.darkrai.app.ui.theme.DarkraiSecondaryButton
import com.darkrai.app.ui.theme.DarkraiSectionLabel
import com.darkrai.app.ui.theme.DarkraiSoftChip
import com.darkrai.app.ui.theme.DarkraiStatusPill
import com.darkrai.app.ui.theme.InlineVideoPreview

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    viewModel: DarkraiViewModel,
    onOpenLogoCustomiser: () -> Unit
) {
    val context = LocalContext.current
    val draft by viewModel.studioDraft.collectAsState()
    val accounts by viewModel.accounts.collectAsState()
    val logoPresets by viewModel.logoPresets.collectAsState()
    val driveVideos by viewModel.driveVideos.collectAsState()
    val isDriveLoading by viewModel.isDriveLoading.collectAsState()

    var showDriveSheet by remember { mutableStateOf(false) }

    // OpenDocument + persistable read permission guarantees WorkManager can read the clip reliably
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val displayName = queryDisplayName(context.contentResolver, uri)
            viewModel.setLocalVideoSource(uri, displayName.substringBeforeLast("."))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkraiColors.Background)
    ) {
        DarkraiScreenHeader(
            title = "Studio",
            subtitle = "Hardware H.264 • 6GB RAM Safe",
            trailing = {
                DarkraiStatusPill(
                    text = "${draft.targetHeight}p",
                    backgroundColor = DarkraiColors.SuccessBg,
                    textColor = DarkraiColors.SuccessText
                )
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Source Clip Card
            item {
                DarkraiCard {
                    DarkraiSectionLabel("Source Clip")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DarkraiSecondaryButton(
                            text = "Phone Video",
                            icon = Icons.Rounded.VideoLibrary,
                            onClick = { videoPicker.launch(arrayOf("video/*")) },
                            modifier = Modifier.weight(1f)
                        )
                        DarkraiSecondaryButton(
                            text = "Google Drive",
                            icon = Icons.Rounded.CloudDownload,
                            onClick = {
                                showDriveSheet = true
                                viewModel.loadDriveVideos()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (draft.sourceTitle.isNotBlank()) {
                        Surface(
                            color = DarkraiColors.SubtleSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = draft.sourceTitle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = DarkraiColors.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                DarkraiStatusPill(
                                    text = if (draft.sourceType == VideoSourceType.DRIVE) "Drive"
                                    else if (draft.durationMs > 0L) TimeFormatters.formatMs(draft.durationMs)
                                    else "Local"
                                )
                            }
                        }
                    }

                    if (draft.sourceType == VideoSourceType.LOCAL && draft.sourceUri.isNotBlank()) {
                        InlineVideoPreview(uri = Uri.parse(draft.sourceUri), heightDp = 190)
                    }
                }
            }

            // Aspect & Effects Card
            item {
                DarkraiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DarkraiSectionLabel("Aspect Ratio")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(720, 1080).forEach { h ->
                                DarkraiSoftChip(
                                    label = "${h}p",
                                    selected = draft.targetHeight == h,
                                    onClick = { viewModel.updateStudio { it.copy(targetHeight = h) } }
                                )
                            }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AspectPreset.entries) { preset ->
                            DarkraiChip(
                                label = preset.label,
                                selected = draft.aspectPreset == preset,
                                onClick = { viewModel.updateStudio { it.copy(aspectPreset = preset) } }
                            )
                        }
                    }

                    DarkraiSectionLabel("GPU Effects")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(EffectPreset.entries) { fx ->
                            val swatch = Color(HexColorParser.parseArgb(fx.swatchHex, 0xFFE4E4E7.toInt()))
                            DarkraiChip(
                                label = fx.label,
                                selected = draft.effectPreset == fx,
                                leadingDotColor = swatch,
                                onClick = { viewModel.updateStudio { it.copy(effectPreset = fx) } }
                            )
                        }
                    }
                }
            }

            // Trim, Speed, Audio & Watermark Card
            item {
                DarkraiCard {
                    if (draft.durationMs > 1_000L) {
                        val maxSec = (draft.durationMs / 1000f).coerceAtLeast(1f)
                        val startSec = (draft.trimStartMs / 1000f).coerceIn(0f, maxSec)
                        val endSec = (if (draft.trimEndMs > 0L) draft.trimEndMs / 1000f else maxSec).coerceIn(startSec, maxSec)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            DarkraiSectionLabel("Trim Range")
                            Text(
                                text = "${TimeFormatters.formatMs((startSec * 1000).toLong())} – ${TimeFormatters.formatMs((endSec * 1000).toLong())}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DarkraiColors.Ink
                            )
                        }
                        RangeSlider(
                            value = startSec..endSec,
                            onValueChange = { range ->
                                viewModel.updateStudio {
                                    it.copy(
                                        trimStartMs = (range.start * 1000).toLong(),
                                        trimEndMs = (range.endInclusive * 1000).toLong()
                                    )
                                }
                            },
                            valueRange = 0f..maxSec,
                            colors = SliderDefaults.colors(
                                thumbColor = DarkraiColors.Accent,
                                activeTrackColor = DarkraiColors.Accent,
                                inactiveTrackColor = DarkraiColors.SubtleSurface
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DarkraiSectionLabel("Speed & Audio")
                        Text(
                            text = String.format("%.2fx", draft.speed),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkraiColors.Ink
                        )
                    }
                    Slider(
                        value = draft.speed,
                        onValueChange = { v -> viewModel.updateStudio { it.copy(speed = v) } },
                        valueRange = 0.75f..2.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = DarkraiColors.Accent,
                            activeTrackColor = DarkraiColors.Accent,
                            inactiveTrackColor = DarkraiColors.SubtleSurface
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mute Audio", fontSize = 13.sp, color = DarkraiColors.Ink)
                        Switch(
                            checked = draft.muteAudio,
                            onCheckedChange = { checked -> viewModel.updateStudio { it.copy(muteAudio = checked) } },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = DarkraiColors.Accent
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Burn-in Watermark", fontSize = 13.sp, color = DarkraiColors.Ink)
                        Switch(
                            checked = draft.watermarkEnabled,
                            onCheckedChange = { checked -> viewModel.updateStudio { it.copy(watermarkEnabled = checked) } },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = DarkraiColors.Accent
                            )
                        )
                    }

                    if (draft.watermarkEnabled && logoPresets.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(logoPresets, key = { it.id }) { preset ->
                                DarkraiSoftChip(
                                    label = preset.name,
                                    selected = draft.watermarkPresetId == preset.id,
                                    onClick = { viewModel.applyLogoPresetToStudio(preset.id) }
                                )
                            }
                        }
                    }

                    DarkraiSecondaryButton(
                        text = "Logo Customiser Studio",
                        icon = Icons.Rounded.Palette,
                        onClick = onOpenLogoCustomiser,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Target Accounts Card
            if (accounts.isNotEmpty()) {
                item {
                    DarkraiCard {
                        DarkraiSectionLabel("Target Accounts")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            accounts.forEach { acc ->
                                DarkraiSoftChip(
                                    label = acc.handle,
                                    selected = acc.id in draft.selectedAccountIds,
                                    onClick = { viewModel.toggleStudioAccount(acc.id) }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(6.dp)) }
        }

        // Bottom Sticky Action Bar
        Column {
            HorizontalDivider(thickness = 1.dp, color = DarkraiColors.Border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkraiColors.Card)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DarkraiPrimaryButton(
                    text = "Render & Queue",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = { viewModel.submitStudioDraft(startImmediately = true) },
                    modifier = Modifier.weight(1.3f)
                )
                DarkraiSecondaryButton(
                    text = "Add to Batch",
                    icon = Icons.Rounded.Add,
                    onClick = { viewModel.submitStudioDraft(startImmediately = false) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showDriveSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDriveSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = DarkraiColors.Card
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Google Drive Clips", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DarkraiColors.Ink)
                if (isDriveLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = DarkraiColors.Accent)
                    }
                } else if (driveVideos.isEmpty()) {
                    Text(
                        "No Drive videos loaded. Connect Google OAuth & pick a folder in Vault.",
                        fontSize = 13.sp,
                        color = DarkraiColors.Muted,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    driveVideos.forEach { clip ->
                        Surface(
                            color = DarkraiColors.SubtleSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DarkraiColors.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setDriveVideoSource(clip)
                                    showDriveSheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = clip.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = DarkraiColors.Ink,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                DarkraiStatusPill(TimeFormatters.formatBytes(clip.sizeBytes))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

private fun queryDisplayName(resolver: android.content.ContentResolver, uri: Uri): String =
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull().orEmpty().ifBlank { "clip_${System.currentTimeMillis() % 10_000}.mp4" }
