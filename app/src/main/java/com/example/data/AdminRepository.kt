package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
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
import java.security.SecureRandom
import java.util.Date
import java.util.UUID

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val random = SecureRandom()
    private val codeChars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    private fun requireAdminId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Admin must be signed in.")

    fun observeAllUsers(): Flow<List<UserAccount>> = flow {
        val col = db.collection("users")
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    handleFirestoreError(fe ?: error, OperationType.LIST, col.path)
                    throw error
                }
        )
    }

    fun observeAllVouchers(): Flow<List<Voucher>> = flow {
        val col = db.collection("vouchers")
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(Voucher::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    handleFirestoreError(fe ?: error, OperationType.LIST, col.path)
                    throw error
                }
        )
    }

    fun observeAuditLogs(): Flow<List<AdminAuditLog>> = flow {
        val col = db.collection("admin_audit_logs")
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { it.toObjects(AdminAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    handleFirestoreError(fe ?: error, OperationType.LIST, col.path)
                    throw error
                }
        )
    }

    suspend fun loadUserFullDetail(targetUserId: String): Result<AdminUserFullDetail> {
        val userRef = db.collection("users").document(targetUserId)
        return try {
            val account = userRef.get().await()
                .toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Mtumiaji hajapatikana.")
            val discussions = userRef.collection("discussions")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()
                .toObjects(Discussion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val transactions = userRef.collection("transactions")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()
                .toObjects(CreditTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val logs = userRef.collection("activity_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()
                .toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val notifications = userRef.collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()
                .toObjects(UserNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            Result.success(
                AdminUserFullDetail(
                    account = account,
                    discussions = discussions,
                    failedDiscussions = discussions.filter { it.status == "failed" || it.status == "refunded" },
                    transactions = transactions,
                    activityLogs = logs,
                    notifications = notifications
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun adjustUserCredits(targetUserId: String, delta: Long, reason: String): Result<Long> {
        val adminUid = requireAdminId()
        val adminEmail = auth.currentUser?.email
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) return Result.failure(IllegalArgumentException("Sababu ya mabadiliko ni lazima (herufi >= 3)."))
        if (delta == 0L) return Result.failure(IllegalArgumentException("Kiasi hakiwezi kuwa 0."))

        val userRef = db.collection("users").document(targetUserId)
        val opId = UUID.randomUUID().toString().replace("-", "").take(14)
        val txRef = userRef.collection("transactions").document("adm_$opId")
        val logRef = userRef.collection("activity_logs").document("adm_$opId")
        val auditRef = db.collection("admin_audit_logs").document("audit_$opId")

        return try {
            val newBal = db.runTransaction { tx ->
                val snap = tx.get(userRef)
                val oldBalance = snap.getLong("balance") ?: 0L
                val totalEarned = snap.getLong("totalEarned") ?: 0L
                val totalSpent = snap.getLong("totalSpent") ?: 0L
                val nextBalance = oldBalance + delta
                if (nextBalance < 0L) throw DomainValidationException("Salio haliwezi kuwa chini ya 0.")

                tx.update(
                    userRef,
                    mapOf(
                        "balance" to nextBalance,
                        "totalEarned" to (totalEarned + if (delta > 0) delta else 0L),
                        "totalSpent" to (totalSpent + if (delta < 0) -delta else 0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    txRef,
                    mapOf(
                        "userId" to targetUserId,
                        "txType" to if (delta > 0) "admin_add" else "admin_deduct",
                        "amount" to delta,
                        "balanceBefore" to oldBalance,
                        "balanceAfter" to nextBalance,
                        "status" to "completed",
                        "reason" to cleanReason.take(280),
                        "createdBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    logRef,
                    mapOf(
                        "userId" to targetUserId,
                        "eventType" to "admin_credit_adjustment",
                        "description" to "Admin amebadilisha mikopo ($delta): $cleanReason",
                        "status" to "success",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditPayload = mapOf<String, Any?>(
                    "adminUserId" to adminUid,
                    "adminEmail" to adminEmail,
                    "targetUserId" to targetUserId,
                    "action" to if (delta > 0) "ADD_CREDITS" else "REDUCE_CREDITS",
                    "reason" to cleanReason.take(380),
                    "delta" to delta,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                tx.set(auditRef, auditPayload)

                nextBalance
            }.await()
            Result.success(newBal)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DomainValidationException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun setUserAccountStatus(targetUserId: String, newStatus: String, reason: String): Result<Unit> {
        val adminUid = requireAdminId()
        val adminEmail = auth.currentUser?.email
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) return Result.failure(IllegalArgumentException("Sababu ni lazima."))
        if (newStatus !in listOf("active", "suspended")) return Result.failure(IllegalArgumentException("Hali batili."))

        val userRef = db.collection("users").document(targetUserId)
        val opId = UUID.randomUUID().toString().replace("-", "").take(14)
        val logRef = userRef.collection("activity_logs").document("st_$opId")
        val auditRef = db.collection("admin_audit_logs").document("st_$opId")

        return try {
            val batch = db.batch()
            val updateMap = if (newStatus == "suspended") {
                mapOf(
                    "accountStatus" to "suspended",
                    "suspensionReason" to cleanReason.take(280),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "accountStatus" to "active",
                    "suspensionReason" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            batch.update(userRef, updateMap)
            batch.set(
                logRef,
                mapOf(
                    "userId" to targetUserId,
                    "eventType" to "account_status_changed",
                    "description" to "Hali ya akaunti imebadilishwa kuwa $newStatus: $cleanReason",
                    "status" to "success",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val auditPayload = mapOf<String, Any?>(
                "adminUserId" to adminUid,
                "adminEmail" to adminEmail,
                "targetUserId" to targetUserId,
                "action" to "SET_STATUS_${newStatus.uppercase()}",
                "reason" to cleanReason.take(380),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(auditRef, auditPayload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    private fun generateRandomVoucherCode(): String {
        val part1 = buildString { repeat(4) { append(codeChars[random.nextInt(codeChars.length)]) } }
        val part2 = buildString { repeat(4) { append(codeChars[random.nextInt(codeChars.length)]) } }
        return "LUSUKA-$part1-$part2"
    }

    suspend fun generateVouchers(
        customCode: String?,
        creditsValue: Long,
        maxRedemptions: Long,
        count: Int,
        expiryDays: Int?,
        batchName: String?
    ): Result<List<String>> {
        val adminUid = requireAdminId()
        if (creditsValue <= 0L || maxRedemptions <= 0L || count !in 1..50) {
            return Result.failure(IllegalArgumentException("Vigezo vya vocha si sahihi (idadi 1..50)."))
        }

        val expiresAt: Timestamp? = expiryDays?.takeIf { it > 0 }?.let {
            Timestamp(Date(System.currentTimeMillis() + it * 86_400_000L))
        }

        return try {
            val codes = mutableListOf<String>()
            val batch = db.batch()
            if (!customCode.isNullOrBlank()) {
                val clean = customCode.trim().uppercase()
                if (clean.length !in 4..64 || !clean.matches(Regex("^[A-Z0-9_\\-]+$"))) {
                    throw DomainValidationException("Msimbo wa vocha lazima uwe herufi/namba/kistari tu (herufi 4-64).")
                }
                if (db.collection("vouchers").document(clean).get().await().exists()) {
                    throw DomainValidationException("Vocha '$clean' tayari ipo. Tumia msimbo mwingine.")
                }
                codes += clean
            } else {
                repeat(count) { codes += generateRandomVoucherCode() }
            }

            codes.forEach { code ->
                val vRef = db.collection("vouchers").document(code)
                val payload = mapOf<String, Any?>(
                    "code" to code,
                    "creditsValue" to creditsValue,
                    "maxRedemptions" to maxRedemptions,
                    "currentRedemptions" to 0L,
                    "active" to true,
                    "expiresAt" to expiresAt,
                    "batchName" to batchName?.trim()?.take(110)?.takeIf { it.isNotEmpty() },
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(vRef, payload)
            }

            val auditRef = db.collection("admin_audit_logs").document()
            batch.set(
                auditRef,
                mapOf<String, Any?>(
                    "adminUserId" to adminUid,
                    "adminEmail" to auth.currentUser?.email,
                    "action" to "GENERATE_VOUCHERS",
                    "reason" to "Generated ${codes.size} voucher(s) worth $creditsValue credits each",
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            )
            batch.commit().await()
            Result.success(codes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DomainValidationException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "vouchers")
            Result.failure(e)
        }
    }

    suspend fun setVoucherActive(code: String, active: Boolean): Result<Unit> {
        val ref = db.collection("vouchers").document(code)
        return try {
            if (active) {
                val snap = ref.get().await()
                val cur = snap.getLong("currentRedemptions") ?: 0L
                val max = snap.getLong("maxRedemptions") ?: 1L
                if (cur >= max) {
                    throw DomainValidationException("Vocha '$code' imeshatumika kikamilifu ($cur/$max) na haiwezi kuwashwa tena.")
                }
            }
            ref.update(mapOf("active" to active)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DomainValidationException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun sendGlobalAnnouncement(category: String, title: String, body: String): Result<Unit> {
        val adminUid = requireAdminId()
        val ref = db.collection("announcements").document()
        return try {
            ref.set(
                mapOf(
                    "category" to category,
                    "title" to title.trim().take(150),
                    "body" to body.trim().take(2900),
                    "sentBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun sendUserNotification(targetUserId: String, category: String, title: String, body: String): Result<Unit> {
        val adminUid = requireAdminId()
        val ref = db.collection("users").document(targetUserId).collection("notifications").document()
        return try {
            ref.set(
                mapOf(
                    "userId" to targetUserId,
                    "category" to category,
                    "title" to title.trim().take(150),
                    "body" to body.trim().take(1900),
                    "read" to false,
                    "sentBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun updateSystemSettings(settings: SystemSettings): Result<Unit> {
        val adminUid = requireAdminId()
        val ref = db.collection("system_settings").document("global")
        return try {
            ref.set(
                mapOf(
                    "simpleCost" to settings.simpleCost.coerceIn(1L, 20L),
                    "moderateCost" to settings.moderateCost.coerceIn(1L, 20L),
                    "complexCost" to settings.complexCost.coerceIn(1L, 20L),
                    "advancedCost" to settings.advancedCost.coerceIn(1L, 20L),
                    "veryAdvancedCost" to settings.veryAdvancedCost.coerceIn(1L, 20L),
                    "geminiPrimaryEnabled" to settings.geminiPrimaryEnabled,
                    "geminiLiteFallbackEnabled" to settings.geminiLiteFallbackEnabled,
                    "updatedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }
}
