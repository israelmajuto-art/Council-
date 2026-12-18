package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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
import java.util.UUID

class CouncilRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    /**
     * Initializes a new user ONCE with EXACTLY 4 free initial credits.
     * On subsequent logins, only updates lastLoginAt and never awards extra registration credits.
     */
    suspend fun ensureUserInitialized(user: FirebaseUser, defaultLanguage: String = "sw"): Result<UserAccount> {
        val uid = user.uid
        val userRef = db.collection("users").document(uid)
        return try {
            val account = db.runTransaction { tx ->
                val snap = tx.get(userRef)
                if (!snap.exists()) {
                    val rawName = user.displayName?.trim().orEmpty()
                        .ifBlank { user.email?.substringBefore("@")?.trim().orEmpty() }
                        .ifBlank { "lusuka_${uid.take(6)}" }
                    val safeUsername = if (rawName.length < 2) "u_$rawName" else rawName.take(55)
                    val safeFullName = user.displayName?.trim()?.take(110)?.takeIf { it.isNotEmpty() }
                    val safeEmail = user.email?.trim()?.take(150)?.takeIf { it.isNotEmpty() }

                    val userPayload = mapOf<String, Any?>(
                        "userId" to uid,
                        "username" to safeUsername,
                        "email" to safeEmail,
                        "fullName" to safeFullName,
                        "accountStatus" to "active",
                        "preferredLanguage" to defaultLanguage,
                        "balance" to 4L,
                        "initialGrantClaimed" to true,
                        "totalDiscussions" to 0L,
                        "totalEarned" to 4L,
                        "totalSpent" to 0L,
                        "totalVoucherCredits" to 0L,
                        "totalAdCredits" to 0L,
                        "totalPurchasedCredits" to 0L,
                        "lastLoginAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    tx.set(userRef, userPayload)

                    val txRef = userRef.collection("transactions").document("reg_bonus_$uid")
                    tx.set(
                        txRef,
                        mapOf(
                            "userId" to uid,
                            "txType" to "registration_bonus",
                            "amount" to 4L,
                            "balanceBefore" to 0L,
                            "balanceAfter" to 4L,
                            "status" to "completed",
                            "reason" to "Initial 4 free registration credits",
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )

                    val regLogRef = userRef.collection("activity_logs").document("reg_${uid.take(24)}")
                    tx.set(
                        regLogRef,
                        mapOf(
                            "userId" to uid,
                            "eventType" to "user_registered",
                            "description" to "Akaunti imesajiliwa na kupokea mikopo 4 ya awali.",
                            "status" to "success",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )

                    UserAccount(
                        id = uid,
                        userId = uid,
                        username = safeUsername,
                        email = safeEmail ?: "",
                        fullName = safeFullName ?: "",
                        accountStatus = "active",
                        preferredLanguage = defaultLanguage,
                        balance = 4L,
                        initialGrantClaimed = true,
                        totalEarned = 4L
                    )
                } else {
                    tx.update(
                        userRef,
                        mapOf(
                            "lastLoginAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: UserAccount(id = uid, userId = uid)
                }
            }.await()
            Result.success(account)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path)
            Result.failure(e)
        }
    }

    fun observeUserAccount(uid: String): Flow<UserAccount?> = flow {
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeMyDiscussions(uid: String): Flow<List<Discussion>> = flow {
        val col = db.collection("users").document(uid).collection("discussions")
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(Discussion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, col.path)
                    throw error
                }
        )
    }

    fun observeMessages(uid: String, discussionId: String): Flow<List<DiscussionMessage>> = flow {
        val col = db.collection("users").document(uid).collection("discussions")
            .document(discussionId).collection("messages")
        emitAll(
            col.orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(DiscussionMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, col.path)
                    throw error
                }
        )
    }

    fun observeTransactions(uid: String): Flow<List<CreditTransaction>> = flow {
        val col = db.collection("users").document(uid).collection("transactions")
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(CreditTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, col.path)
                    throw error
                }
        )
    }

    fun observeNotifications(uid: String): Flow<List<UserNotification>> = flow {
        val col = db.collection("users").document(uid).collection("notifications")
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(UserNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, col.path)
                    throw error
                }
        )
    }

    fun observeAnnouncements(): Flow<List<GlobalAnnouncement>> = flow {
        val col = db.collection("announcements")
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(GlobalAnnouncement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    handleFirestoreError(fe ?: error, OperationType.LIST, col.path)
                    throw error
                }
        )
    }

    fun observeSystemSettings(): Flow<SystemSettings> = flow {
        val doc = db.collection("system_settings").document("global")
        emitAll(
            doc.snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(SystemSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: SystemSettings()
                    else SystemSettings()
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(SystemSettings())
                }
        )
    }

    suspend fun checkIsAdmin(uid: String, email: String?, emailVerified: Boolean): Boolean {
        if (emailVerified && email == "israellusuka@gmail.com") return true
        return try {
            db.collection("admins").document(uid).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updatePreferredLanguage(language: String): Result<Unit> {
        val uid = requireUserId()
        val ref = db.collection("users").document(uid)
        return try {
            ref.update(
                mapOf(
                    "preferredLanguage" to language,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun startDiscussionWithDebit(
        topic: String,
        instructions: String?,
        inputMode: String,
        language: String,
        complexity: DiscussionComplexity,
        cost: Long
    ): Result<String> {
        val uid = requireUserId()
        val discussionId = "disc_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val userRef = db.collection("users").document(uid)
        val discRef = userRef.collection("discussions").document(discussionId)
        val txRef = userRef.collection("transactions").document("tx_$discussionId")
        val logRef = userRef.collection("activity_logs").document("log_$discussionId")

        return try {
            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val status = userSnap.getString("accountStatus") ?: "active"
                if (status != "active") {
                    throw DomainValidationException("Akaunti yako imesimamishwa kwa muda.")
                }
                val currentBalance = userSnap.getLong("balance") ?: 0L
                val totalSpent = userSnap.getLong("totalSpent") ?: 0L
                val totalDiscussions = userSnap.getLong("totalDiscussions") ?: 0L
                if (currentBalance < cost) {
                    throw DomainValidationException("Mikopo haitoshi (Unahitaji $cost, unayo $currentBalance).")
                }

                val newBalance = currentBalance - cost
                val cleanTitle = topic.trim().take(120).ifBlank { "Mjadala wa AI" }
                val cleanInstructions = instructions?.trim()?.take(1900)?.takeIf { it.isNotEmpty() }

                val discPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "originalTopic" to topic.trim().take(3900),
                    "additionalInstructions" to cleanInstructions,
                    "inputMode" to inputMode,
                    "language" to language,
                    "complexityLevel" to complexity.code,
                    "creditCost" to cost,
                    "creditsRefunded" to false,
                    "currentStage" to 1L,
                    "stageLabel" to DiscussionStages.labelFor(1, language),
                    "status" to "running",
                    "saved" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tx.set(discRef, discPayload)

                tx.update(
                    userRef,
                    mapOf(
                        "balance" to newBalance,
                        "totalSpent" to (totalSpent + cost),
                        "totalDiscussions" to (totalDiscussions + 1L),
                        "lastDiscussionId" to discussionId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "txType" to "discussion_debit",
                        "amount" to -cost,
                        "balanceBefore" to currentBalance,
                        "balanceAfter" to newBalance,
                        "status" to "completed",
                        "referenceId" to discussionId,
                        "reason" to "Council discussion: ${cleanTitle.take(80)}",
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    logRef,
                    mapOf(
                        "userId" to uid,
                        "eventType" to "discussion_started",
                        "description" to "Ameanzisha mjadala ($cost mikopo): ${cleanTitle.take(80)}",
                        "status" to "success",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(discussionId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DomainValidationException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, discRef.path)
            Result.failure(e)
        }
    }

    suspend fun refundDiscussionCredits(discussionId: String, reason: String): Result<Unit> {
        val uid = requireUserId()
        val userRef = db.collection("users").document(uid)
        val discRef = userRef.collection("discussions").document(discussionId)
        val txRef = userRef.collection("transactions").document("refund_$discussionId")
        val logRef = userRef.collection("activity_logs").document("refund_$discussionId")

        return try {
            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val discSnap = tx.get(discRef)
                val alreadyRefunded = discSnap.getBoolean("creditsRefunded") ?: false
                if (alreadyRefunded) return@runTransaction

                val cost = discSnap.getLong("creditCost") ?: return@runTransaction
                val currentBalance = userSnap.getLong("balance") ?: 0L
                val totalSpent = userSnap.getLong("totalSpent") ?: 0L
                val newBalance = currentBalance + cost

                tx.update(
                    discRef,
                    mapOf(
                        "status" to "refunded",
                        "creditsRefunded" to true,
                        "stageLabel" to reason.take(180),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.update(
                    userRef,
                    mapOf(
                        "balance" to newBalance,
                        "totalSpent" to (totalSpent - cost).coerceAtLeast(0L),
                        "lastDiscussionId" to discussionId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "txType" to "discussion_refund",
                        "amount" to cost,
                        "balanceBefore" to currentBalance,
                        "balanceAfter" to newBalance,
                        "status" to "completed",
                        "referenceId" to discussionId,
                        "reason" to "Automatic refund: ${reason.take(120)}",
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    logRef,
                    mapOf(
                        "userId" to uid,
                        "eventType" to "discussion_refunded",
                        "description" to "Mikopo $cost imerejeshwa kutokana na hitilafu ya mfumo.",
                        "status" to "failed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, discRef.path)
            Result.failure(e)
        }
    }

    suspend fun appendDiscussionMessage(
        discussionId: String,
        roleCode: String,
        roleName: String,
        modelName: String,
        stageNumber: Int,
        messageType: String,
        content: String,
        epistemicTag: String? = null
    ): Result<Unit> {
        val uid = requireUserId()
        val msgRef = db.collection("users").document(uid).collection("discussions")
            .document(discussionId).collection("messages").document()
        return try {
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "roleCode" to roleCode,
                "roleName" to roleName,
                "modelName" to modelName,
                "stageNumber" to stageNumber.toLong(),
                "messageType" to messageType,
                "content" to content.take(19500),
                "epistemicTag" to epistemicTag?.take(95),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            msgRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateDiscussionProgress(discussionId: String, stage: Int, stageLabel: String): Result<Unit> {
        val uid = requireUserId()
        val ref = db.collection("users").document(uid).collection("discussions").document(discussionId)
        return try {
            ref.update(
                mapOf(
                    "currentStage" to stage.toLong(),
                    "stageLabel" to stageLabel.take(190),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun completeDiscussionReport(
        discussionId: String,
        stageLabel: String,
        finalConclusion: String,
        agreements: String,
        disagreements: String,
        recommendations: String,
        sourcesNote: String,
        modelsUsed: String
    ): Result<Unit> {
        val uid = requireUserId()
        val ref = db.collection("users").document(uid).collection("discussions").document(discussionId)
        return try {
            ref.update(
                mapOf(
                    "currentStage" to 11L,
                    "stageLabel" to stageLabel.take(190),
                    "status" to "completed",
                    "finalConclusion" to finalConclusion.take(19500),
                    "agreements" to agreements.take(7900),
                    "disagreements" to disagreements.take(7900),
                    "recommendations" to recommendations.take(7900),
                    "sourcesNote" to sourcesNote.take(3900),
                    "modelsUsed" to modelsUsed.take(490),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun toggleSaveDiscussion(discussionId: String, saved: Boolean): Result<Unit> {
        val uid = requireUserId()
        val ref = db.collection("users").document(uid).collection("discussions").document(discussionId)
        return try {
            ref.update(
                mapOf(
                    "saved" to saved,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val uid = requireUserId()
        val ref = db.collection("users").document(uid).collection("notifications").document(notificationId)
        return try {
            ref.update(mapOf("read" to true)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun redeemVoucherAtomic(username: String, rawCode: String): Result<Long> {
        val uid = requireUserId()
        val code = rawCode.trim().uppercase()
        if (code.length < 4 || !code.matches(Regex("^[A-Z0-9_\\-]+$"))) {
            return Result.failure(IllegalArgumentException("Msimbo wa vocha si sahihi."))
        }

        val userRef = db.collection("users").document(uid)
        val voucherRef = db.collection("vouchers").document(code)
        val redemptionRef = voucherRef.collection("redemptions").document(uid)
        val txRef = userRef.collection("transactions").document("voucher_${code}_${uid.take(8)}")
        val logRef = userRef.collection("activity_logs").document("voucher_${code}_${uid.take(8)}")

        return try {
            val awarded = db.runTransaction { tx ->
                val vSnap = tx.get(voucherRef)
                if (!vSnap.exists()) throw DomainValidationException("Vocha haipo.")

                val existingRedemption = tx.get(redemptionRef)
                if (existingRedemption.exists()) {
                    throw DomainValidationException("Umeshatumia vocha hii tayari.")
                }

                val maxR = vSnap.getLong("maxRedemptions") ?: 1L
                val curR = vSnap.getLong("currentRedemptions") ?: 0L
                if (curR >= maxR) throw DomainValidationException("Vocha hii imeshatumika kikamilifu.")

                val active = vSnap.getBoolean("active") ?: false
                if (!active) throw DomainValidationException("Vocha hii imezimwa.")

                val expiresAt = vSnap.getTimestamp("expiresAt")
                if (expiresAt != null && expiresAt.toDate().time <= System.currentTimeMillis()) {
                    throw DomainValidationException("Muda wa vocha hii umeisha.")
                }

                val creditsValue = vSnap.getLong("creditsValue") ?: 0L
                val userSnap = tx.get(userRef)
                val oldBalance = userSnap.getLong("balance") ?: 0L
                val totalEarned = userSnap.getLong("totalEarned") ?: 0L
                val totalVoucher = userSnap.getLong("totalVoucherCredits") ?: 0L
                val newBalance = oldBalance + creditsValue
                val nextCount = curR + 1L

                tx.set(
                    redemptionRef,
                    mapOf(
                        "userId" to uid,
                        "username" to username.take(55).ifBlank { "user" },
                        "code" to code,
                        "creditsAwarded" to creditsValue,
                        "redeemedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.update(
                    voucherRef,
                    mapOf(
                        "currentRedemptions" to nextCount,
                        "active" to (nextCount < maxR)
                    )
                )

                tx.update(
                    userRef,
                    mapOf(
                        "balance" to newBalance,
                        "totalEarned" to (totalEarned + creditsValue),
                        "totalVoucherCredits" to (totalVoucher + creditsValue),
                        "lastVoucherCode" to code,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "txType" to "voucher_redemption",
                        "amount" to creditsValue,
                        "balanceBefore" to oldBalance,
                        "balanceAfter" to newBalance,
                        "status" to "completed",
                        "referenceId" to code,
                        "reason" to "Voucher redeemed: $code",
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    logRef,
                    mapOf(
                        "userId" to uid,
                        "eventType" to "voucher_redeemed",
                        "description" to "Ametumia vocha $code na kupokea mikopo $creditsValue.",
                        "status" to "success",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                creditsValue
            }.await()
            Result.success(awarded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DomainValidationException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, voucherRef.path)
            Result.failure(e)
        }
    }
}
