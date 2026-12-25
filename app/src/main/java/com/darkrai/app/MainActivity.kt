package com.darkrai.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.darkrai.app.ui.DarkraiViewModel
import com.darkrai.app.ui.screens.AiSuiteScreen
import com.darkrai.app.ui.screens.AnalyticsDashboardScreen
import com.darkrai.app.ui.screens.LockScreen
import com.darkrai.app.ui.screens.LogoCustomiserScreen
import com.darkrai.app.ui.screens.QueueDashboardScreen
import com.darkrai.app.ui.screens.StudioScreen
import com.darkrai.app.ui.screens.VaultScreen
import com.darkrai.app.ui.theme.DarkraiColors
import com.darkrai.app.ui.theme.DarkraiTheme

private data class BottomTab(val route: String, val label: String, val icon: ImageVector)

class MainActivity : FragmentActivity() {

    private val viewModel: DarkraiViewModel by viewModels {
        val app = application as DarkraiApp
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DarkraiViewModel(app, app.container) as T
            }
        }
    }

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Optional progress notifications */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleOAuthIntent(intent)

        setContent {
            DarkraiTheme {
                val isLocked by viewModel.isLocked.collectAsState()
                val pinError by viewModel.pinError.collectAsState()
                val vaultSnap by viewModel.vaultSnapshot.collectAsState()

                if (isLocked) {
                    LaunchedEffect(vaultSnap.biometricEnabled) {
                        if (vaultSnap.biometricEnabled) launchBiometricPrompt()
                    }
                    LockScreen(
                        pinError = pinError,
                        showBiometric = vaultSnap.biometricEnabled,
                        onSubmitPin = viewModel::submitPin,
                        onTriggerBiometric = ::launchBiometricPrompt
                    )
                } else {
                    DarkraiAppShell(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "darkrai" && data.host == "oauth") {
            viewModel.handleOAuthCallback(data.toString())
            intent.data = null
        }
    }

    private fun launchBiometricPrompt() {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) return

        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    viewModel.unlockWithBiometric()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Darkrai")
            .setSubtitle("Access your private automation vault")
            .setNegativeButtonText("Use PIN")
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun DarkraiAppShell(viewModel: DarkraiViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "studio"
    val message by viewModel.statusMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        val msg = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    val tabs = listOf(
        BottomTab("studio", "Studio", Icons.Rounded.MovieFilter),
        BottomTab("ai", "AI", Icons.Rounded.AutoAwesome),
        BottomTab("queue", "Queue", Icons.Rounded.ViewAgenda),
        BottomTab("stats", "Stats", Icons.Rounded.BarChart),
        BottomTab("vault", "Vault", Icons.Rounded.Lock)
    )

    val navigateTab: (String) -> Unit = { route ->
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo("studio") { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Scaffold(
        containerColor = DarkraiColors.Background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (currentRoute != "logo_customiser") {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = DarkraiColors.Border)
                    NavigationBar(
                        containerColor = DarkraiColors.Card,
                        tonalElevation = 0.dp
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        tab.icon,
                                        contentDescription = tab.label,
                                        modifier = Modifier.height(21.dp)
                                    )
                                },
                                label = {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = tab.label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Box(
                                            modifier = Modifier
                                                .height(2.5.dp)
                                                .width(if (selected) 16.dp else 0.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(if (selected) DarkraiColors.Accent else Color.Transparent)
                                        )
                                    }
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = DarkraiColors.Ink,
                                    selectedTextColor = DarkraiColors.Ink,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = DarkraiColors.Muted,
                                    unselectedTextColor = DarkraiColors.Muted
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "studio",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable("studio") {
                StudioScreen(
                    viewModel = viewModel,
                    onOpenLogoCustomiser = { navController.navigate("logo_customiser") }
                )
            }
            composable("ai") {
                AiSuiteScreen(
                    viewModel = viewModel,
                    onJumpToStudio = { navigateTab("studio") }
                )
            }
            composable("queue") {
                QueueDashboardScreen(viewModel = viewModel)
            }
            composable("stats") {
                AnalyticsDashboardScreen(viewModel = viewModel)
            }
            composable("vault") {
                VaultScreen(viewModel = viewModel)
            }
            composable("logo_customiser") {
                LogoCustomiserScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
