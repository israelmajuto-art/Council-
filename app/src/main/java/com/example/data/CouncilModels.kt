package com.example.data

import androidx.compose.ui.graphics.Color

enum class CouncilRole(
    val code: String,
    val swName: String,
    val enName: String,
    val shortBadge: String,
    val accentColor: Color,
    val voicePitch: Float,
    val voiceRate: Float
) {
    COUNCIL_DIRECTOR("council_director", "Mkurugenzi wa Baraza", "Council Director", "CD", Color(0xFF38BDF8), 0.92f, 0.97f),
    RESEARCH_AI("research_ai", "Mtafiti AI", "Research AI", "RS", Color(0xFF34D399), 1.08f, 1.02f),
    ANALYST_AI("analyst_ai", "Mchambuzi AI", "Analyst AI", "AN", Color(0xFF60A5FA), 1.00f, 1.00f),
    DEBATE_AI("debate_ai", "Mjadili AI", "Debate AI", "DB", Color(0xFFA78BFA), 1.04f, 1.06f),
    CRITICAL_THINKER("critical_thinker", "Mkosoaji wa Kina", "Critical Thinker", "CT", Color(0xFFFBBF24), 0.88f, 0.94f),
    FACT_CHECKER("fact_checker", "Mhakiki wa Ukweli", "Fact Checker", "FC", Color(0xFF2DD4BF), 1.02f, 0.98f),
    FINAL_JUDGE("final_judge", "Hakimu wa Mwisho", "Final Judge", "FJ", Color(0xFFC084FC), 0.85f, 0.92f);

    fun displayName(language: String): String = if (language == "en") enName else swName

    companion object {
        fun fromCode(code: String): CouncilRole =
            entries.firstOrNull { it.code == code } ?: COUNCIL_DIRECTOR
    }
}

enum class DiscussionComplexity(
    val code: String,
    val swLabel: String,
    val enLabel: String,
    val defaultCost: Long
) {
    SIMPLE("simple", "Rahisi", "Simple", 3L),
    MODERATE("moderate", "Wastani", "Moderate", 4L),
    COMPLEX("complex", "Mgumu", "Complex", 5L),
    ADVANCED("advanced", "Utafiti wa Juu", "Advanced", 6L),
    VERY_ADVANCED("very_advanced", "Utafiti wa Kina Sana", "Very Advanced", 9L);

    fun label(language: String): String = if (language == "en") enLabel else swLabel
}

object DiscussionStages {
    private val swStages = listOf(
        "Uelewa wa mada",
        "Tathmini ya ugumu wa mada",
        "Uteuzi wa modeli za AI",
        "Utafiti wa awali",
        "Uchambuzi binafsi wa AI",
        "Mabadilishano ya hoja",
        "Hoja kinzani",
        "Uhakiki wa kina na mapungufu",
        "Uthibitishaji wa ukweli",
        "Tathmini ya mwisho",
        "Hitimisho kamili la Baraza"
    )

    private val enStages = listOf(
        "Topic understanding",
        "Complexity assessment",
        "AI model selection",
        "Initial research",
        "Individual AI analysis",
        "Exchange of arguments",
        "Counterarguments",
        "Critical examination",
        "Fact verification",
        "Final evaluation",
        "Comprehensive conclusion"
    )

    fun labelFor(stage: Int, language: String): String {
        val idx = (stage - 1).coerceIn(0, 10)
        return if (language == "en") enStages[idx] else swStages[idx]
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class AdminUserFullDetail(
    val account: UserAccount,
    val discussions: List<Discussion>,
    val failedDiscussions: List<Discussion>,
    val transactions: List<CreditTransaction>,
    val activityLogs: List<ActivityLog>,
    val notifications: List<UserNotification>
)
