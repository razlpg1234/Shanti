package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.PairRequest
import com.example.data.PartnerSearchState
import com.example.data.RequestStatus
import com.example.data.ShantiLocalizedStrings
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.data.shantiStrings
import kotlin.math.max

@Composable
fun IncomingRequestCard(
    request: PairRequest,
    language: AppLanguage,
    strings: ShantiLocalizedStrings,
    isBusy: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val senderRoleLabel = if (request.senderRole == UserRole.HUSBAND.value) strings.husband else strings.wife
    val message = if (language == AppLanguage.BN) {
        "${request.senderFirstName} (@${request.senderUsername}) আপনার $senderRoleLabel হিসেবে যুক্ত হতে চান।"
    } else {
        "${request.senderFirstName} (@${request.senderUsername}) ${strings.incomingRequestAction} ${senderRoleLabel.lowercase()}."
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("incoming_pair_request_card"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f),
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(8.dp),
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("decline_request_button"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.declineBtn)
                }
                Button(
                    onClick = onAccept,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("accept_request_button"),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.acceptBtn)
                }
            }
        }
    }
}

@Composable
fun PairingRequestSection(
    profile: UserProfile,
    language: AppLanguage,
    incomingRequests: List<PairRequest>,
    outgoingRequests: List<PairRequest>,
    searchState: PartnerSearchState,
    isBusy: Boolean,
    onSearch: (String) -> Unit,
    onSendRequest: () -> Unit,
    onCancelRequest: (String) -> Unit,
    onAcceptRequest: (PairRequest) -> Unit,
    onDeclineRequest: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = shantiStrings(language)
    var searchQuery by remember { mutableStateOf("") }

    val pendingIncoming = incomingRequests.filter { RequestStatus.fromValue(it.status) == RequestStatus.PENDING }
    val pendingOutgoing = outgoingRequests.firstOrNull { RequestStatus.fromValue(it.status) == RequestStatus.PENDING }
    val recentCooldown = outgoingRequests.firstOrNull { req ->
        val st = RequestStatus.fromValue(req.status)
        val until = req.resendAfter?.toDate()?.time ?: 0L
        (st == RequestStatus.DECLINED || st == RequestStatus.CANCELLED) && until > System.currentTimeMillis()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Incoming requests (shown clearly with Accept / Decline)
        pendingIncoming.forEach { req ->
            IncomingRequestCard(
                request = req,
                language = language,
                strings = strings,
                isBusy = isBusy,
                onAccept = { onAcceptRequest(req) },
                onDecline = { onDeclineRequest(req.id) },
            )
        }

        // Main Pairing Card (Request-Based Exact Search ONLY)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonSearch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = strings.pairingTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = strings.pairingSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(10.dp))
                PrivacyLockBadge(
                    label = "@${profile.username} • ${
                        if (profile.role == UserRole.HUSBAND.value) strings.husband else strings.wife
                    }",
                )

                Spacer(Modifier.height(16.dp))

                if (pendingOutgoing != null) {
                    // Sender sees "Request pending" with Cancel option
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pending_outgoing_card"),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "${strings.requestPendingTitle}: ${pendingOutgoing.receiverFirstName} (@${pendingOutgoing.receiverUsername})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = strings.requestPendingBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = { onCancelRequest(pendingOutgoing.id) },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cancel_outgoing_request_button"),
                            ) {
                                Text(strings.cancelRequestBtn)
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text(strings.searchPartnerHint) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("partner_search_input"),
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onSearch(searchQuery) },
                        enabled = searchQuery.isNotBlank() && searchState !is PartnerSearchState.Searching,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("partner_search_button"),
                    ) {
                        if (searchState is PartnerSearchState.Searching) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.searchBtn)
                        }
                    }

                    // Show exact match result (name, role, username ONLY) or clear error
                    Spacer(Modifier.height(12.dp))
                    when (searchState) {
                        is PartnerSearchState.Found -> {
                            val match = searchState.lookup
                            val roleLabel = if (match.role == UserRole.HUSBAND.value) strings.husband else strings.wife
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("partner_match_card"),
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = match.firstName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "@${match.username} • $roleLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = onSendRequest,
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("send_pair_request_button"),
                                    ) {
                                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.sendRequestBtn)
                                    }
                                }
                            }
                        }
                        is PartnerSearchState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = searchState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        else -> Unit
                    }

                    if (recentCooldown != null) {
                        val until = recentCooldown.resendAfter?.toDate()?.time ?: 0L
                        val hoursLeft = max(1L, ((until - System.currentTimeMillis()) / 3_600_000L) + 1L)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "${strings.cooldownMessagePrefix} ${hoursLeft}h",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
