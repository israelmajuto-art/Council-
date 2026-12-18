package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CouncilAiEngine
import com.example.data.CouncilRepository
import com.example.data.CouncilRole
import com.example.data.Discussion
import com.example.data.DiscussionComplexity
import com.example.data.DiscussionMessage
import com.example.data.DiscussionStages
import com.example.data.GlobalAnnouncement
import com.example.data.CreditTransaction
import com.example.data.SystemSettings
import com.example.data.UiState
import com.example.data.UserAccount
import com.example.data.UserNotification
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "CouncilViewModel"

class CouncilViewModel(
    private val repository: CouncilRepository,
    private val aiEngine: CouncilAiEngine,
    private val currentUserId: String
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _activeDiscussionId = MutableStateFlow<String?>(null)
    val activeDiscussionId: StateFlow<String?> = _activeDiscussionId.asStateFlow()

    private val _isCouncilRunning = MutableStateFlow(false)
    val isCouncilRunning: StateFlow<Boolean> = _isCouncilRunning.asStateFlow()

    private val _streamingRole = MutableStateFlow<CouncilRole?>(null)
    val streamingRole: StateFlow<CouncilRole?> = _streamingRole.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _liveStage = MutableStateFlow(1)
    val liveStage: StateFlow<Int> = _liveStage.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _voucherStatus = MutableStateFlow<String?>(null)
    val voucherStatus: StateFlow<String?> = _voucherStatus.asStateFlow()

    private val _isTranscribingVoice = MutableStateFlow(false)
    val isTranscribingVoice: StateFlow<Boolean> = _isTranscribingVoice.asStateFlow()

    val accountState: StateFlow<UiState<UserAccount?>> = repository.observeUserAccount(currentUserId)
        .map<UserAccount?, UiState<UserAccount?>> { UiState.Success(it) }
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(UiState.Error((fe ?: error).message ?: "Imeshindwa kupakia akaunti."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val discussionsState: StateFlow<UiState<List<Discussion>>> = repository.observeMyDiscussions(currentUserId)
        .map<List<Discussion>, UiState<List<Discussion>>> { UiState.Success(it) }
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(UiState.Error((fe ?: error).message ?: "Imeshindwa kupakia historia."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<DiscussionMessage>> = _activeDiscussionId
        .flatMapLatest { discId ->
            if (discId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(currentUserId, discId)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val transactions: StateFlow<List<CreditTransaction>> = repository.observeTransactions(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<UserNotification>> = repository.observeNotifications(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val announcements: StateFlow<List<GlobalAnnouncement>> = repository.observeAnnouncements()
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val systemSettings: StateFlow<SystemSettings> = repository.observeSystemSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SystemSettings())

    fun initializeSession(user: FirebaseUser) {
        viewModelScope.launch {
            repository.ensureUserInitialized(user, "sw")
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isAdmin.value = repository.checkIsAdmin(user.uid, user.email, user.isEmailVerified)
        }
    }

    fun clearStatusBanner() { _statusBanner.value = null }
    fun clearVoucherStatus() { _voucherStatus.value = null }

    fun selectDiscussion(discussionId: String) {
        _activeDiscussionId.value = discussionId
    }

    fun setLanguage(lang: String) {
        viewModelScope.launch {
            repository.updatePreferredLanguage(lang)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun costFor(complexity: DiscussionComplexity, settings: SystemSettings): Long = when (complexity) {
        DiscussionComplexity.SIMPLE -> settings.simpleCost
        DiscussionComplexity.MODERATE -> settings.moderateCost
        DiscussionComplexity.COMPLEX -> settings.complexCost
        DiscussionComplexity.ADVANCED -> settings.advancedCost
        DiscussionComplexity.VERY_ADVANCED -> settings.veryAdvancedCost
    }

    fun startCouncilSession(
        topic: String,
        instructions: String?,
        complexity: DiscussionComplexity,
        inputMode: String,
        language: String,
        onNewContributionAudio: ((CouncilRole, String) -> Unit)? = null
    ) {
        if (_isCouncilRunning.value) return
        val cleanTopic = topic.trim()
        if (cleanTopic.length < 3) {
            _statusBanner.value = if (language == "en") "Please enter a clearer topic." else "Tafadhali andika mada inayoeleweka."
            return
        }

        val cost = costFor(complexity, systemSettings.value)
        viewModelScope.launch {
            _isCouncilRunning.value = true
            _statusBanner.value = null
            var createdDiscId: String? = null

            try {
                val debitResult = repository.startDiscussionWithDebit(
                    topic = cleanTopic,
                    instructions = instructions,
                    inputMode = inputMode,
                    language = language,
                    complexity = complexity,
                    cost = cost
                )
                createdDiscId = debitResult.getOrThrow()
                _activeDiscussionId.value = createdDiscId

                // Execute Stages 1..11 across all 7 AI Council Members
                val contextBuilder = StringBuilder()
                val modelsUsed = linkedSetOf<String>()

                val pipeline = listOf(
                    Triple(CouncilRole.COUNCIL_DIRECTOR, 3, "stage_update"),
                    Triple(CouncilRole.RESEARCH_AI, 4, "research"),
                    Triple(CouncilRole.ANALYST_AI, 5, "analysis"),
                    Triple(CouncilRole.DEBATE_AI, 7, "argument"),
                    Triple(CouncilRole.CRITICAL_THINKER, 8, "critique"),
                    Triple(CouncilRole.FACT_CHECKER, 9, "fact_check"),
                    Triple(CouncilRole.FINAL_JUDGE, 11, "conclusion")
                )

                var finalJudgment = ""
                for ((role, stageNum, msgType) in pipeline) {
                    _liveStage.value = stageNum
                    _streamingRole.value = role
                    _streamingText.value = ""

                    val stageLabel = DiscussionStages.labelFor(stageNum, language)
                    repository.updateDiscussionProgress(createdDiscId, stageNum, stageLabel)

                    val agentResult = aiEngine.runRoleTurn(
                        role = role,
                        topic = cleanTopic,
                        instructions = instructions,
                        priorContext = contextBuilder.toString(),
                        language = language,
                        complexity = complexity,
                        onStreamChunk = { partial -> _streamingText.value = partial }
                    )

                    modelsUsed += agentResult.modelUsed
                    repository.appendDiscussionMessage(
                        discussionId = createdDiscId,
                        roleCode = role.code,
                        roleName = role.displayName(language),
                        modelName = agentResult.modelUsed,
                        stageNumber = stageNum,
                        messageType = msgType,
                        content = agentResult.text
                    )
                    contextBuilder.appendLine("[${role.displayName(language)}]: ${agentResult.text}")
                    if (role == CouncilRole.FINAL_JUDGE) {
                        finalJudgment = agentResult.text
                    }
                    onNewContributionAudio?.invoke(role, agentResult.text)
                }

                val completedLabel = if (language == "en") "Council session completed" else "Mjadala wa Baraza umekamilika"
                repository.completeDiscussionReport(
                    discussionId = createdDiscId,
                    stageLabel = completedLabel,
                    finalConclusion = finalJudgment,
                    agreements = "Tazama uchambuzi wa Hakimu wa Mwisho (Final Judge).",
                    disagreements = "Hoja kinzani zimewasilishwa na Debate AI na Critical Thinker.",
                    recommendations = "Mapendekezo yamejumuishwa kwenye hitimisho kuu.",
                    sourcesNote = if (language == "en") {
                        "No live web browsing was executed; claims are strictly separated into verified knowledge vs uncertainties."
                    } else {
                        "Hakuna utafutaji wa moja kwa moja mtandaoni uliotekelezwa; madai yametenganishwa wazi kati ya ukweli na yasiyo na uhakika."
                    },
                    modelsUsed = modelsUsed.joinToString(", ")
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Council discussion failed", e)
                val discId = createdDiscId
                if (discId != null) {
                    repository.refundDiscussionCredits(discId, e.localizedMessage ?: "System error")
                    _statusBanner.value = if (language == "en") {
                        "Council error: ${e.localizedMessage}. Your $cost credits were automatically refunded."
                    } else {
                        "Hitilafu imetokea: ${e.localizedMessage}. Mikopo yako $cost imerejeshwa kiotomatiki."
                    }
                } else {
                    _statusBanner.value = e.localizedMessage ?: "Imeshindwa kuanza mjadala."
                }
            } finally {
                _streamingRole.value = null
                _streamingText.value = ""
                _isCouncilRunning.value = false
            }
        }
    }

    fun submitVoiceNoteBytes(
        audioBytes: ByteArray,
        complexity: DiscussionComplexity,
        language: String,
        onNewContributionAudio: ((CouncilRole, String) -> Unit)? = null
    ) {
        if (_isCouncilRunning.value || _isTranscribingVoice.value) return
        viewModelScope.launch {
            _isTranscribingVoice.value = true
            try {
                val transcript = aiEngine.transcribeVoiceNote(audioBytes, language)
                _isTranscribingVoice.value = false
                startCouncilSession(
                    topic = transcript,
                    instructions = null,
                    complexity = complexity,
                    inputMode = "voice_note",
                    language = language,
                    onNewContributionAudio = onNewContributionAudio
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _isTranscribingVoice.value = false
                _statusBanner.value = e.localizedMessage ?: "Imeshindwa kutafsiri sauti."
            }
        }
    }

    fun askFollowUp(question: String, language: String, onSpeakReply: ((CouncilRole, String) -> Unit)? = null) {
        val discId = _activeDiscussionId.value ?: return
        val cleanQ = question.trim()
        if (cleanQ.isBlank() || _isCouncilRunning.value) return

        val discussions = (discussionsState.value as? UiState.Success)?.data.orEmpty()
        val currentDisc = discussions.firstOrNull { it.id == discId } ?: return

        viewModelScope.launch {
            _isCouncilRunning.value = true
            _streamingRole.value = CouncilRole.COUNCIL_DIRECTOR
            _streamingText.value = ""
            try {
                repository.appendDiscussionMessage(
                    discussionId = discId,
                    roleCode = "user",
                    roleName = if (language == "en") "User Follow-up" else "Swali la Mtumiaji",
                    modelName = "human",
                    stageNumber = 11,
                    messageType = "user_followup",
                    content = cleanQ
                )
                val reply = aiEngine.askCouncilFollowUp(
                    topic = currentDisc.originalTopic,
                    conclusion = currentDisc.finalConclusion ?: "",
                    followUpQuestion = cleanQ,
                    language = language,
                    onStreamChunk = { _streamingText.value = it }
                )
                repository.appendDiscussionMessage(
                    discussionId = discId,
                    roleCode = CouncilRole.FINAL_JUDGE.code,
                    roleName = CouncilRole.FINAL_JUDGE.displayName(language),
                    modelName = reply.modelUsed,
                    stageNumber = 11,
                    messageType = "evaluation",
                    content = reply.text
                )
                onSpeakReply?.invoke(CouncilRole.FINAL_JUDGE, reply.text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = e.localizedMessage ?: "Imeshindwa kujibu nyongeza."
            } finally {
                _streamingRole.value = null
                _streamingText.value = ""
                _isCouncilRunning.value = false
            }
        }
    }

    fun toggleSaveDiscussion(discussionId: String, currentSaved: Boolean) {
        viewModelScope.launch {
            repository.toggleSaveDiscussion(discussionId, !currentSaved)
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun redeemVoucher(username: String, code: String, language: String) {
        viewModelScope.launch {
            _voucherStatus.value = if (language == "en") "Verifying voucher..." else "Inahakiki vocha..."
            repository.redeemVoucherAtomic(username, code)
                .onSuccess { credits ->
                    _voucherStatus.value = if (language == "en") {
                        "Success! $credits credits added to your balance."
                    } else {
                        "Hongera! Umepokea mikopo $credits kwenye akaunti yako."
                    }
                }
                .onFailure { err ->
                    _voucherStatus.value = err.localizedMessage ?: "Vocha imekataliwa."
                }
        }
    }
}
