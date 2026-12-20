package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppLanguage
import com.example.data.DailyTask
import com.example.data.MoodEntry
import com.example.data.PairRequest
import com.example.data.PairingStatus
import com.example.data.PartnerSearchState
import com.example.data.RequestStatus
import com.example.data.UserProfile
import com.example.data.shantiStrings

@Composable
fun HomeDashboardScreen(
    profile: UserProfile,
    language: AppLanguage,
    incomingRequests: List<PairRequest>,
    outgoingRequests: List<PairRequest>,
    partnerSearchState: PartnerSearchState,
    moods: List<MoodEntry>,
    tasks: List<DailyTask>,
    isBusy: Boolean,
    onToggleLanguage: () -> Unit,
    onSearchPartner: (String) -> Unit,
    onSendPairRequest: () -> Unit,
    onCancelPairRequest: (String) -> Unit,
    onAcceptPairRequest: (PairRequest) -> Unit,
    onDeclinePairRequest: (String) -> Unit,
    onLogMood: (Int, String?) -> Unit,
    onAddTask: (String) -> Unit,
    onToggleTask: (DailyTask) -> Unit,
    onDeleteTask: (String) -> Unit,
    onSubmitCheckIn: (Int, Int, String?) -> Unit,
    onResumeSafetyPause: () -> Unit,
    onOpenChat: () -> Unit,
) {
    val strings = shantiStrings(language)
    val isPaired = profile.pairingStatus == PairingStatus.PAIRED.value
    val pendingIncoming = incomingRequests.filter { RequestStatus.fromValue(it.status) == RequestStatus.PENDING }

    var selectedMood by remember { mutableIntStateOf(3) }
    var moodNote by remember { mutableStateOf("") }
    var newTaskTitle by remember { mutableStateOf("") }
    var showCheckInDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Serene atmospheric header card with greeting + language toggle + pairing pill
        item {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_shanti_hero),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(156.dp),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(156.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.62f),
                                        Color.Transparent,
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isPaired) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f)
                                },
                            ) {
                                Text(
                                    text = if (isPaired) {
                                        "${strings.pairedBadge} • ${profile.partnerFirstName.orEmpty()}"
                                    } else {
                                        strings.unpairedBadge
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isPaired) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                )
                            }
                            LanguageToggleChip(label = strings.langToggleLabel, onClick = onToggleLanguage)
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = if (language == AppLanguage.BN) "শুভ সময়, ${profile.firstName}" else "Peace to you, ${profile.firstName}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isPaired) {
                                "${strings.pairedWithPrefix} ${profile.partnerFirstName.orEmpty()}"
                            } else {
                                strings.appSubtitle
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Safety crisis pause banner (shown whenever safety risk is flagged)
        if (profile.safetyPaused) {
            item {
                SafetyHelplineCard(
                    strings = strings,
                    showResumeButton = true,
                    onResume = onResumeSafetyPause,
                )
            }
        }

        // If unpaired, show incoming notifications + exact request-based partner search
        if (!isPaired) {
            item {
                PairingRequestSection(
                    profile = profile,
                    language = language,
                    incomingRequests = pendingIncoming,
                    outgoingRequests = outgoingRequests,
                    searchState = partnerSearchState,
                    isBusy = isBusy,
                    onSearch = onSearchPartner,
                    onSendRequest = onSendPairRequest,
                    onCancelRequest = onCancelPairRequest,
                    onAcceptRequest = onAcceptPairRequest,
                    onDeclineRequest = onDeclinePairRequest,
                )
            }
        } else {
            item {
                // Quick CTA into private counseling chat
                Surface(
                    onClick = onOpenChat,
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_open_chat_card"),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (language == AppLanguage.BN) "ব্যক্তিগত কাউন্সেলিং সেশন" else "Private counseling session",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = strings.privateSpaceBadge,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }
        }

        // Mood tracker (1-5) + progress chart
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = strings.moodCardTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        PrivacyLockBadge(label = "1–5")
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        (1..5).forEach { score ->
                            val selected = selectedMood == score
                            Surface(
                                onClick = { selectedMood = score },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("mood_score_$score"),
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(2.dp),
                                ) {
                                    Text(
                                        text = "$score",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    Text(
                                        text = strings.moodLabels[score - 1],
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = moodNote,
                        onValueChange = { moodNote = it.take(500) },
                        label = { Text(strings.moodNoteHint) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                onLogMood(selectedMood, moodNote)
                                moodNote = ""
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_mood_button"),
                        ) {
                            Text(strings.saveMoodBtn)
                        }
                        OutlinedButton(
                            onClick = { showCheckInDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("open_checkin_button"),
                        ) {
                            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.weeklyCheckInTitle)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = strings.moodTrendTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    MoodProgressChart(
                        moods = moods,
                        emptyText = strings.moodEmptyText,
                    )
                }
            }
        }

        // Small Daily Tasks
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = strings.dailyTasksTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = newTaskTitle,
                            onValueChange = { newTaskTitle = it.take(200) },
                            label = { Text(strings.addTaskHint) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("daily_task_input"),
                        )
                        Button(
                            onClick = {
                                onAddTask(newTaskTitle)
                                newTaskTitle = ""
                            },
                            enabled = newTaskTitle.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("add_task_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = strings.addBtn)
                        }
                    }
                }
            }
        }

        items(tasks, key = { it.id }) { task ->
            Surface(
                onClick = { onToggleTask(task) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (task.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (task.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onDeleteTask(task.id) }) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete task",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        item {
            DisclaimerBanner(text = strings.disclaimerShort)
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showCheckInDialog) {
        var heard by remember { mutableFloatStateOf(3f) }
        var stress by remember { mutableFloatStateOf(3f) }
        var reflection by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCheckInDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(strings.weeklyCheckInTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${strings.feltHeardLabel} (${heard.toInt()}/5)", style = MaterialTheme.typography.bodySmall)
                    Slider(value = heard, onValueChange = { heard = it }, valueRange = 1f..5f, steps = 3)
                    Text("${strings.stressLevelLabel} (${stress.toInt()}/5)", style = MaterialTheme.typography.bodySmall)
                    Slider(value = stress, onValueChange = { stress = it }, valueRange = 1f..5f, steps = 3)
                    OutlinedTextField(
                        value = reflection,
                        onValueChange = { reflection = it.take(2000) },
                        label = { Text(strings.reflectionHint) },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSubmitCheckIn(heard.toInt(), stress.toInt(), reflection)
                        showCheckInDialog = false
                    },
                    modifier = Modifier.testTag("submit_checkin_button"),
                ) {
                    Text(strings.submitCheckInBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCheckInDialog = false }) {
                    Text(strings.cancelBtn)
                }
            },
        )
    }
}
