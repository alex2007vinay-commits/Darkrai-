package com.darkrai.app.ui.screens

import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkrai.app.data.model.SocialPlatform
import com.darkrai.app.security.OAuthPkce
import com.darkrai.app.ui.DarkraiViewModel
import com.darkrai.app.ui.theme.DarkraiCard
import com.darkrai.app.ui.theme.DarkraiColors
import com.darkrai.app.ui.theme.DarkraiPrimaryButton
import com.darkrai.app.ui.theme.DarkraiScreenHeader
import com.darkrai.app.ui.theme.DarkraiSecondaryButton
import com.darkrai.app.ui.theme.DarkraiSectionLabel
import com.darkrai.app.ui.theme.DarkraiSoftChip
import com.darkrai.app.ui.theme.DarkraiStatusPill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(viewModel: DarkraiViewModel) {
    val context = LocalContext.current
    val snap by viewModel.vaultSnapshot.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val accounts by viewModel.accounts.collectAsState()
    val folders by viewModel.driveFolders.collectAsState()
    val isDriveLoading by viewModel.isDriveLoading.collectAsState()

    var geminiKey by remember(snap.geminiApiKey) { mutableStateOf(snap.geminiApiKey) }
    var geminiModel by remember(snap.geminiModel) { mutableStateOf(snap.geminiModel) }
    var groqKey by remember(snap.groqApiKey) { mutableStateOf(snap.groqApiKey) }
    var googleClientId by remember(snap.googleClientId) { mutableStateOf(snap.googleClientId) }
    var metaAppId by remember(snap.metaAppId) { mutableStateOf(snap.metaAppId) }
    var cloudName by remember(snap.cloudinaryCloudName) { mutableStateOf(snap.cloudinaryCloudName) }
    var cloudPreset by remember(snap.cloudinaryUnsignedPreset) { mutableStateOf(snap.cloudinaryUnsignedPreset) }
    var showKeys by remember { mutableStateOf(false) }

    var niche by remember(settings.creatorNiche) { mutableStateOf(settings.creatorNiche) }
    var autoApprove by remember(settings.autoApproveEnabled) { mutableStateOf(settings.autoApproveEnabled) }
    var threshold by remember(settings.autoApproveThreshold) { mutableFloatStateOf(settings.autoApproveThreshold.toFloat()) }
    var defaultHeight by remember(settings.defaultTargetHeight) { mutableStateOf(settings.defaultTargetHeight) }
    var scheduleHours by remember(settings.defaultScheduleHours) { mutableFloatStateOf(settings.defaultScheduleHours.toFloat()) }

    var showAddAccountSheet by remember { mutableStateOf(false) }
    var showFolderSheet by remember { mutableStateOf(false) }
    var showPinSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkraiColors.Background)
    ) {
        DarkraiScreenHeader(
            title = "Vault",
            subtitle = "Encrypted Security & Accounts",
            trailing = {
                DarkraiStatusPill(
                    text = "AES-256-GCM",
                    backgroundColor = DarkraiColors.SuccessBg,
                    textColor = DarkraiColors.SuccessText
                )
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Cloud Connections
            item {
                DarkraiCard {
                    DarkraiSectionLabel("Cloud Connections")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Google Drive & YouTube", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Ink)
                            Text(
                                if (snap.isGoogleConnected) "OAuth 2.0 PKCE active" else "Enter Google Client ID below",
                                fontSize = 11.sp,
                                color = DarkraiColors.Muted
                            )
                        }
                        if (snap.isGoogleConnected) {
                            DarkraiSecondaryButton("Disconnect", onClick = { viewModel.disconnectGoogle() })
                        } else {
                            DarkraiPrimaryButton("Connect", onClick = {
                                if (googleClientId.isBlank()) {
                                    viewModel.postMessage("Save your Google OAuth Client ID first.")
                                } else {
                                    viewModel.saveApiKeys(geminiKey, geminiModel, groqKey, googleClientId, metaAppId, cloudName, cloudPreset)
                                    val session = OAuthPkce.createSession("google")
                                    viewModel.vault.saveOAuthPkceVerifier(session.codeVerifier, session.state)
                                    val url = OAuthPkce.buildGoogleAuthUrl(googleClientId.trim(), session)
                                    runCatching {
                                        runCatching {
                                        CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url))
                                    }.onFailure {
                                        viewModel.postMessage("No browser available to open Meta OAuth.")
                                    }
                                    }.onFailure {
                                        viewModel.postMessage("No browser available to open Google OAuth.")
                                    }
                                }
                            })
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Meta Graph API v22.0", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Ink)
                            Text(
                                if (snap.isMetaConnected) "Meta token stored encrypted" else "Instagram & Facebook Reels",
                                fontSize = 11.sp,
                                color = DarkraiColors.Muted
                            )
                        }
                        DarkraiSecondaryButton(
                            text = if (snap.isMetaConnected) "Reconnect" else "Connect",
                            onClick = {
                                if (metaAppId.isBlank()) {
                                    viewModel.postMessage("Save your Meta App ID first, or add accounts manually.")
                                } else {
                                    viewModel.saveApiKeys(geminiKey, geminiModel, groqKey, googleClientId, metaAppId, cloudName, cloudPreset)
                                    val session = OAuthPkce.createSession("meta")
                                    viewModel.vault.saveOAuthPkceVerifier("", session.state)
                                    val url = OAuthPkce.buildMetaAuthUrl(metaAppId.trim(), session.state)
                                    CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url))
                                }
                            }
                        )
                    }

                    DarkraiSecondaryButton(
                        text = if (snap.driveFolderName.isNotBlank()) "Folder: ${snap.driveFolderName}" else "Pick Linked Drive Folder",
                        icon = Icons.Rounded.Folder,
                        onClick = {
                            showFolderSheet = true
                            viewModel.loadDriveFolders()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Connected Accounts (max 6)
            item {
                DarkraiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DarkraiSectionLabel("Connected Accounts (${accounts.size}/6)")
                        if (accounts.size < 6) {
                            IconButton(onClick = { showAddAccountSheet = true }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add account", tint = DarkraiColors.Accent)
                            }
                        }
                    }

                    if (accounts.isEmpty()) {
                        Text(
                            "Tap + to add up to 6 YouTube, Instagram, or Facebook accounts manually.",
                            fontSize = 12.sp,
                            color = DarkraiColors.Muted
                        )
                    } else {
                        accounts.forEach { acc ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${acc.handle} • ${acc.platform}", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = DarkraiColors.Ink)
                                    Text("ID: ${acc.externalAccountId}", fontSize = 11.sp, color = DarkraiColors.Muted)
                                }
                                Switch(
                                    checked = acc.enabled,
                                    onCheckedChange = { viewModel.toggleAccountEnabled(acc.id, it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = DarkraiColors.Accent)
                                )
                                IconButton(onClick = { viewModel.deleteAccount(acc) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = DarkraiColors.Muted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Encrypted API Keys
            item {
                DarkraiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DarkraiSectionLabel("API Keys (Encrypted)")
                        IconButton(onClick = { showKeys = !showKeys }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                if (showKeys) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle visibility",
                                tint = DarkraiColors.Muted
                            )
                        }
                    }

                    val vis = if (showKeys) VisualTransformation.None else PasswordVisualTransformation()
                    SecretField("Gemini API Key (Free Tier)", geminiKey, { geminiKey = it }, vis)
                    SecretField("Gemini Model ID", geminiModel, { geminiModel = it }, VisualTransformation.None)
                    SecretField("Groq Whisper API Key", groqKey, { groqKey = it }, vis)
                    SecretField("Google OAuth Client ID", googleClientId, { googleClientId = it }, VisualTransformation.None)
                    SecretField("Meta App ID (Optional)", metaAppId, { metaAppId = it }, VisualTransformation.None)
                    SecretField("Cloudinary Cloud Name (Optional)", cloudName, { cloudName = it }, VisualTransformation.None)
                    SecretField("Cloudinary Unsigned Preset", cloudPreset, { cloudPreset = it }, VisualTransformation.None)

                    DarkraiPrimaryButton(
                        text = "Encrypt & Save Keys",
                        icon = Icons.Rounded.Key,
                        onClick = {
                            viewModel.saveApiKeys(geminiKey, geminiModel, groqKey, googleClientId, metaAppId, cloudName, cloudPreset)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Automation Rules
            item {
                DarkraiCard {
                    DarkraiSectionLabel("Automation Rules")
                    SecretField("Creator Niche", niche, { niche = it }, VisualTransformation.None)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Default Export:", fontSize = 12.sp, color = DarkraiColors.Muted)
                        listOf(720, 1080).forEach { h ->
                            DarkraiSoftChip("${h}p", defaultHeight == h, { defaultHeight = h })
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto-Approve High Viral Score", fontSize = 13.sp, color = DarkraiColors.Ink)
                        Switch(
                            checked = autoApprove,
                            onCheckedChange = { autoApprove = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = DarkraiColors.Accent)
                        )
                    }
                    if (autoApprove) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Threshold", fontSize = 12.sp, color = DarkraiColors.Muted)
                            Text("≥ ${threshold.toInt()}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Accent)
                        }
                        Slider(
                            value = threshold,
                            onValueChange = { threshold = it },
                            valueRange = 60f..98f,
                            colors = SliderDefaults.colors(thumbColor = DarkraiColors.Accent, activeTrackColor = DarkraiColors.Accent)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Default Schedule Offset", fontSize = 12.sp, color = DarkraiColors.Muted)
                        Text("+${scheduleHours.toInt()}h", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Ink)
                    }
                    Slider(
                        value = scheduleHours,
                        onValueChange = { scheduleHours = it },
                        valueRange = 1f..12f,
                        colors = SliderDefaults.colors(thumbColor = DarkraiColors.Accent, activeTrackColor = DarkraiColors.Accent)
                    )
                    DarkraiSecondaryButton(
                        text = "Save Rules",
                        onClick = {
                            viewModel.saveAutomationRules(niche, defaultHeight, autoApprove, threshold.toInt(), scheduleHours.toInt())
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Security Preferences
            item {
                DarkraiCard {
                    DarkraiSectionLabel("Security Preferences")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Biometric Unlock", fontSize = 13.sp, color = DarkraiColors.Ink)
                        Switch(
                            checked = snap.biometricEnabled,
                            onCheckedChange = { viewModel.setBiometricEnabled(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = DarkraiColors.Accent)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DarkraiSecondaryButton(
                            text = if (snap.pinConfigured) "Change PIN" else "Set PIN",
                            icon = Icons.Rounded.Security,
                            onClick = { showPinSheet = true },
                            modifier = Modifier.weight(1f)
                        )
                        DarkraiSecondaryButton(
                            text = "Lock Now",
                            icon = Icons.Rounded.Lock,
                            onClick = { viewModel.lockNow() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (snap.pinConfigured) {
                        DarkraiSecondaryButton(
                            text = "Disable PIN Lock",
                            onClick = { viewModel.removePin() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(10.dp)) }
        }
    }

    if (showFolderSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFolderSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = DarkraiColors.Card
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Select Drive Folder", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DarkraiColors.Ink)
                if (isDriveLoading) {
                    Row(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(color = DarkraiColors.Accent)
                    }
                } else if (folders.isEmpty()) {
                    Text("No Drive folders loaded. Connect Google OAuth first.", fontSize = 13.sp, color = DarkraiColors.Muted)
                } else {
                    folders.forEach { f ->
                        Surface(
                            color = DarkraiColors.SubtleSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DarkraiColors.Border),
                            modifier = Modifier.fillMaxWidth().clickable {
                                viewModel.selectDriveFolder(f)
                                showFolderSheet = false
                            }
                        ) {
                            Text(f.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = DarkraiColors.Ink, modifier = Modifier.padding(14.dp))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showAddAccountSheet) {
        AddAccountSheet(
            onDismiss = { showAddAccountSheet = false },
            onSave = { platform, handle, displayName, externalId, token ->
                viewModel.addManualAccount(platform, handle, displayName, externalId, token)
                showAddAccountSheet = false
            }
        )
    }

    if (showPinSheet) {
        PinSetupSheet(
            onDismiss = { showPinSheet = false },
            onSave = { pin ->
                viewModel.setPin(pin)
                showPinSheet = false
            }
        )
    }
}

@Composable
private fun SecretField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    visualTransformation: VisualTransformation
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        visualTransformation = visualTransformation,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = DarkraiColors.Accent,
            unfocusedBorderColor = DarkraiColors.Border
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAccountSheet(
    onDismiss: () -> Unit,
    onSave: (SocialPlatform, String, String, String, String) -> Unit
) {
    var platform by remember { mutableStateOf(SocialPlatform.YOUTUBE) }
    var handle by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var externalId by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DarkraiColors.Card
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Add Social Account", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DarkraiColors.Ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SocialPlatform.entries.forEach { p ->
                    DarkraiSoftChip(p.shortLabel, platform == p, { platform = p })
                }
            }
            SecretField("Handle (e.g. @VoltOmni)", handle, { handle = it }, VisualTransformation.None)
            SecretField("Display Name", displayName, { displayName = it }, VisualTransformation.None)
            SecretField(
                label = when (platform) {
                    SocialPlatform.YOUTUBE -> "Channel ID"
                    SocialPlatform.INSTAGRAM -> "IG Business User ID"
                    SocialPlatform.FACEBOOK -> "Facebook Page ID"
                },
                value = externalId,
                onValueChange = { externalId = it },
                visualTransformation = VisualTransformation.None
            )
            SecretField("Access Token (encrypted in Vault)", token, { token = it }, PasswordVisualTransformation())
            DarkraiPrimaryButton(
                text = "Add Account",
                onClick = { onSave(platform, handle, displayName, externalId, token) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PinSetupSheet(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DarkraiColors.Card
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Set 4–6 Digit Vault PIN", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DarkraiColors.Ink)
            OutlinedTextField(
                value = pin,
                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                label = { Text("New PIN (4–6 digits)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DarkraiColors.Accent,
                    unfocusedBorderColor = DarkraiColors.Border
                ),
                modifier = Modifier.fillMaxWidth()
            )
            DarkraiPrimaryButton(
                text = "Enable PIN Lock",
                enabled = pin.length in 4..6,
                onClick = { onSave(pin) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}
