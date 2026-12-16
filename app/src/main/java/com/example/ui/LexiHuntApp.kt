package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.GameScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NewsTopicsScreen
import com.example.ui.screens.PasteTextScreen
import com.example.ui.screens.TopicsScreen

const val ROUTE_HOME = "home"
const val ROUTE_GAME = "game"
const val ROUTE_PASTE = "paste"
const val ROUTE_TOPICS = "topics"
const val ROUTE_NEWS_TOPICS = "news_topics"

@Composable
fun LexiHuntApp(
    viewModel: LexiHuntViewModel = viewModel()
) {
    val navController = rememberNavController()
    val preferences by viewModel.readingPreferences.collectAsStateWithLifecycle()
    val recentCached by viewModel.recentCachedPassages.collectAsStateWithLifecycle()
    val gameState by viewModel.gameState.collectAsStateWithLifecycle()
    val loadingState by viewModel.loadingState.collectAsStateWithLifecycle()
    val wordMeaningState by viewModel.wordMeaningState.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME
    ) {
        composable(ROUTE_HOME) {
            HomeScreen(
                curatedPassages = viewModel.curatedPassages,
                recentCachedPassages = recentCached,
                preferences = preferences,
                loadingState = loadingState,
                todayDateKey = viewModel.todayDateKey(),
                onPlayHuntMode = { theme ->
                    viewModel.playHuntMode(theme) {
                        navController.navigate(ROUTE_GAME)
                    }
                },
                onOpenTopics = {
                    navController.navigate(ROUTE_TOPICS)
                },
                onOpenNewsTopics = {
                    navController.navigate(ROUTE_NEWS_TOPICS)
                },
                onPlayCampaignLevel = { level ->
                    viewModel.playCampaignLevel(level) {
                        navController.navigate(ROUTE_GAME)
                    }
                },
                onPlayDailyChallenge = {
                    viewModel.playDailyChallenge {
                        navController.navigate(ROUTE_GAME)
                    }
                },
                onPlaySpecificPassage = { doc ->
                    viewModel.playSpecificPassage(doc) {
                        navController.navigate(ROUTE_GAME)
                    }
                },
                onStartInlineCustomText = { title, rawBody, onError ->
                    viewModel.startCustomTextPassage(
                        title = title,
                        rawText = rawBody,
                        onReady = {
                            navController.navigate(ROUTE_GAME)
                        },
                        onError = onError
                    )
                },
                onOpenPasteText = {
                    navController.navigate(ROUTE_PASTE)
                },
                onUpdateCustomLevel = viewModel::setCustomLevel
            )
        }

        composable(ROUTE_TOPICS) {
            TopicsScreen(
                customLevel = preferences.customLevel,
                loadingState = loadingState,
                onBack = { navController.popBackStack() },
                onSelectTopic = { topic ->
                    viewModel.playHuntTopic(topic) {
                        navController.navigate(ROUTE_GAME)
                    }
                }
            )
        }

        composable(ROUTE_NEWS_TOPICS) {
            NewsTopicsScreen(
                customLevel = preferences.customLevel,
                loadingState = loadingState,
                onBack = { navController.popBackStack() },
                onSelectNewsTopic = { newsTopic ->
                    viewModel.playNewsTopic(newsTopic) {
                        navController.navigate(ROUTE_GAME)
                    }
                }
            )
        }

        composable(ROUTE_GAME) {
            GameScreen(
                gameState = gameState,
                elapsedSecondsFlow = viewModel.elapsedSeconds,
                loadingState = loadingState,
                preferences = preferences,
                wordMeaningState = wordMeaningState,
                onBack = { navController.popBackStack() },
                onWordTapped = viewModel::onWordTapped,
                onWordLongPressed = viewModel::onWordLongPressed,
                onDismissWordMeaning = viewModel::dismissWordMeaning,
                onUseHint = viewModel::onUseHint,
                onShrinkPassage = viewModel::onShrinkPassage,
                onRestoreFullText = viewModel::onRestoreFullText,
                onNextPassage = viewModel::loadNextPassage,
                onReplayPassage = viewModel::replayCurrentPassage,
                onDismissBanner = viewModel::dismissBanner,
                onUpdateFontSize = viewModel::setFontSize
            )
        }

        composable(ROUTE_PASTE) {
            PasteTextScreen(
                onBack = { navController.popBackStack() },
                onStartCustomPuzzle = { title, body, onError ->
                    viewModel.startCustomTextPassage(
                        title = title,
                        rawText = body,
                        onReady = {
                            navController.navigate(ROUTE_GAME) {
                                popUpTo(ROUTE_HOME)
                            }
                        },
                        onError = onError
                    )
                }
            )
        }
    }
}
