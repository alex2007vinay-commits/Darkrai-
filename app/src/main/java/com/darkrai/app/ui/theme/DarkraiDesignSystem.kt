package com.darkrai.app.ui.theme

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

object DarkraiColors {
    val Background = Color(0xFF0B0D12)      // Midnight canvas
    val Card = Color(0xFF12151D)            // Raised surface
    val SubtleSurface = Color(0xFF181C26)   // Inset container
    val Border = Color(0xFF252C3A)          // Visible hairline
    val BorderSoft = Color(0xFF1C2230)      // Soft card hairline
    val Ink = Color(0xFFF2F5FA)             // Primary text
    val Muted = Color(0xFF8B97AA)           // Secondary text
    val Dim = Color(0xFFAAB4C5)             // Body secondary text
    val Accent = Color(0xFFFF3D5A)          // Darkrai crimson
    val AccentDark = Color(0xFFFF9DB0)      // Crimson text on soft fill
    val AccentSoft = Color(0xFF2E141C)      // Crimson tint fill
    val SuccessBg = Color(0xFF112925)
    val SuccessText = Color(0xFF7FF0C4)
    val WarningBg = Color(0xFF2C2616)
    val WarningText = Color(0xFFFFD985)
    val ErrorBg = Color(0xFF33131A)
    val ErrorText = Color(0xFFFF8095)
    val InfoBg = Color(0xFF201A37)
    val InfoText = Color(0xFFCBB6FF)
    val OnAccent = Color(0xFFFFFFFF)
    val VideoBackdrop = Color(0xFF000000)
}

val DarkraiColorScheme = darkColorScheme(
    background = DarkraiColors.Background,
    surface = DarkraiColors.Card,
    surfaceVariant = DarkraiColors.SubtleSurface,
    primary = DarkraiColors.Accent,
    onPrimary = DarkraiColors.OnAccent,
    primaryContainer = DarkraiColors.AccentSoft,
    onPrimaryContainer = DarkraiColors.AccentDark,
    secondaryContainer = DarkraiColors.SubtleSurface,
    onSecondaryContainer = DarkraiColors.Ink,
    outline = DarkraiColors.Border,
    outlineVariant = DarkraiColors.BorderSoft,
    onBackground = DarkraiColors.Ink,
    onSurface = DarkraiColors.Ink,
    onSurfaceVariant = DarkraiColors.Muted,
    surfaceContainerLowest = DarkraiColors.Background,
    surfaceContainerLow = DarkraiColors.Background,
    surfaceContainer = DarkraiColors.Card,
    surfaceContainerHigh = DarkraiColors.SubtleSurface,
    surfaceContainerHighest = DarkraiColors.SubtleSurface,
    inverseSurface = DarkraiColors.Ink,
    inverseOnSurface = DarkraiColors.Background,
    inversePrimary = DarkraiColors.Accent
)

@Composable
fun DarkraiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkraiColorScheme,
        content = content
    )
}

@Composable
fun DarkraiScreenHeader(
    brandTag: String = "",
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(8.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (brandTag.isNotBlank()) {
                    Text(
                        text = brandTag,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        color = DarkraiColors.Muted
                    )
                }
                Text(
                    text = title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DarkraiColors.Ink,
                    letterSpacing = (-0.4).sp
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = DarkraiColors.Muted
                    )
                }
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun DarkraiCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = DarkraiColors.Card,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, DarkraiColors.BorderSoft),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun DarkraiSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        color = DarkraiColors.Muted
    )
}

@Composable
fun DarkraiChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingDotColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) DarkraiColors.AccentSoft else DarkraiColors.SubtleSurface
    val border = if (selected) DarkraiColors.Accent.copy(alpha = 0.55f) else DarkraiColors.Border
    val textColor = if (selected) Color(0xFFFFD7DE) else DarkraiColors.Dim

    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(leadingDotColor)
                )
            }
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun DarkraiSoftChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) DarkraiColors.AccentSoft else DarkraiColors.SubtleSurface
    val border = if (selected) DarkraiColors.Accent else DarkraiColors.Border
    val textColor = if (selected) Color(0xFFFFD7DE) else DarkraiColors.Dim

    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
fun DarkraiStatusPill(
    text: String,
    backgroundColor: Color = DarkraiColors.SubtleSurface,
    textColor: Color = DarkraiColors.Muted
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
fun DarkraiPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val shape = RoundedCornerShape(13.dp)
    val fill = if (enabled) {
        Brush.verticalGradient(listOf(Color(0xFFFF4D67), Color(0xFFE72A48)))
    } else {
        Brush.verticalGradient(listOf(DarkraiColors.SubtleSurface, DarkraiColors.SubtleSurface))
    }
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(fill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (enabled) DarkraiColors.OnAccent else DarkraiColors.Muted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                color = if (enabled) DarkraiColors.OnAccent else DarkraiColors.Muted
            )
        }
    }
}

@Composable
fun DarkraiSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, DarkraiColors.Border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = DarkraiColors.SubtleSurface,
            contentColor = DarkraiColors.Ink
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        modifier = modifier.height(46.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp), tint = DarkraiColors.Ink)
            Spacer(Modifier.width(6.dp))
        }
        Text(text = text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun DarkraiUnderlineTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        tabs.forEachIndexed { index, title ->
            val selected = index == selectedIndex
            Column(
                modifier = Modifier
                    .clickable { onSelect(index) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) DarkraiColors.Ink else DarkraiColors.Muted,
                    maxLines = 1
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .height(2.5.dp)
                        .width(if (selected) 36.dp else 0.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (selected) DarkraiColors.Accent else Color.Transparent)
                )
            }
        }
    }
}

@Composable
fun DarkraiEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    DarkraiCard(contentPadding = PaddingValues(28.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(DarkraiColors.SubtleSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = DarkraiColors.Muted, modifier = Modifier.size(24.dp))
            }
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Ink)
            Text(
                subtitle,
                fontSize = 12.sp,
                color = DarkraiColors.Muted,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                DarkraiSecondaryButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun InlineVideoPreview(
    uri: Uri,
    modifier: Modifier = Modifier,
    heightDp: Int = 210
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = false
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = true
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { view -> view.player = player },
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(DarkraiColors.VideoBackdrop)
    )
}
