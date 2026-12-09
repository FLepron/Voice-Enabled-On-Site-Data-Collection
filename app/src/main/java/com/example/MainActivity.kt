package com.example

import android.animation.ObjectAnimator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.AppDestination
import com.example.ui.MainViewModel
import com.example.ui.screens.OfflineEnginesScreen
import com.example.ui.screens.SavedQuotesScreen
import com.example.ui.screens.VoiceQuoteScreen
import com.example.ui.theme.DevisVocalTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        var keepSplashOnScreen = savedInstanceState == null
        if (keepSplashOnScreen) {
            Handler(Looper.getMainLooper()).postDelayed({
                keepSplashOnScreen = false
            }, 900L)
        }
        splashScreen.setKeepOnScreenCondition { keepSplashOnScreen }
        splashScreen.setOnExitAnimationListener { splashScreenViewProvider ->
            val splashView = splashScreenViewProvider.view
            val fadeOut = ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f).apply {
                interpolator = DecelerateInterpolator()
                duration = 260L
                doOnEnd { splashScreenViewProvider.remove() }
            }
            fadeOut.start()
        }

        enableEdgeToEdge()
        setContent {
            DevisVocalTheme {
                DevisVocalApp()
            }
        }
    }
}

private data class TopLevelDestination(
    val route: AppDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun DevisVocalApp(
    viewModel: MainViewModel = viewModel()
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val savedDevis by viewModel.savedDevis.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sttState by viewModel.sttState.collectAsStateWithLifecycle()
    val sttDiagnostics by viewModel.sttDiagnostics.collectAsStateWithLifecycle()
    val ttsStatus by viewModel.ttsStatus.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(formState.bannerFeedback) {
        val msg = formState.bannerFeedback
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBannerFeedback()
        }
    }

    val destinations = remember {
        listOf(
            TopLevelDestination(
                route = AppDestination.VoiceQuote,
                labelRes = R.string.nav_saisie,
                selectedIcon = Icons.Rounded.Mic,
                unselectedIcon = Icons.Outlined.Mic,
                testTag = "nav_saisie"
            ),
            TopLevelDestination(
                route = AppDestination.SavedQuotes,
                labelRes = R.string.nav_devis,
                selectedIcon = Icons.Rounded.Description,
                unselectedIcon = Icons.Outlined.Description,
                testTag = "nav_devis"
            ),
            TopLevelDestination(
                route = AppDestination.OfflineEngines,
                labelRes = R.string.nav_moteurs,
                selectedIcon = Icons.Rounded.Tune,
                unselectedIcon = Icons.Outlined.Tune,
                testTag = "nav_moteurs"
            )
        )
    }

    fun navigateTo(route: AppDestination) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        destinations.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            val label = stringResource(dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        destinations.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppDestination.VoiceQuote,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<AppDestination.VoiceQuote> {
                        VoiceQuoteScreen(
                            formState = formState,
                            sttState = sttState,
                            sttDiagnostics = sttDiagnostics,
                            ttsStatus = ttsStatus,
                            onToggleMic = viewModel::toggleVoiceCapture,
                            onReplayResponse = viewModel::replayLastResponse,
                            onNomChantierChange = viewModel::updateNomChantier,
                            onNomPieceChange = viewModel::updateNomPiece,
                            onDimensionChange = viewModel::updateDimensionText,
                            onPrixChange = viewModel::updatePrixAuM2Text,
                            onResetDimensions = viewModel::resetDimensions,
                            onSaveQuote = viewModel::saveCurrentQuote,
                            onOpenEnginesTab = { navigateTo(AppDestination.OfflineEngines) }
                        )
                    }

                    composable<AppDestination.SavedQuotes> {
                        SavedQuotesScreen(
                            devisList = savedDevis,
                            onOpenDevis = { devis ->
                                viewModel.loadQuoteIntoEditor(devis)
                                navigateTo(AppDestination.VoiceQuote)
                            },
                            onDeleteDevis = viewModel::deleteQuote,
                            onGoToVoiceCapture = { navigateTo(AppDestination.VoiceQuote) }
                        )
                    }

                    composable<AppDestination.OfflineEngines> {
                        OfflineEnginesScreen(
                            formState = formState,
                            settings = settings,
                            sttDiagnostics = sttDiagnostics,
                            ttsStatus = ttsStatus,
                            onSelectSttMode = viewModel::setSttMode,
                            onImportVoskZip = viewModel::importVoskModelZip,
                            onDeleteVoskModel = viewModel::deleteVoskModel,
                            onSelectTtsEngine = viewModel::selectTtsEngine,
                            onToggleAutoSpeak = viewModel::setAutoSpeak,
                            onSpeakSample = viewModel::speakSampleText
                        )
                    }
                }
            }
        }
    }
}
