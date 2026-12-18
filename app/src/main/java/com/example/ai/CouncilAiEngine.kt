package com.example.ai

import android.util.Log
import com.example.data.CouncilRole
import com.example.data.DiscussionComplexity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "CouncilAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class CouncilAgentResult(
    val text: String,
    val modelUsed: String
)

class CouncilAiEngine {

    private fun createModel(modelName: String, level: ThinkingLevel, systemText: String? = null): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemText?.let { content { text(it) } }
        )

    private val primaryHydrogen by lazy { createModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val researchFlash by lazy { createModel("gemini-3.8-flash", ThinkingLevel.LOW) }
    private val fallbackLite by lazy { createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun streamWithFallback(
        primary: GenerativeModel,
        primaryName: String,
        fallback: GenerativeModel,
        fallbackName: String,
        promptText: String,
        onStreamChunk: (String) -> Unit
    ): CouncilAgentResult {
        try {
            val out = withTimeout(PRIMARY_TIMEOUT_MS) {
                val sb = StringBuilder()
                primary.generateContentStream(promptText).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        onStreamChunk(sb.toString())
                    }
                }
                sb.toString()
            }
            if (out.isNotBlank()) return CouncilAgentResult(out.trim(), primaryName)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "$primaryName timed out; failing over to $fallbackName", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "$primaryName transient failure; failing over to $fallbackName", e)
        }

        val fallbackOut = withTimeout(FALLBACK_TIMEOUT_MS) {
            val sb = StringBuilder()
            fallback.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onStreamChunk(sb.toString())
                }
            }
            sb.toString()
        }
        if (fallbackOut.isBlank()) throw IllegalStateException("AI model returned an empty response.")
        return CouncilAgentResult(fallbackOut.trim(), fallbackName)
    }

    suspend fun runRoleTurn(
        role: CouncilRole,
        topic: String,
        instructions: String?,
        priorContext: String,
        language: String,
        complexity: DiscussionComplexity,
        onStreamChunk: (String) -> Unit
    ): CouncilAgentResult {
        val langRule = if (language == "en") {
            "Respond in clear, structured English. Explicitly distinguish VERIFIED FACTS, OPINIONS, ASSUMPTIONS, and UNCERTAINTIES. Never fabricate URLs, studies, or claim live web browsing was executed when it was not."
        } else {
            "Jibu kwa Kiswahili fasaha, rahisi kueleweka kwa mtumiaji wa kawaida lakini cha kitaalamu. Tenganisha wazi: UKWELI ULIOTHIBITISHWA, MAONI, DHANA, na MAMBO YASIYO NA UHAKIKA. USIBUNI vyanzo vya uwongo, viungo (URL), au kudai umefanya utafiti wa moja kwa moja mtandaoni kama hujapewa vyanzo hivyo."
        }

        val roleMandate = when (role) {
            CouncilRole.COUNCIL_DIRECTOR ->
                "You are the COUNCIL DIRECTOR (Mkurugenzi wa Baraza). Understand the topic, assess complexity (${complexity.code}), set the agenda, and assign focused questions to Research AI, Analyst AI, Debate AI, Critical Thinker, Fact Checker, and Final Judge."
            CouncilRole.RESEARCH_AI ->
                "You are RESEARCH AI (Mtafiti AI). Gather relevant background principles, historical/domain context, and known evidence. Clearly mark what is established knowledge vs. what requires external verification. Never fabricate sources."
            CouncilRole.ANALYST_AI ->
                "You are ANALYST AI (Mchambuzi AI). Deeply analyze root causes, practical implications, benefits, risks, and real-world impact (especially relevant to everyday users and East Africa/global context where applicable)."
            CouncilRole.DEBATE_AI ->
                "You are DEBATE AI (Mjadili AI). Present strong arguments FOR and counterarguments AGAINST the previous analysis. Directly challenge assumptions with respectful, sharp logic."
            CouncilRole.CRITICAL_THINKER ->
                "You are CRITICAL THINKER (Mkosoaji wa Kina). Examine blind spots, contradictions, edge cases, hidden biases, and overlooked alternative solutions."
            CouncilRole.FACT_CHECKER ->
                "You are FACT CHECKER (Mhakiki wa Ukweli). Audit all factual claims made by the council so far. Classify key claims into [VERIFIED], [UNCERTAIN], or [OPINION/ASSUMPTION], and explicitly warn against unsupported claims."
            CouncilRole.FINAL_JUDGE ->
                "You are FINAL JUDGE (Hakimu wa Mwisho). Synthesize the entire council deliberation into one clear, authoritative conclusion with sections: AGREEMENTS, DISAGREEMENTS, VERIFIED FACTS VS UNCERTAINTIES, FINAL CONCLUSION, and PRACTICAL RECOMMENDATIONS."
        }

        val prompt = buildString {
            appendLine(roleMandate)
            appendLine(langRule)
            appendLine()
            appendLine("TOPIC: $topic")
            if (!instructions.isNullOrBlank()) {
                appendLine("USER INSTRUCTIONS: $instructions")
            }
            if (priorContext.isNotBlank()) {
                appendLine()
                appendLine("COUNCIL CONTEXT SO FAR:")
                appendLine(priorContext.takeLast(5500))
            }
        }

        val useFlashPrimary = role == CouncilRole.RESEARCH_AI || role == CouncilRole.FACT_CHECKER
        val primary = if (useFlashPrimary) researchFlash else primaryHydrogen
        val primaryName = if (useFlashPrimary) "gemini-3.8-flash" else "gemini-4-hydrogen"

        return streamWithFallback(
            primary = primary,
            primaryName = primaryName,
            fallback = fallbackLite,
            fallbackName = "gemini-3.5-flash-lite",
            promptText = prompt,
            onStreamChunk = onStreamChunk
        )
    }

    suspend fun askCouncilFollowUp(
        topic: String,
        conclusion: String,
        followUpQuestion: String,
        language: String,
        onStreamChunk: (String) -> Unit
    ): CouncilAgentResult {
        val langRule = if (language == "en") "Answer clearly in English." else "Jibu kwa Kiswahili fasaha."
        val prompt = """
            You are the LUSUKA AI COUNCIL (represented by the Council Director & Final Judge).
            Original Topic: $topic
            Previous Final Conclusion: ${conclusion.take(3000)}
            User Follow-up Question: $followUpQuestion
            $langRule Distinguish verified facts from opinions/uncertainties and never fabricate sources.
        """.trimIndent()

        return streamWithFallback(
            primary = primaryHydrogen,
            primaryName = "gemini-4-hydrogen",
            fallback = fallbackLite,
            fallbackName = "gemini-3.5-flash-lite",
            promptText = prompt,
            onStreamChunk = onStreamChunk
        )
    }

    suspend fun transcribeVoiceNote(audioBytes: ByteArray, language: String): String {
        val instruction = if (language == "en") {
            "Listen to this audio (which may be in English or Kiswahili) and output ONLY the exact spoken transcript with no extra commentary."
        } else {
            "Sikiliza sauti hii (inaweza kuwa kwa Kiswahili au Kiingereza) na uandike maandishi halisi yaliyosemwa tu bila maelezo ya ziada."
        }
        val audioPrompt = content {
            inlineData(audioBytes, "audio/mp4")
            text(instruction)
        }
        try {
            val res = withTimeout(PRIMARY_TIMEOUT_MS) {
                primaryHydrogen.generateContent(audioPrompt)
            }
            val text = res.text?.trim().orEmpty()
            if (text.isNotBlank()) return text
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary audio transcription timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary audio transcription transient failure; falling back", e)
        }

        val fallbackRes = withTimeout(FALLBACK_TIMEOUT_MS) {
            fallbackLite.generateContent(audioPrompt)
        }
        return fallbackRes.text?.trim().orEmpty()
            .ifBlank { throw IllegalStateException("Haikuwezekana kutafsiri sauti.") }
    }
}
