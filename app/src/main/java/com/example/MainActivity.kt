package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GameMode
import com.example.game.GameScreen
import com.example.game.GameStrings
import com.example.game.GameViewModel
import com.example.game.LocalGameStrings
import com.example.ui.components.PlaySeedDialog
import com.example.ui.screens.CampaignSelectScreen
import com.example.ui.screens.HangarScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayingScreen
import com.example.ui.screens.SandboxEditorScreen
import com.example.ui.theme.GravZeroTheme

class MainActivity : ComponentActivity() {

    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            GravZeroTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val parallaxOffset by viewModel.parallaxOffset.collectAsStateWithLifecycle()
                val copy = GameStrings.of(state.progress.language)
                val lifecycleOwner = LocalLifecycleOwner.current

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> viewModel.onAppResume()
                            Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> viewModel.onAppPause()
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                CompositionLocalProvider(LocalGameStrings provides copy) {
                    Crossfade(targetState = state.screen, label = "grav_zero_screen") { screen ->
                        when (screen) {
                            GameScreen.HOME -> HomeScreen(
                                state = state,
                                onPlayCampaign = viewModel::openCampaignSelect,
                                onPlayInfinite = { viewModel.startInfiniteMode(explicitSeed = null) },
                                onToggleLanguage = viewModel::toggleLanguage,
                                onToggleHaptics = viewModel::toggleHaptics,
                                onToggleMute = viewModel::toggleMute,
                                onOpenSeedDialog = viewModel::openSeedDialog,
                                onStartDaily = viewModel::startDailyChallenge,
                                onToggleParallax = viewModel::toggleParallax,
                                onResetProgress = viewModel::resetAllProgress,
                                onOpenSandbox = viewModel::openSandbox,
                                onOpenHangar = viewModel::openHangar,
                                parallaxOffset = parallaxOffset
                            )

                            GameScreen.CAMPAIGN_SELECT -> CampaignSelectScreen(
                                state = state,
                                onBack = viewModel::navigateHome,
                                onSelectLevel = viewModel::startCampaignLevel,
                                parallaxOffset = parallaxOffset
                            )

                            GameScreen.PLAYING -> PlayingScreen(
                                state = state,
                                onFrame = viewModel::onFrame,
                                onAimUpdate = viewModel::updateAim,
                                onAimCancel = viewModel::cancelAim,
                                onReleaseShot = viewModel::releaseShot,
                                onBack = {
                                    when (state.mode) {
                                        GameMode.CAMPAIGN -> viewModel.openCampaignSelect()
                                        GameMode.SANDBOX_TEST -> viewModel.openSandbox()
                                        GameMode.INFINITE -> viewModel.navigateHome()
                                    }
                                },
                                onRestart = viewModel::retryCurrentLevel,
                                onNextLevel = viewModel::nextLevel,
                                onGoHome = viewModel::navigateHome,
                                onToggleDebug = viewModel::toggleDebugVectors,
                                onToggleMute = viewModel::toggleMute,
                                onToggleLanguage = viewModel::toggleLanguage,
                                onStarReveal = viewModel::onStarReveal,
                                onOpenSeedDialog = viewModel::openSeedDialog,
                                onReplay = viewModel::startWinningReplay,
                                onSkipReplay = viewModel::skipReplay,
                                onShareCard = { viewModel.shareVictoryCard(this@MainActivity) },
                                parallaxOffset = parallaxOffset
                            )

                            GameScreen.SANDBOX -> SandboxEditorScreen(
                                state = state,
                                onBack = viewModel::navigateHome,
                                onSpecChange = viewModel::updateEditingSpec,
                                onNewDraft = viewModel::startNewSandboxDraft,
                                onLoadDraft = viewModel::loadSandboxDraft,
                                onDeleteDraft = viewModel::deleteSandboxDraft,
                                onOpenImportDialog = viewModel::openImportCodeDialog,
                                onDismissImportDialog = viewModel::dismissImportCodeDialog,
                                onClearImportError = viewModel::clearImportCodeError,
                                onSubmitImportCode = viewModel::submitImportCode,
                                onStartClearCheck = viewModel::startSandboxClearCheck,
                                onShareCard = { viewModel.shareSandboxCard(this@MainActivity) }
                            )

                            GameScreen.HANGAR -> HangarScreen(
                                state = state,
                                onBack = viewModel::navigateHome,
                                onSelectTrail = viewModel::selectTrail
                            )
                        }
                    }

                    if (state.showSeedDialog) {
                        PlaySeedDialog(
                            initialCode = state.currentSeedCode,
                            hasError = state.seedInputError,
                            onInputChanged = viewModel::clearSeedInputError,
                            onDismiss = viewModel::dismissSeedDialog,
                            onSubmit = { raw -> viewModel.submitSeedCode(raw) },
                            onRandom = { viewModel.startInfiniteMode(explicitSeed = null) }
                        )
                    }
                }
            }
        }
    }
}
