package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class ShantiRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    private fun <T> Flow<T>.guardFirestoreFlow(uid: String, op: OperationType, path: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // ---------- Profile & Exact Username/Gmail Uniqueness ----------

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .guardFirestoreFlow(uid, OperationType.GET, path)
        )
    }

    suspend fun isUsernameAvailable(rawUsername: String): Result<Boolean> {
        val username = rawUsername.trim().lowercase()
        val path = "usernames/$username"
        return try {
            requireUserId()
            if (!USERNAME_REGEX.matches(username)) return Result.success(false)
            val snap = db.collection("usernames").document(username).get().await()
            Result.success(!snap.exists())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createProfile(
        fullName: String,
        rawUsername: String,
        email: String,
        role: UserRole,
        language: AppLanguage,
    ): Result<UserProfile> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = fullName.trim().take(80)
        val firstName = extractFirstName(cleanName)
        val username = rawUsername.trim().lowercase()
        val cleanEmail = email.trim().lowercase()
        val emailHash = sha256EmailHash(cleanEmail)
        val profilePath = "users/$uid"

        return try {
            require(cleanName.isNotEmpty()) { "Name is required" }
            require(USERNAME_REGEX.matches(username)) { "Invalid username format" }
            require(cleanEmail.contains("@")) { "Valid Gmail required" }

            // Verify uniqueness before batch write
            val existingUsername = db.collection("usernames").document(username).get().await()
            if (existingUsername.exists()) {
                return Result.failure(IllegalStateException("USERNAME_TAKEN"))
            }

            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            val usernameRef = db.collection("usernames").document(username)
            val emailRef = db.collection("emailLookups").document(emailHash)

            batch.set(
                userRef,
                mapOf(
                    "userId" to uid,
                    "fullName" to cleanName,
                    "firstName" to firstName,
                    "username" to username,
                    "email" to cleanEmail,
                    "role" to role.value,
                    "pairingStatus" to PairingStatus.UNPAIRED.value,
                    "language" to language.code,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            val lookupPayload = mapOf(
                "uid" to uid,
                "firstName" to firstName,
                "username" to username,
                "role" to role.value,
                "paired" to false,
            )
            batch.set(usernameRef, lookupPayload)
            batch.set(emailRef, lookupPayload)
            batch.commit().await()

            Result.success(
                UserProfile(
                    userId = uid,
                    fullName = cleanName,
                    firstName = firstName,
                    username = username,
                    email = cleanEmail,
                    role = role.value,
                    pairingStatus = PairingStatus.UNPAIRED.value,
                    language = language.code,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, profilePath)
            Result.failure(e)
        }
    }

    suspend fun updateLanguage(language: AppLanguage): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "language" to language.code,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSafetyPaused(paused: Boolean): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "safetyPaused" to paused,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---------- Exact Partner Search (No Listing / Browsing) ----------

    suspend fun searchPartnerExact(rawQuery: String): Result<PartnerLookup?> {
        val query = rawQuery.trim().lowercase().removePrefix("@")
        return try {
            requireUserId()
            if (query.isEmpty()) return Result.success(null)
            val snap = if (query.contains("@")) {
                val hash = sha256EmailHash(query)
                db.collection("emailLookups").document(hash).get().await()
            } else {
                if (!USERNAME_REGEX.matches(query)) return Result.success(null)
                db.collection("usernames").document(query).get().await()
            }
            if (!snap.exists()) return Result.success(null)
            val lookup = snap.toObject(PartnerLookup::class.java)
            Result.success(lookup)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, if (query.contains("@")) "emailLookups" else "usernames/$query")
            Result.failure(e)
        }
    }

    // ---------- Request-Based Pairing Flow ----------

    fun observeIncomingRequests(uid: String): Flow<List<PairRequest>> = flow {
        val path = "pairRequests"
        emitAll(
            db.collection("pairRequests")
                .whereEqualTo("receiverUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PairRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .guardFirestoreFlow(uid, OperationType.LIST, path)
        )
    }

    fun observeOutgoingRequests(uid: String): Flow<List<PairRequest>> = flow {
        val path = "pairRequests"
        emitAll(
            db.collection("pairRequests")
                .whereEqualTo("senderUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PairRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .guardFirestoreFlow(uid, OperationType.LIST, path)
        )
    }

    fun observeActiveCouple(uid: String): Flow<CoupleRecord?> = flow {
        val path = "couples"
        emitAll(
            db.collection("couples")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CoupleRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull { it.status == "active" }
                }
                .guardFirestoreFlow(uid, OperationType.LIST, path)
        )
    }

    suspend fun sendPairRequest(sender: UserProfile, receiver: PartnerLookup): Result<PairRequest> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val requestId = makePairId(uid, receiver.uid)
        val path = "pairRequests/$requestId"
        return try {
            val reqRef = db.collection("pairRequests").document(requestId)
            val existingSnap = reqRef.get().await()
            if (existingSnap.exists()) {
                val existing = existingSnap.toObject(PairRequest::class.java)
                val status = RequestStatus.fromValue(existing?.status)
                if (status == RequestStatus.PENDING) {
                    return Result.failure(IllegalStateException("REQUEST_ALREADY_PENDING"))
                }
                if (status == RequestStatus.DECLINED || status == RequestStatus.CANCELLED) {
                    val resendMillis = existing?.resendAfter?.toDate()?.time ?: 0L
                    if (System.currentTimeMillis() < resendMillis) {
                        return Result.failure(IllegalStateException("COOLDOWN:$resendMillis"))
                    }
                    // Resend after 24h cooldown elapsed (only if original sender matches)
                    if (existing?.senderUid == uid) {
                        reqRef.update(
                            mapOf(
                                "status" to RequestStatus.PENDING.value,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        ).await()
                    } else {
                        // Reverse direction: delete old closed doc and create fresh
                        reqRef.delete().await()
                        reqRef.set(createPairRequestMap(sender, receiver)).await()
                    }
                } else {
                    reqRef.delete().await()
                    reqRef.set(createPairRequestMap(sender, receiver)).await()
                }
            } else {
                reqRef.set(createPairRequestMap(sender, receiver)).await()
            }
            Result.success(
                PairRequest(
                    id = requestId,
                    senderUid = sender.userId,
                    senderFirstName = sender.firstName,
                    senderUsername = sender.username,
                    senderRole = sender.role,
                    receiverUid = receiver.uid,
                    receiverFirstName = receiver.firstName,
                    receiverUsername = receiver.username,
                    receiverRole = receiver.role,
                    status = RequestStatus.PENDING.value,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun createPairRequestMap(sender: UserProfile, receiver: PartnerLookup): Map<String, Any> = mapOf(
        "senderUid" to sender.userId,
        "senderFirstName" to sender.firstName,
        "senderUsername" to sender.username,
        "senderRole" to sender.role,
        "receiverUid" to receiver.uid,
        "receiverFirstName" to receiver.firstName,
        "receiverUsername" to receiver.username,
        "receiverRole" to receiver.role,
        "status" to RequestStatus.PENDING.value,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    suspend fun cancelPairRequest(requestId: String): Result<Unit> {
        val path = "pairRequests/$requestId"
        return try {
            requireUserId()
            val resendAfter = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
            db.collection("pairRequests").document(requestId).update(
                mapOf(
                    "status" to RequestStatus.CANCELLED.value,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "respondedAt" to FieldValue.serverTimestamp(),
                    "resendAfter" to resendAfter,
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun declinePairRequest(requestId: String): Result<Unit> {
        val path = "pairRequests/$requestId"
        return try {
            requireUserId()
            val resendAfter = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
            db.collection("pairRequests").document(requestId).update(
                mapOf(
                    "status" to RequestStatus.DECLINED.value,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "respondedAt" to FieldValue.serverTimestamp(),
                    "resendAfter" to resendAfter,
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptPairRequest(request: PairRequest, myProfile: UserProfile): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val coupleId = makePairId(request.senderUid, request.receiverUid)
        val husbandUid = if (request.senderRole == UserRole.HUSBAND.value) request.senderUid else request.receiverUid
        val wifeUid = if (request.senderRole == UserRole.WIFE.value) request.senderUid else request.receiverUid
        val emailHash = sha256EmailHash(myProfile.email)

        return try {
            val batch = db.batch()
            batch.update(
                db.collection("pairRequests").document(request.id),
                mapOf(
                    "status" to RequestStatus.ACCEPTED.value,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "respondedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(
                db.collection("couples").document(coupleId),
                mapOf(
                    "memberUids" to listOf(husbandUid, wifeUid),
                    "husbandUid" to husbandUid,
                    "wifeUid" to wifeUid,
                    "status" to "active",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "pairingStatus" to PairingStatus.PAIRED.value,
                    "partnerUid" to request.senderUid,
                    "partnerFirstName" to request.senderFirstName,
                    "coupleId" to coupleId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(db.collection("usernames").document(myProfile.username), mapOf("paired" to true))
            batch.update(db.collection("emailLookups").document(emailHash), mapOf("paired" to true))
            batch.commit().await()
            Result.success(coupleId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "couples/$coupleId")
            Result.failure(e)
        }
    }

    // Syncs sender's own profile/lookup when their outgoing request becomes accepted
    suspend fun syncOwnAcceptedPairing(myProfile: UserProfile, partnerUid: String, partnerFirstName: String, coupleId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val emailHash = sha256EmailHash(myProfile.email)
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "pairingStatus" to PairingStatus.PAIRED.value,
                    "partnerUid" to partnerUid,
                    "partnerFirstName" to partnerFirstName,
                    "coupleId" to coupleId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(db.collection("usernames").document(myProfile.username), mapOf("paired" to true))
            batch.update(db.collection("emailLookups").document(emailHash), mapOf("paired" to true))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun unpair(myProfile: UserProfile): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val emailHash = sha256EmailHash(myProfile.email)
        val coupleId = myProfile.coupleId
        return try {
            val batch = db.batch()
            if (!coupleId.isNullOrBlank()) {
                val coupleSnap = db.collection("couples").document(coupleId).get().await()
                if (coupleSnap.exists() && coupleSnap.getString("status") == "active") {
                    batch.update(
                        db.collection("couples").document(coupleId),
                        mapOf(
                            "status" to "unpaired",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "pairingStatus" to PairingStatus.UNPAIRED.value,
                    "partnerUid" to FieldValue.delete(),
                    "partnerFirstName" to FieldValue.delete(),
                    "coupleId" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(db.collection("usernames").document(myProfile.username), mapOf("paired" to false))
            batch.update(db.collection("emailLookups").document(emailHash), mapOf("paired" to false))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun syncOwnUnpairedState(myProfile: UserProfile): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val emailHash = sha256EmailHash(myProfile.email)
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "pairingStatus" to PairingStatus.UNPAIRED.value,
                    "partnerUid" to FieldValue.delete(),
                    "partnerFirstName" to FieldValue.delete(),
                    "coupleId" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(db.collection("usernames").document(myProfile.username), mapOf("paired" to false))
            batch.update(db.collection("emailLookups").document(emailHash), mapOf("paired" to false))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    // ---------- Strictly Private Subcollections ----------

    fun observeMessages(uid: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$uid/messages"
        emitAll(
            db.collection("users").document(uid).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestoreFlow(uid, OperationType.LIST, path)
        )
    }

    suspend fun addMessage(
        sender: String,
        text: String,
        flaggedSafety: Boolean = false,
        privacyRefusal: Boolean = false,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("messages").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "sender" to sender,
                "text" to text.take(4000),
                "flaggedSafety" to flaggedSafety,
                "privacyRefusal" to privacyRefusal,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeJournals(uid: String): Flow<List<JournalEntry>> = flow {
        val path = "users/$uid/journals"
        emitAll(
            db.collection("users").document(uid).collection("journals")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(JournalEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestoreFlow(uid, OperationType.LIST, path)
        )
    }

    suspend fun addJournal(title: String, body: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("journals").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().take(120),
                "body" to body.trim().take(5000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteJournal(journalId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("journals").document(journalId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeMoods(uid: String): Flow<List<MoodEntry>> = flow {
        val path = "users/$uid/moods"
        emitAll(
            db.collection("users").document(uid).collection("moods")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(MoodEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestoreFlow(uid, OperationType.LIST, path)
        )
    }

    suspend fun addMood(score: Int, note: String?): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("moods").document()
        return try {
            val raw = mutableMapOf<String, Any?>(
                "userId" to uid,
                "score" to score.coerceIn(1, 5),
                "note" to note?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(raw.filterValues { it != null }).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeReports(uid: String): Flow<List<PersonalReport>> = flow {
        val path = "users/$uid/reports"
        emitAll(
            db.collection("users").document(uid).collection("reports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(PersonalReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestoreFlow(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveReport(report: GeneratedReportPayload): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("reports").document()
        return try {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "communicationPatterns" to report.communicationPatterns.take(2000),
                    "emotionalNeeds" to report.emotionalNeeds.take(2000),
                    "stressTriggers" to report.stressTriggers.take(2000),
                    "conflictCycles" to report.conflictCycles.take(2000),
                    "relationshipSuggestions" to report.relationshipSuggestions.take(2000),
                    "healthSuggestions" to report.healthSuggestions.take(2500),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeDailyTasks(uid: String): Flow<List<DailyTask>> = flow {
        val path = "users/$uid/dailyTasks"
        emitAll(
            db.collection("users").document(uid).collection("dailyTasks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(DailyTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestoreFlow(uid, OperationType.LIST, path)
        )
    }

    suspend fun addDailyTask(title: String, category: TaskCategory = TaskCategory.CONNECTION): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("dailyTasks").document()
        return try {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().take(200),
                    "completed" to false,
                    "category" to category.value,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleDailyTask(taskId: String, completed: Boolean): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("dailyTasks").document(taskId)
        return try {
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteDailyTask(taskId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("dailyTasks").document(taskId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeWeeklyCheckIns(uid: String): Flow<List<WeeklyCheckIn>> = flow {
        val path = "users/$uid/checkIns"
        emitAll(
            db.collection("users").document(uid).collection("checkIns")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(WeeklyCheckIn::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardFirestoreFlow(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveWeeklyCheckIn(feltHeard: Int, stressLevel: Int, reflection: String?): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("checkIns").document()
        return try {
            val raw = mutableMapOf<String, Any?>(
                "userId" to uid,
                "feltHeard" to feltHeard.coerceIn(1, 5),
                "stressLevel" to stressLevel.coerceIn(1, 5),
                "reflection" to reflection?.trim()?.takeIf { it.isNotEmpty() }?.take(2000),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(raw.filterValues { it != null }).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // ---------- Shared Neutral Guidance ----------

    fun observeSharedGuidance(uid: String, coupleId: String): Flow<List<SharedGuidance>> = flow {
        val path = "couples/$coupleId/guidance"
        emitAll(
            db.collection("couples").document(coupleId).collection("guidance")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SharedGuidance::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .guardFirestoreFlow(uid, OperationType.LIST, path)
        )
    }

    suspend fun addSharedGuidance(coupleId: String, partnerUid: String, payload: GeneratedGuidancePayload): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("couples").document(coupleId).collection("guidance").document()
        return try {
            val members = listOf(uid, partnerUid).sorted()
            docRef.set(
                mapOf(
                    "memberUids" to members,
                    "title" to payload.title.take(160),
                    "body" to payload.body.take(3000),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // ---------- Delete My Account and All Data ----------

    suspend fun deleteAllUserDataAndAccount(myProfile: UserProfile): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            // Unpair active couple if any
            if (!myProfile.coupleId.isNullOrBlank()) {
                val coupleRef = db.collection("couples").document(myProfile.coupleId)
                val coupleSnap = coupleRef.get().await()
                if (coupleSnap.exists() && coupleSnap.getString("status") == "active") {
                    coupleRef.update(
                        mapOf("status" to "unpaired", "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }

            // Delete private subcollections
            val subcollections = listOf("messages", "journals", "moods", "reports", "dailyTasks", "checkIns")
            for (sub in subcollections) {
                val docs = db.collection("users").document(uid).collection(sub).get().await().documents
                for (doc in docs) {
                    doc.reference.delete().await()
                }
            }

            // Delete pair requests involving user
            val sent = db.collection("pairRequests").whereEqualTo("senderUid", uid).get().await().documents
            val received = db.collection("pairRequests").whereEqualTo("receiverUid", uid).get().await().documents
            (sent + received).distinctBy { it.id }.forEach { it.reference.delete().await() }

            // Delete lookup docs & profile
            val emailHash = sha256EmailHash(myProfile.email)
            db.collection("usernames").document(myProfile.username).delete().await()
            db.collection("emailLookups").document(emailHash).delete().await()
            db.collection("users").document(uid).delete().await()

            // Delete Firebase Auth user (may require recent login)
            auth.currentUser?.delete()?.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }
}
