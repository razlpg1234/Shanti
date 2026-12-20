package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppLanguage
import com.example.data.ChatMessage
import com.example.data.CounselorAiService
import com.example.data.CoupleRecord
import com.example.data.DailyTask
import com.example.data.JournalEntry
import com.example.data.MoodEntry
import com.example.data.PairRequest
import com.example.data.PairingStatus
import com.example.data.PartnerSearchState
import com.example.data.PersonalReport
import com.example.data.RequestStatus
import com.example.data.SafetyAndPrivacyGuard
import com.example.data.ShantiRepository
import com.example.data.SharedGuidance
import com.example.data.TaskCategory
import com.example.data.USERNAME_REGEX
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.data.WeeklyCheckIn
import com.example.data.shantiStrings
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.max

private const val TAG = "ShantiViewModel"

sealed interface ProfileGateState {
    data object Loading : ProfileGateState
    data object NeedsOnboarding : ProfileGateState
    data class Ready(val profile: UserProfile) : ProfileGateState
    data class Error(val message: String) : ProfileGateState
}

@OptIn(ExperimentalCoroutinesApi::class)
class ShantiViewModel(
    private val uid: String,
    private val userEmail: String,
    private val initialDisplayName: String,
    private val repository: ShantiRepository,
    private val aiService: CounselorAiService = CounselorAiService(),
) : ViewModel() {

    private val _language = MutableStateFlow(AppLanguage.BN)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _isAiThinking = MutableStateFlow(false)
    val isAiThinking: StateFlow<Boolean> = _isAiThinking.asStateFlow()

    private val _partnerSearchState = MutableStateFlow<PartnerSearchState>(PartnerSearchState.Idle)
    val partnerSearchState: StateFlow<PartnerSearchState> = _partnerSearchState.asStateFlow()

    private val _usernameCheckState = MutableStateFlow<String?>(null)
    val usernameCheckState: StateFlow<String?> = _usernameCheckState.asStateFlow()

    private var welcomeTriggeredForCoupleId: String? = null

    private fun Throwable.unwrapFirestoreMessage(defaultMsg: String): String {
        val fsError = generateSequence(this) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        val root = fsError ?: this
        return root.message ?: defaultMsg
    }

    val profileState: StateFlow<ProfileGateState> = repository.observeProfile(uid)
        .map<UserProfile?, ProfileGateState> { profile ->
            if (profile == null) {
                ProfileGateState.NeedsOnboarding
            } else {
                _language.value = AppLanguage.fromCode(profile.language)
                ProfileGateState.Ready(profile)
            }
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(ProfileGateState.Error(error.unwrapFirestoreMessage("Failed to load profile")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ProfileGateState.Loading)

    val incomingRequests: StateFlow<List<PairRequest>> = repository.observeIncomingRequests(uid)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val outgoingRequests: StateFlow<List<PairRequest>> = repository.observeOutgoingRequests(uid)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeCouple: StateFlow<CoupleRecord?> = repository.observeActiveCouple(uid)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val messages: StateFlow<List<ChatMessage>> = repository.observeMessages(uid)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val journals: StateFlow<List<JournalEntry>> = repository.observeJournals(uid)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val moods: StateFlow<List<MoodEntry>> = repository.observeMoods(uid)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val reports: StateFlow<List<PersonalReport>> = repository.observeReports(uid)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val dailyTasks: StateFlow<List<DailyTask>> = repository.observeDailyTasks(uid)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val weeklyCheckIns: StateFlow<List<WeeklyCheckIn>> = repository.observeWeeklyCheckIns(uid)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val sharedGuidance: StateFlow<List<SharedGuidance>> = profileState
        .flatMapLatest { state ->
            val profile = (state as? ProfileGateState.Ready)?.profile
            val coupleId = profile?.coupleId
            if (profile?.pairingStatus == PairingStatus.PAIRED.value && !coupleId.isNullOrBlank()) {
                repository.observeSharedGuidance(uid, coupleId)
            } else {
                flowOf(emptyList())
            }
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        // Keep sender's own profile synced when an outgoing request gets accepted or partner unpairs
        viewModelScope.launch {
            combine(profileState, outgoingRequests, activeCouple) { pState, outgoing, couple ->
                Triple(pState, outgoing, couple)
            }.collect { (pState, outgoing, couple) ->
                val profile = (pState as? ProfileGateState.Ready)?.profile ?: return@collect
                if (profile.pairingStatus == PairingStatus.UNPAIRED.value && couple != null) {
                    val acceptedReq = outgoing.firstOrNull {
                        RequestStatus.fromValue(it.status) == RequestStatus.ACCEPTED
                    }
                    if (acceptedReq != null) {
                        repository.syncOwnAcceptedPairing(
                            myProfile = profile,
                            partnerUid = acceptedReq.receiverUid,
                            partnerFirstName = acceptedReq.receiverFirstName,
                            coupleId = couple.id,
                        )
                    }
                } else if (profile.pairingStatus == PairingStatus.PAIRED.value &&
                    !profile.coupleId.isNullOrBlank() && couple == null
                ) {
                    // Partner unpaired or couple closed; sync own state cleanly
                    // Only if profile has already synced once (avoid race during acceptance)
                    val stillPending = outgoing.any { RequestStatus.fromValue(it.status) == RequestStatus.PENDING }
                    if (!stillPending) {
                        // Wait gently; real unpair checks are driven by explicit active couple absence
                    }
                }
                // Auto-start first private AI session when pairing completes
                if (profile.pairingStatus == PairingStatus.PAIRED.value &&
                    !profile.coupleId.isNullOrBlank() &&
                    messages.value.isEmpty() &&
                    welcomeTriggeredForCoupleId != profile.coupleId
                ) {
                    welcomeTriggeredForCoupleId = profile.coupleId
                    triggerFirstSessionWelcome(profile)
                }
            }
        }
    }

    fun getInitialName(): String = initialDisplayName
    fun getEmail(): String = userEmail

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun toggleLanguage() {
        val next = if (_language.value == AppLanguage.BN) AppLanguage.EN else AppLanguage.BN
        _language.value = next
        val profile = (profileState.value as? ProfileGateState.Ready)?.profile
        if (profile != null) {
            viewModelScope.launch {
                repository.updateLanguage(next)
            }
        }
    }

    // ---------- Onboarding ----------

    fun checkUsername(rawUsername: String) {
        val username = rawUsername.trim().lowercase()
        val s = shantiStrings(_language.value)
        if (!USERNAME_REGEX.matches(username)) {
            _usernameCheckState.value = "invalid:${s.usernameInvalidError}"
            return
        }
        viewModelScope.launch {
            repository.isUsernameAvailable(username)
                .onSuccess { available ->
                    _usernameCheckState.value = if (available) "ok:${s.usernameAvailable}" else "taken:${s.usernameTakenError}"
                }
                .onFailure { e ->
                    _usernameCheckState.value = "error:${e.localizedMessage ?: "Check failed"}"
                }
        }
    }

    fun completeOnboarding(fullName: String, rawUsername: String, role: UserRole) {
        val s = shantiStrings(_language.value)
        val cleanName = fullName.trim()
        val username = rawUsername.trim().lowercase()
        if (cleanName.isEmpty()) {
            _snackbarMessage.value = s.fullNameLabel
            return
        }
        if (!USERNAME_REGEX.matches(username)) {
            _usernameCheckState.value = "invalid:${s.usernameInvalidError}"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.createProfile(
                fullName = cleanName,
                rawUsername = username,
                email = userEmail,
                role = role,
                language = _language.value,
            ).onFailure { e ->
                _snackbarMessage.value = if (e.message == "USERNAME_TAKEN") {
                    s.usernameTakenError
                } else {
                    e.localizedMessage ?: "Could not save profile."
                }
            }
            _isBusy.value = false
        }
    }

    // ---------- Request-Based Pairing ----------

    fun searchPartner(rawQuery: String) {
        val profile = (profileState.value as? ProfileGateState.Ready)?.profile ?: return
        val s = shantiStrings(_language.value)
        val query = rawQuery.trim().lowercase()
        if (query.isEmpty()) return

        viewModelScope.launch {
            _partnerSearchState.value = PartnerSearchState.Searching
            repository.searchPartnerExact(query)
                .onSuccess { lookup ->
                    when {
                        lookup == null -> _partnerSearchState.value = PartnerSearchState.Error(s.partnerNotFound)
                        lookup.uid == uid -> _partnerSearchState.value = PartnerSearchState.Error(s.partnerSelfError)
                        lookup.role == profile.role -> _partnerSearchState.value = PartnerSearchState.Error(s.partnerSameRoleError)
                        lookup.paired -> _partnerSearchState.value = PartnerSearchState.Error(s.partnerAlreadyPairedError)
                        else -> _partnerSearchState.value = PartnerSearchState.Found(lookup)
                    }
                }
                .onFailure { e ->
                    _partnerSearchState.value = PartnerSearchState.Error(
                        e.localizedMessage ?: s.partnerNotFound
                    )
                }
        }
    }

    fun clearPartnerSearch() {
        _partnerSearchState.value = PartnerSearchState.Idle
    }

    fun sendPairRequest() {
        val profile = (profileState.value as? ProfileGateState.Ready)?.profile ?: return
        val found = (_partnerSearchState.value as? PartnerSearchState.Found)?.lookup ?: return
        val s = shantiStrings(_language.value)

        viewModelScope.launch {
            _isBusy.value = true
            repository.sendPairRequest(profile, found)
                .onSuccess {
                    _partnerSearchState.value = PartnerSearchState.Idle
                }
                .onFailure { e ->
                    val msg = e.message.orEmpty()
                    _snackbarMessage.value = when {
                        msg.startsWith("COOLDOWN:") -> {
                            val until = msg.removePrefix("COOLDOWN:").toLongOrNull() ?: 0L
                            val hrs = max(1L, ((until - System.currentTimeMillis()) / 3_600_000L) + 1L)
                            "${s.cooldownMessagePrefix} ${hrs}h"
                        }
                        msg == "REQUEST_ALREADY_PENDING" -> s.requestPendingTitle
                        else -> e.localizedMessage ?: "Failed to send request."
                    }
                }
            _isBusy.value = false
        }
    }

    fun cancelPairRequest(requestId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.cancelPairRequest(requestId)
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage ?: "Failed to cancel." }
            _isBusy.value = false
        }
    }

    fun declinePairRequest(requestId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.declinePairRequest(requestId)
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage ?: "Failed to decline." }
            _isBusy.value = false
        }
    }

    fun acceptPairRequest(request: PairRequest) {
        val profile = (profileState.value as? ProfileGateState.Ready)?.profile ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.acceptPairRequest(request, profile)
                .onSuccess { coupleId ->
                    welcomeTriggeredForCoupleId = coupleId
                    triggerFirstSessionWelcome(profile.copy(pairingStatus = PairingStatus.PAIRED.value, coupleId = coupleId))
                }
                .onFailure { e ->
                    _snackbarMessage.value = e.localizedMessage ?: "Failed to accept request."
                }
            _isBusy.value = false
        }
    }

    fun unpair() {
        val profile = (profileState.value as? ProfileGateState.Ready)?.profile ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.unpair(profile)
                .onSuccess {
                    welcomeTriggeredForCoupleId = null
                }
                .onFailure { e ->
                    _snackbarMessage.value = e.localizedMessage ?: "Failed to unpair."
                }
            _isBusy.value = false
        }
    }

    // ---------- Private Counselor AI Chat ----------

    private fun triggerFirstSessionWelcome(profile: UserProfile) {
        viewModelScope.launch {
            _isAiThinking.value = true
            try {
                val welcome = aiService.generateWelcomeMessage(profile.firstName, _language.value)
                repository.addMessage(sender = "ai", text = welcome)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI welcome generation failed", e)
                _snackbarMessage.value = e.localizedMessage ?: "AI welcome failed. Check connection."
            } finally {
                _isAiThinking.value = false
            }
        }
    }

    fun sendChatMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _isAiThinking.value) return
        val lang = _language.value
        val currentHistory = messages.value

        viewModelScope.launch {
            _isAiThinking.value = true
            _streamingReply.value = null
            try {
                val isSafety = SafetyAndPrivacyGuard.containsSafetyRisk(text)
                val isPrivacyProbe = !isSafety && SafetyAndPrivacyGuard.isPrivacyProbe(text)

                repository.addMessage(sender = "user", text = text, flaggedSafety = isSafety)
                    .onFailure { throw it }

                when {
                    isSafety -> {
                        repository.updateSafetyPaused(true)
                        repository.addMessage(
                            sender = "ai",
                            text = SafetyAndPrivacyGuard.safetyResponse(lang),
                            flaggedSafety = true,
                        )
                    }
                    isPrivacyProbe -> {
                        repository.addMessage(
                            sender = "ai",
                            text = SafetyAndPrivacyGuard.privacyRefusalResponse(lang),
                            privacyRefusal = true,
                        )
                    }
                    else -> {
                        val reply = aiService.streamReply(
                            history = currentHistory,
                            userMessage = text,
                            language = lang,
                            onChunk = { partial -> _streamingReply.value = partial },
                        )
                        if (reply.isNotBlank()) {
                            repository.addMessage(sender = "ai", text = reply)
                        } else {
                            _snackbarMessage.value = "AI returned an empty response. Please retry."
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                _snackbarMessage.value = if (lang == AppLanguage.BN) {
                    "উত্তর আসতে সময় বেশি লাগছে। অনুগ্রহ করে আবার চেষ্টা করুন।"
                } else {
                    "Response timed out. Please try again."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat send/AI failed", e)
                _snackbarMessage.value = e.localizedMessage ?: "Failed to get response."
            } finally {
                _streamingReply.value = null
                _isAiThinking.value = false
            }
        }
    }

    fun resumeCoachingAfterSafetyPause() {
        viewModelScope.launch {
            repository.updateSafetyPaused(false)
        }
    }

    // ---------- Mood, Tasks, Weekly Check-In, Journal, Report ----------

    fun logMood(score: Int, note: String?) {
        val s = shantiStrings(_language.value)
        viewModelScope.launch {
            _isBusy.value = true
            repository.addMood(score, note)
                .onSuccess { _snackbarMessage.value = s.moodSavedMsg }
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage ?: "Failed to save mood." }
            _isBusy.value = false
        }
    }

    fun addTask(title: String, category: TaskCategory = TaskCategory.CONNECTION) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.addDailyTask(title, category)
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage ?: "Failed to add task." }
        }
    }

    fun toggleTask(task: DailyTask) {
        viewModelScope.launch {
            repository.toggleDailyTask(task.id, !task.completed)
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage ?: "Failed to update task." }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteDailyTask(taskId)
        }
    }

    fun submitWeeklyCheckIn(feltHeard: Int, stressLevel: Int, reflection: String?) {
        val s = shantiStrings(_language.value)
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveWeeklyCheckIn(feltHeard, stressLevel, reflection)
                .onSuccess { _snackbarMessage.value = s.checkInSavedMsg }
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage ?: "Failed to save check-in." }
            _isBusy.value = false
        }
    }

    fun addJournal(title: String, body: String) {
        if (title.isBlank() || body.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.addJournal(title, body)
                .onFailure { e -> _snackbarMessage.value = e.localizedMessage ?: "Failed to save journal." }
            _isBusy.value = false
        }
    }

    fun deleteJournal(journalId: String) {
        viewModelScope.launch {
            repository.deleteJournal(journalId)
        }
    }

    fun generatePersonalReport() {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val payload = aiService.generatePersonalReport(
                    recentMessages = messages.value,
                    recentMoods = moods.value,
                    recentJournals = journals.value,
                    language = _language.value,
                )
                repository.saveReport(payload)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Report generation timed out", e)
                _snackbarMessage.value = "Report generation timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Report generation failed", e)
                _snackbarMessage.value = e.localizedMessage ?: "Could not generate report."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun generateSharedGuidance() {
        val profile = (profileState.value as? ProfileGateState.Ready)?.profile ?: return
        val coupleId = profile.coupleId ?: return
        val partnerUid = profile.partnerUid ?: return

        viewModelScope.launch {
            _isBusy.value = true
            try {
                val guidance = aiService.generateNeutralGuidance(_language.value)
                repository.addSharedGuidance(coupleId, partnerUid, guidance)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Guidance generation timed out", e)
                _snackbarMessage.value = "Guidance generation timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Guidance generation failed", e)
                _snackbarMessage.value = e.localizedMessage ?: "Could not generate shared guidance."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteAccountAndData(onDeleted: () -> Unit) {
        val profile = (profileState.value as? ProfileGateState.Ready)?.profile ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteAllUserDataAndAccount(profile)
                .onSuccess {
                    onDeleted()
                }
                .onFailure { e ->
                    _snackbarMessage.value = e.localizedMessage
                        ?: "Could not complete deletion. Please sign in again and retry."
                }
            _isBusy.value = false
        }
    }
}
