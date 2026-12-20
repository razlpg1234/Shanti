package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest

val USERNAME_REGEX = Regex("^[a-z0-9_]{4,24}$")

fun sha256EmailHash(email: String): String {
    val normalized = email.trim().lowercase()
    val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

fun extractFirstName(fullName: String): String =
    fullName.trim().split(Regex("\\s+")).firstOrNull().orEmpty().take(40).ifBlank { "Friend" }

fun makePairId(uidA: String, uidB: String): String =
    listOf(uidA, uidB).sorted().joinToString("_")

enum class AppLanguage(val code: String) {
    BN("bn"),
    EN("en");

    companion object {
        fun fromCode(raw: String?): AppLanguage =
            entries.firstOrNull { it.code == raw } ?: BN
    }
}

enum class UserRole(val value: String) {
    HUSBAND("husband"),
    WIFE("wife");

    fun opposite(): UserRole = if (this == HUSBAND) WIFE else HUSBAND

    companion object {
        fun fromValue(raw: String?): UserRole =
            entries.firstOrNull { it.value == raw } ?: HUSBAND
    }
}

enum class PairingStatus(val value: String) {
    UNPAIRED("unpaired"),
    PAIRED("paired");

    companion object {
        fun fromValue(raw: String?): PairingStatus =
            entries.firstOrNull { it.value == raw } ?: UNPAIRED
    }
}

enum class RequestStatus(val value: String) {
    PENDING("pending"),
    ACCEPTED("accepted"),
    DECLINED("declined"),
    CANCELLED("cancelled");

    companion object {
        fun fromValue(raw: String?): RequestStatus =
            entries.firstOrNull { it.value == raw } ?: PENDING
    }
}

enum class TaskCategory(val value: String) {
    CONNECTION("connection"),
    LISTENING("listening"),
    SELF_CARE("selfCare"),
    GRATITUDE("gratitude");

    companion object {
        fun fromValue(raw: String?): TaskCategory =
            entries.firstOrNull { it.value == raw } ?: CONNECTION
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val fullName: String = "",
    val firstName: String = "",
    val username: String = "",
    val email: String = "",
    val role: String = UserRole.HUSBAND.value,
    val pairingStatus: String = PairingStatus.UNPAIRED.value,
    val language: String = AppLanguage.BN.code,
    val partnerUid: String? = null,
    val partnerFirstName: String? = null,
    val coupleId: String? = null,
    val safetyPaused: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PartnerLookup(
    val uid: String = "",
    val firstName: String = "",
    val username: String = "",
    val role: String = UserRole.WIFE.value,
    val paired: Boolean = false,
)

@Keep
@IgnoreExtraProperties
data class PairRequest(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderFirstName: String = "",
    val senderUsername: String = "",
    val senderRole: String = UserRole.HUSBAND.value,
    val receiverUid: String = "",
    val receiverFirstName: String = "",
    val receiverUsername: String = "",
    val receiverRole: String = UserRole.WIFE.value,
    val status: String = RequestStatus.PENDING.value,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val respondedAt: Timestamp? = null,
    val resendAfter: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sender: String = "ai",
    val text: String = "",
    val flaggedSafety: Boolean = false,
    val privacyRefusal: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class JournalEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MoodEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val score: Long = 3L,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PersonalReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val communicationPatterns: String = "",
    val emotionalNeeds: String = "",
    val stressTriggers: String = "",
    val conflictCycles: String = "",
    val relationshipSuggestions: String = "",
    val healthSuggestions: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DailyTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val completed: Boolean = false,
    val category: String = TaskCategory.CONNECTION.value,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WeeklyCheckIn(
    @DocumentId val id: String = "",
    val userId: String = "",
    val feltHeard: Long = 3L,
    val stressLevel: Long = 3L,
    val reflection: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CoupleRecord(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val husbandUid: String = "",
    val wifeUid: String = "",
    val status: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SharedGuidance(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface PartnerSearchState {
    data object Idle : PartnerSearchState
    data object Searching : PartnerSearchState
    data class Found(val lookup: PartnerLookup) : PartnerSearchState
    data class Error(val message: String) : PartnerSearchState
}

enum class MainTab {
    HOME,
    CHAT,
    INSIGHTS,
    GUIDANCE,
    SETTINGS,
}
