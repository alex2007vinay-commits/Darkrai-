package com.darkrai.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkrai.app.ui.theme.DarkraiCard
import com.darkrai.app.ui.theme.DarkraiColors
import com.darkrai.app.ui.theme.DarkraiPrimaryButton
import com.darkrai.app.ui.theme.DarkraiSecondaryButton

@Composable
fun LockScreen(
    pinError: String?,
    showBiometric: Boolean,
    onSubmitPin: (String) -> Unit,
    onTriggerBiometric: () -> Unit
) {
    var pin by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkraiColors.Background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        DarkraiCard(contentPadding = PaddingValues(24.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkraiColors.AccentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = DarkraiColors.Accent,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = "DARKRAI",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.4.sp,
                    color = DarkraiColors.Ink
                )
                Text(
                    text = "Private automation vault locked",
                    fontSize = 12.sp,
                    color = DarkraiColors.Muted
                )

                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                    label = { Text("4–6 digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = DarkraiColors.Accent,
                        unfocusedBorderColor = DarkraiColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!pinError.isNullOrBlank()) {
                    Text(
                        text = pinError,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = DarkraiColors.Accent
                    )
                }

                Spacer(Modifier.height(2.dp))
                DarkraiPrimaryButton(
                    text = "Unlock Vault",
                    enabled = pin.length in 4..6,
                    onClick = {
                        onSubmitPin(pin)
                        pin = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (showBiometric) {
                    DarkraiSecondaryButton(
                        text = "Use Biometrics",
                        icon = Icons.Rounded.Fingerprint,
                        onClick = onTriggerBiometric,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
