package com.darkrai.app.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkrai.app.data.model.LogoDraft
import com.darkrai.app.data.model.LogoEmblem
import com.darkrai.app.data.model.LogoShape
import com.darkrai.app.data.model.WatermarkAnchor
import com.darkrai.app.domain.HexColorParser
import com.darkrai.app.ui.DarkraiViewModel
import com.darkrai.app.ui.theme.DarkraiCard
import com.darkrai.app.ui.theme.DarkraiChip
import com.darkrai.app.ui.theme.DarkraiColors
import com.darkrai.app.ui.theme.DarkraiPrimaryButton
import com.darkrai.app.ui.theme.DarkraiScreenHeader
import com.darkrai.app.ui.theme.DarkraiSecondaryButton
import com.darkrai.app.ui.theme.DarkraiSectionLabel
import com.darkrai.app.ui.theme.DarkraiSoftChip
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LogoCustomiserScreen(
    viewModel: DarkraiViewModel,
    onBack: () -> Unit
) {
    val draft by viewModel.logoDraft.collectAsState()
    val presets by viewModel.logoPresets.collectAsState()

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.importLogoGalleryImage(uri)
    }

    val swatches = listOf("#E11D48", "#09090B", "#3F3F46", "#FFFFFF", "#F59E0B", "#10B981", "#2563EB")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkraiColors.Background)
    ) {
        DarkraiScreenHeader(
            title = "Logo Customiser",
            subtitle = "Watermark Preset Studio",
            leading = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = DarkraiColors.Ink
                    )
                }
            },
            trailing = {
                IconButton(onClick = { viewModel.startNewLogoDraft() }) {
                    Icon(Icons.Rounded.Add, contentDescription = "New", tint = DarkraiColors.Accent)
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Transparency Checkerboard Canvas
            item {
                WatermarkCheckerPreview(draft = draft)
            }

            // Saved Presets Strip
            if (presets.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(presets, key = { it.id }) { p ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                DarkraiSoftChip(
                                    label = p.name,
                                    selected = draft.editingId == p.id,
                                    onClick = { viewModel.loadLogoPresetIntoDraft(p.id) }
                                )
                                if (presets.size > 1 && draft.editingId == p.id) {
                                    IconButton(
                                        onClick = { viewModel.deleteLogoPreset(p.id) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Delete preset",
                                            tint = DarkraiColors.Muted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Text Inputs
            item {
                DarkraiCard {
                    DarkraiSectionLabel("Watermark Text")
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = { v -> viewModel.updateLogoDraft { it.copy(name = v) } },
                        label = { Text("Preset Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = draft.handleText,
                            onValueChange = { v -> viewModel.updateLogoDraft { it.copy(handleText = v) } },
                            label = { Text("Handle") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = fieldColors(),
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = draft.subtitle,
                            onValueChange = { v -> viewModel.updateLogoDraft { it.copy(subtitle = v) } },
                            label = { Text("Subtitle") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = fieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Shape & Emblem
            item {
                DarkraiCard {
                    DarkraiSectionLabel("Container Shape")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LogoShape.entries) { shape ->
                            DarkraiChip(
                                label = shape.label,
                                selected = draft.shape == shape,
                                onClick = { viewModel.updateLogoDraft { it.copy(shape = shape) } }
                            )
                        }
                    }

                    DarkraiSectionLabel("Emblem Icon")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LogoEmblem.entries) { emb ->
                            DarkraiSoftChip(
                                label = emb.label,
                                selected = draft.emblem == emb && draft.customImagePath.isNullOrBlank(),
                                onClick = {
                                    viewModel.updateLogoDraft {
                                        it.copy(emblem = emb, customImagePath = null)
                                    }
                                }
                            )
                        }
                    }

                    DarkraiSecondaryButton(
                        text = if (draft.customImagePath.isNullOrBlank()) "Import Gallery PNG" else "Replace Custom PNG",
                        icon = Icons.Rounded.Image,
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Colors
            item {
                DarkraiCard {
                    DarkraiSectionLabel("Accent Color")
                    ColorSwatchRow(
                        swatches = swatches,
                        selectedHex = draft.accentColorHex,
                        onSelect = { hex -> viewModel.updateLogoDraft { it.copy(accentColorHex = hex) } }
                    )
                    DarkraiSectionLabel("Container Color")
                    ColorSwatchRow(
                        swatches = swatches,
                        selectedHex = draft.bgColorHex,
                        onSelect = { hex -> viewModel.updateLogoDraft { it.copy(bgColorHex = hex) } }
                    )
                    DarkraiSectionLabel("Text Color")
                    ColorSwatchRow(
                        swatches = swatches,
                        selectedHex = draft.textColorHex,
                        onSelect = { hex -> viewModel.updateLogoDraft { it.copy(textColorHex = hex) } }
                    )
                }
            }

            // Opacity, Scale & Anchor
            item {
                DarkraiCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DarkraiSectionLabel("Opacity")
                        Text("${(draft.opacity * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Ink)
                    }
                    Slider(
                        value = draft.opacity,
                        onValueChange = { v -> viewModel.updateLogoDraft { it.copy(opacity = v) } },
                        valueRange = 0.2f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = DarkraiColors.Accent, activeTrackColor = DarkraiColors.Accent)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DarkraiSectionLabel("Scale")
                        Text("${(draft.scale * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Ink)
                    }
                    Slider(
                        value = draft.scale,
                        onValueChange = { v -> viewModel.updateLogoDraft { it.copy(scale = v) } },
                        valueRange = 0.14f..0.55f,
                        colors = SliderDefaults.colors(thumbColor = DarkraiColors.Accent, activeTrackColor = DarkraiColors.Accent)
                    )

                    DarkraiSectionLabel("Anchor Position")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WatermarkAnchor.entries.forEach { anchor ->
                            val selected = draft.anchor == anchor
                            Surface(
                                color = if (selected) DarkraiColors.AccentSoft else DarkraiColors.SubtleSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) DarkraiColors.Accent else DarkraiColors.Border),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clickable { viewModel.updateLogoDraft { it.copy(anchor = anchor) } }
                            ) {
                                Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                    val align = when (anchor) {
                                        WatermarkAnchor.TOP_LEFT -> Alignment.TopStart
                                        WatermarkAnchor.TOP_RIGHT -> Alignment.TopEnd
                                        WatermarkAnchor.BOTTOM_LEFT -> Alignment.BottomStart
                                        WatermarkAnchor.BOTTOM_RIGHT -> Alignment.BottomEnd
                                        WatermarkAnchor.CENTER -> Alignment.Center
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .align(align)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(if (selected) DarkraiColors.Accent else DarkraiColors.Muted)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(6.dp)) }
        }

        Column {
            HorizontalDivider(thickness = 1.dp, color = DarkraiColors.Border)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkraiColors.Card)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                DarkraiPrimaryButton(
                    text = "Save & Set Active",
                    icon = Icons.Rounded.Save,
                    onClick = { viewModel.saveLogoPresetAndActivate() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun WatermarkCheckerPreview(draft: LogoDraft) {
    val bgColor = Color(HexColorParser.parseArgb(draft.bgColorHex, 0xFF09090B.toInt()))
    val accentColor = Color(HexColorParser.parseArgb(draft.accentColorHex, 0xFFE11D48.toInt()))
    val textColor = Color(HexColorParser.parseArgb(draft.textColorHex, 0xFFFFFFFF.toInt()))
    val customBitmap = remember(draft.customImagePath) {
        draft.customImagePath?.let { path ->
            val f = File(path)
            if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
            else null
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, DarkraiColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cell = 14.dp.toPx()
                val cols = (size.width / cell).toInt() + 1
                val rows = (size.height / cell).toInt() + 1
                for (r in 0..rows) {
                    for (c in 0..cols) {
                        val isLight = (r + c) % 2 == 0
                        drawRect(
                            color = if (isLight) Color(0xFFFFFFFF) else Color(0xFFE4E4E7),
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell, cell)
                        )
                    }
                }
            }

            val shapeObj = when (draft.shape) {
                LogoShape.NONE -> RoundedCornerShape(0.dp)
                LogoShape.PILL, LogoShape.OUTLINE -> RoundedCornerShape(50)
                LogoShape.BOX -> RoundedCornerShape(12.dp)
                LogoShape.CIRCLE_BADGE -> CircleShape
            }
            val containerBg = when (draft.shape) {
                LogoShape.NONE, LogoShape.OUTLINE -> Color.Transparent
                else -> bgColor
            }
            val borderStroke = when (draft.shape) {
                LogoShape.NONE -> null
                LogoShape.OUTLINE -> BorderStroke(2.dp, accentColor)
                else -> BorderStroke(1.5.dp, accentColor)
            }

            Surface(
                color = containerBg,
                shape = shapeObj,
                border = borderStroke,
                modifier = Modifier.alpha(draft.opacity.coerceIn(0.2f, 1.0f))
            ) {
                if (draft.shape == LogoShape.CIRCLE_BADGE) {
                    Column(
                        modifier = Modifier.size(116.dp).padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        PreviewVisual(customBitmap, draft.emblem, accentColor, containerBg, 26)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = draft.handleText.ifBlank { "@Darkrai" },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (draft.subtitle.isNotBlank()) {
                            Text(
                                text = draft.subtitle.uppercase(),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = accentColor,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (customBitmap != null || draft.emblem != LogoEmblem.NONE) {
                            PreviewVisual(customBitmap, draft.emblem, accentColor, containerBg, 24)
                        }
                        Column {
                            Text(
                                text = draft.handleText.ifBlank { "@Darkrai" },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = textColor,
                                maxLines = 1
                            )
                            if (draft.subtitle.isNotBlank()) {
                                Text(
                                    text = draft.subtitle.uppercase(),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    color = accentColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewVisual(
    customBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    emblem: LogoEmblem,
    color: Color,
    cutoutColor: Color,
    sizeDp: Int
) {
    if (customBitmap != null) {
        Image(
            bitmap = customBitmap,
            contentDescription = "Custom logo",
            modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape(4.dp))
        )
        return
    }
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension / 2f
        when (emblem) {
            LogoEmblem.NONE -> Unit
            LogoEmblem.BOLT -> {
                val p = Path().apply {
                    moveTo(cx + r * 0.16f, cy - r * 0.9f)
                    lineTo(cx - r * 0.55f, cy + r * 0.08f)
                    lineTo(cx, cy + r * 0.08f)
                    lineTo(cx - r * 0.22f, cy + r * 0.9f)
                    lineTo(cx + r * 0.55f, cy - r * 0.1f)
                    lineTo(cx + r * 0.04f, cy - r * 0.1f)
                    close()
                }
                drawPath(p, color)
            }
            LogoEmblem.PLAY -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.45f, cy - r * 0.6f)
                    lineTo(cx + r * 0.65f, cy)
                    lineTo(cx - r * 0.45f, cy + r * 0.6f)
                    close()
                }
                drawPath(p, color)
            }
            LogoEmblem.CRESCENT -> {
                drawCircle(color, radius = r * 0.78f, center = Offset(cx, cy))
                val mask = if (cutoutColor == Color.Transparent) Color(0xFFF4F4F5) else cutoutColor
                drawCircle(mask, radius = r * 0.62f, center = Offset(cx + r * 0.34f, cy - r * 0.18f))
            }
            LogoEmblem.CROWN -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.72f, cy + r * 0.45f)
                    lineTo(cx - r * 0.75f, cy - r * 0.28f)
                    lineTo(cx - r * 0.28f, cy + r * 0.05f)
                    lineTo(cx, cy - r * 0.55f)
                    lineTo(cx + r * 0.28f, cy + r * 0.05f)
                    lineTo(cx + r * 0.75f, cy - r * 0.28f)
                    lineTo(cx + r * 0.72f, cy + r * 0.45f)
                    close()
                }
                drawPath(p, color)
            }
            LogoEmblem.STAR -> {
                val p = Path()
                for (i in 0 until 10) {
                    val rad = if (i % 2 == 0) r * 0.85f else r * 0.38f
                    val ang = Math.toRadians((i * 36 - 90).toDouble())
                    val x = (cx + cos(ang) * rad).toFloat()
                    val y = (cy + sin(ang) * rad).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                drawPath(p, color)
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    swatches: List<String>,
    selectedHex: String,
    onSelect: (String) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        swatches.forEach { hex ->
            val col = Color(HexColorParser.parseArgb(hex, 0xFF09090B.toInt()))
            val selected = selectedHex.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(col)
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) DarkraiColors.Accent else DarkraiColors.Border,
                        shape = CircleShape
                    )
                    .clickable { onSelect(hex) },
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (hex.equals("#FFFFFF", true)) DarkraiColors.Ink else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = DarkraiColors.Accent,
    unfocusedBorderColor = DarkraiColors.Border
)
