package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MainTab
import com.example.data.UserProfile
import com.example.data.shantiStrings
import com.example.ui.ShantiViewModel

private data class NavItemSpec(
    val tab: MainTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

@Composable
fun MainAppShell(
    profile: UserProfile,
    viewModel: ShantiViewModel,
    onSignOut: () -> Unit,
) {
    val language by viewModel.language.collectAsStateWithLifecycle()
    val strings = shantiStrings(language)
    val incomingRequests by viewModel.incomingRequests.collectAsStateWithLifecycle()
    val outgoingRequests by viewModel.outgoingRequests.collectAsStateWithLifecycle()
    val searchState by viewModel.partnerSearchState.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val isAiThinking by viewModel.isAiThinking.collectAsStateWithLifecycle()
    val journals by viewModel.journals.collectAsStateWithLifecycle()
    val moods by viewModel.moods.collectAsStateWithLifecycle()
    val reports by viewModel.reports.collectAsStateWithLifecycle()
    val tasks by viewModel.dailyTasks.collectAsStateWithLifecycle()
    val guidance by viewModel.sharedGuidance.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    if (currentTab != MainTab.HOME) {
        BackHandler { currentTab = MainTab.HOME }
    }

    val navItems = listOf(
        NavItemSpec(MainTab.HOME, strings.navHome, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
        NavItemSpec(MainTab.CHAT, strings.navChat, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_chat"),
        NavItemSpec(MainTab.INSIGHTS, strings.navInsights, Icons.Rounded.Analytics, Icons.Outlined.Analytics, "nav_insights"),
        NavItemSpec(MainTab.GUIDANCE, strings.navGuidance, Icons.Rounded.Balance, Icons.Outlined.Balance, "nav_guidance"),
        NavItemSpec(MainTab.SETTINGS, strings.navSettings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        navItems.forEach { item ->
                            val selected = currentTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = item.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                modifier = Modifier.testTag(item.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                    ) {
                        navItems.forEach { item ->
                            val selected = currentTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = item.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.tag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        MainTab.HOME -> HomeDashboardScreen(
                            profile = profile,
                            language = language,
                            incomingRequests = incomingRequests,
                            outgoingRequests = outgoingRequests,
                            partnerSearchState = searchState,
                            moods = moods,
                            tasks = tasks,
                            isBusy = isBusy,
                            onToggleLanguage = viewModel::toggleLanguage,
                            onSearchPartner = viewModel::searchPartner,
                            onSendPairRequest = viewModel::sendPairRequest,
                            onCancelPairRequest = viewModel::cancelPairRequest,
                            onAcceptPairRequest = viewModel::acceptPairRequest,
                            onDeclinePairRequest = viewModel::declinePairRequest,
                            onLogMood = viewModel::logMood,
                            onAddTask = { viewModel.addTask(it) },
                            onToggleTask = viewModel::toggleTask,
                            onDeleteTask = viewModel::deleteTask,
                            onSubmitCheckIn = viewModel::submitWeeklyCheckIn,
                            onResumeSafetyPause = viewModel::resumeCoachingAfterSafetyPause,
                            onOpenChat = { currentTab = MainTab.CHAT },
                        )
                        MainTab.CHAT -> ChatScreen(
                            profile = profile,
                            language = language,
                            messages = messages,
                            streamingReply = streamingReply,
                            isAiThinking = isAiThinking,
                            onSendMessage = viewModel::sendChatMessage,
                            onResumeSafetyPause = viewModel::resumeCoachingAfterSafetyPause,
                            onGoToPairing = { currentTab = MainTab.HOME },
                        )
                        MainTab.INSIGHTS -> InsightsScreen(
                            language = language,
                            reports = reports,
                            journals = journals,
                            moods = moods,
                            isBusy = isBusy,
                            onGenerateReport = viewModel::generatePersonalReport,
                            onAddJournal = viewModel::addJournal,
                            onDeleteJournal = viewModel::deleteJournal,
                        )
                        MainTab.GUIDANCE -> GuidanceScreen(
                            profile = profile,
                            language = language,
                            guidanceList = guidance,
                            isBusy = isBusy,
                            onGenerateGuidance = viewModel::generateSharedGuidance,
                        )
                        MainTab.SETTINGS -> SettingsScreen(
                            profile = profile,
                            language = language,
                            isBusy = isBusy,
                            onToggleLanguage = viewModel::toggleLanguage,
                            onUnpair = viewModel::unpair,
                            onSignOut = onSignOut,
                            onDeleteAccount = {
                                viewModel.deleteAccountAndData(onDeleted = onSignOut)
                            },
                        )
                    }
                }
            }
        }
    }
}
