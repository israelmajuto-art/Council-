package com.example.data

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

class DomainValidationException(message: String) : IllegalStateException(message)

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception
    if (rootError is DomainValidationException || rootError is IllegalArgumentException) {
        return rootError.message ?: rootError.toString()
    }

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val email: String = "",
    val fullName: String = "",
    val accountStatus: String = "active",
    val suspensionReason: String? = null,
    val preferredLanguage: String = "sw",
    val balance: Long = 0L,
    val initialGrantClaimed: Boolean = false,
    val totalDiscussions: Long = 0L,
    val totalEarned: Long = 0L,
    val totalSpent: Long = 0L,
    val totalVoucherCredits: Long = 0L,
    val totalAdCredits: Long = 0L,
    val totalPurchasedCredits: Long = 0L,
    val lastVoucherCode: String? = null,
    val lastDiscussionId: String? = null,
    @ServerTimestamp val lastLoginAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreditTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val txType: String = "",
    val amount: Long = 0L,
    val balanceBefore: Long = 0L,
    val balanceAfter: Long = 0L,
    val status: String = "completed",
    val referenceId: String? = null,
    val reason: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val eventType: String = "",
    val description: String = "",
    val status: String = "success",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Discussion(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val originalTopic: String = "",
    val additionalInstructions: String? = null,
    val inputMode: String = "text",
    val language: String = "sw",
    val complexityLevel: String = "moderate",
    val creditCost: Long = 4L,
    val creditsRefunded: Boolean = false,
    val currentStage: Long = 1L,
    val stageLabel: String = "",
    val status: String = "pending",
    val finalConclusion: String? = null,
    val agreements: String? = null,
    val disagreements: String? = null,
    val recommendations: String? = null,
    val sourcesNote: String? = null,
    val modelsUsed: String? = null,
    val saved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DiscussionMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roleCode: String = "",
    val roleName: String = "",
    val modelName: String = "",
    val stageNumber: Long = 1L,
    val messageType: String = "",
    val content: String = "",
    val epistemicTag: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "personal_alert",
    val title: String = "",
    val body: String = "",
    val read: Boolean = false,
    val sentBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GlobalAnnouncement(
    @DocumentId val id: String = "",
    val category: String = "important_information",
    val title: String = "",
    val body: String = "",
    val sentBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Voucher(
    @DocumentId val id: String = "",
    val code: String = "",
    val creditsValue: Long = 0L,
    val maxRedemptions: Long = 1L,
    val currentRedemptions: Long = 0L,
    val active: Boolean = true,
    val expiresAt: Timestamp? = null,
    val batchName: String? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminAuditLog(
    @DocumentId val id: String = "",
    val adminUserId: String = "",
    val adminEmail: String? = null,
    val targetUserId: String? = null,
    val action: String = "",
    val reason: String = "",
    val delta: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemSettings(
    @DocumentId val id: String = "",
    val simpleCost: Long = 3L,
    val moderateCost: Long = 4L,
    val complexCost: Long = 5L,
    val advancedCost: Long = 6L,
    val veryAdvancedCost: Long = 9L,
    val geminiPrimaryEnabled: Boolean = true,
    val geminiLiteFallbackEnabled: Boolean = true,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)
