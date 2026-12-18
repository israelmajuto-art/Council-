package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.CouncilRole
import com.example.data.Discussion
import com.example.data.DiscussionComplexity
import com.example.data.DiscussionMessage
import com.example.data.DiscussionStages
import com.example.data.SystemSettings
import com.example.i18n.stringsFor
import com.example.ui.theme.AmberCost
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldCredit
import com.example.voice.CouncilVoiceManager

@Composable
fun LiveCouncilScreen(
    availableCredits: Long,
    activeDiscussion: Discussion?,
    messages: List<DiscussionMessage>,
    settings: SystemSettings,
    isRunning: Boolean,
    isTranscribingVoice: Boolean,
    streamingRole: CouncilRole?,
    streamingText: String,
    liveStage: Int,
    statusBanner: String?,
    language: String,
    voiceManager: CouncilVoiceManager,
    onStartTextSession: (topic: String, instructions: String, complexity: DiscussionComplexity) -> Unit,
    onSubmitVoiceNote: (audioBytes: ByteArray, complexity: DiscussionComplexity) -> Unit,
    onStartLiveVoiceSession: (spokenTopic: String, complexity: DiscussionComplexity) -> Unit,
    onSendFollowUp: (question: String) -> Unit,
    onDismissBanner: () -> Unit
) {
    val context = LocalContext.current
    val strings = stringsFor(language)
    val isSw = language != "en"

    var inputTab by remember { mutableIntStateOf(0) } // 0 = Text, 1 = Voice Note, 2 = Live Voice
    var topicInput by remember { mutableStateOf("") }
    var instructionsInput by remember { mutableStateOf("") }
    var followUpInput by remember { mutableStateOf("") }
    var selectedComplexity by remember { mutableStateOf(DiscussionComplexity.MODERATE) }

    val requiredCost = when (selectedComplexity) {
        DiscussionComplexity.SIMPLE -> settings.simpleCost
        DiscussionComplexity.MODERATE -> settings.moderateCost
        DiscussionComplexity.COMPLEX -> settings.complexCost
        DiscussionComplexity.ADVANCED -> settings.advancedCost
        DiscussionComplexity.VERY_ADVANCED -> settings.veryAdvancedCost
    }
    val remainingCredits = availableCredits - requiredCost

    val isSpeaking by voiceManager.isSpeaking.collectAsState()
    val isAudioPaused by voiceManager.isAudioPaused.collectAsState()
    val activeVoiceRole by voiceManager.activeSpeakingRole.collectAsState()
    val isRecordingNote by voiceManager.isRecordingVoiceNote.collectAsState()
    val recordedFile by voiceManager.recordedVoiceFile.collectAsState()
    val isPreviewPlaying by voiceManager.isPreviewPlaying.collectAsState()
    val isListeningLive by voiceManager.isListeningLive.collectAsState()

    var liveVoiceError by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            liveVoiceError = if (isSw) "Ruhusa ya maikrofoni inahitajika." else "Microphone permission is required."
        }
    }

    fun ensureMicPermission(onGranted: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            onGranted()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val currentSpeakingCode = streamingRole?.code ?: activeVoiceRole?.code
    val displayedStage = if (isRunning) liveStage else (activeDiscussion?.currentStage?.toInt() ?: 1)
    val displayedStageLabel = if (isRunning) {
        DiscussionStages.labelFor(liveStage, language)
    } else {
        activeDiscussion?.stageLabel?.ifBlank { DiscussionStages.labelFor(1, language) }
            ?: DiscussionStages.labelFor(1, language)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Stage & Progress Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (isSw) "Hatua $displayedStage / 11" else "Stage $displayedStage / 11",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = displayedStageLabel,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isSpeaking || isAudioPaused) {
                    IconButton(
                        onClick = {
                            if (isAudioPaused) voiceManager.resumeSpeech() else voiceManager.pauseSpeech()
                        },
                        modifier = Modifier.testTag("council_audio_pause_resume")
                    ) {
                        Icon(
                            imageVector = if (isAudioPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (isAudioPaused) strings.resumeAudio else strings.pauseAudio,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = { voiceManager.speakConversation(messages) },
                        modifier = Modifier.testTag("council_listen_all")
                    ) {
                        Icon(
                            imageVector = Icons.Default.VolumeUp,
                            contentDescription = strings.listenAll,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        LinearProgressIndicator(
            progress = { (displayedStage / 11f).coerceIn(0.05f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )

        // 7 Animated AI Council Member Avatars
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(CouncilRole.entries) { role ->
                val isRoleSpeaking = currentSpeakingCode == role.code
                val pulseTransition = rememberInfiniteTransition(label = role.code)
                val pulseScale by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = if (isRoleSpeaking) 1.13f else 1f,
                    animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
                    label = "avatar_pulse"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(74.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(role.accentColor.copy(alpha = 0.35f), Color(0xFF1E293B)))
                            )
                            .border(
                                width = if (isRoleSpeaking) 2.5.dp else 1.dp,
                                color = if (isRoleSpeaking) role.accentColor else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = role.shortBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isRoleSpeaking) role.accentColor else Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = role.displayName(language),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRoleSpeaking) role.accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        statusBanner?.let { banner ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(banner, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismissBanner) { Text("OK") }
                }
            }
        }

        // Discussion Stream & Final Report
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty() && streamingRole == null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (isSw) {
                                    "Baraza liko tayari. Tuma mada kwa Maandishi, Voice Note, au Sauti Mubashara."
                                } else {
                                    "The Council is ready. Submit a topic via Text, Voice Note, or Live Voice."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val role = CouncilRole.fromCode(msg.roleCode)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "${msg.roleName} • ${if (isSw) "Hatua" else "Stage"} ${msg.stageNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (msg.roleCode == "user") MaterialTheme.colorScheme.tertiary else role.accentColor
                                )
                                Text(
                                    text = msg.modelName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (msg.roleCode != "user") {
                                IconButton(
                                    onClick = { voiceManager.speakSingle(role, msg.content) }
                                ) {
                                    Icon(
                                        Icons.Default.VolumeUp,
                                        contentDescription = if (isSw) "Sikiliza mchango huu" else "Replay message",
                                        tint = role.accentColor
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(msg.content, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            if (streamingRole != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, streamingRole.accentColor, RoundedCornerShape(14.dp))
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                text = "${streamingRole.displayName(language)} (${if (isSw) "Anachangia..." else "Speaking..."})",
                                style = MaterialTheme.typography.labelMedium,
                                color = streamingRole.accentColor
                            )
                            Spacer(Modifier.height(6.dp))
                            if (streamingText.isBlank()) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            } else {
                                Text(streamingText, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }

            if (activeDiscussion?.status == "completed" && !activeDiscussion.finalConclusion.isNullOrBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF172554)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isSw) "RIPOTI KAMILI NA HITIMISHO" else "COMPLETE REPORT & CONCLUSION",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EmeraldCredit
                                )
                                TextButton(
                                    onClick = {
                                        voiceManager.speakSingle(CouncilRole.FINAL_JUDGE, activeDiscussion.finalConclusion)
                                    }
                                ) {
                                    Text(strings.listenConclusion)
                                }
                            }
                            Text(
                                text = activeDiscussion.sourcesNote.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Follow-up input if discussion is completed
        if (activeDiscussion?.status == "completed" && !isRunning) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = followUpInput,
                    onValueChange = { followUpInput = it },
                    placeholder = { Text(strings.followUpHint) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("council_followup_input")
                )
                Button(
                    onClick = {
                        val q = followUpInput
                        followUpInput = ""
                        onSendFollowUp(q)
                    },
                    enabled = followUpInput.isNotBlank(),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("council_followup_send")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = strings.sendFollowUp)
                }
            }
        }

        // Complexity Selector + Credit Preview Bar
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DiscussionComplexity.entries) { c ->
                val cCost = when (c) {
                    DiscussionComplexity.SIMPLE -> settings.simpleCost
                    DiscussionComplexity.MODERATE -> settings.moderateCost
                    DiscussionComplexity.COMPLEX -> settings.complexCost
                    DiscussionComplexity.ADVANCED -> settings.advancedCost
                    DiscussionComplexity.VERY_ADVANCED -> settings.veryAdvancedCost
                }
                FilterChip(
                    selected = selectedComplexity == c,
                    onClick = { selectedComplexity = c },
                    label = { Text("${c.label(language)} ($cCost)") }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${strings.requiredCredits}: $requiredCost", style = MaterialTheme.typography.labelMedium, color = AmberCost)
                Text("${strings.availableCredits}: $availableCredits", style = MaterialTheme.typography.labelMedium, color = EmeraldCredit)
                Text(
                    "${strings.remainingBalance}: $remainingCredits",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (remainingCredits >= 0) MaterialTheme.colorScheme.tertiary else CoralError
                )
            }
        }

        // 3 Topic Submission Tabs: Text | Voice Note | Live Voice
        TabRow(selectedTabIndex = inputTab, containerColor = MaterialTheme.colorScheme.surface) {
            Tab(selected = inputTab == 0, onClick = { inputTab = 0 }, text = { Text(strings.textTab, maxLines = 1) })
            Tab(selected = inputTab == 1, onClick = { inputTab = 1 }, text = { Text(strings.voiceNoteTab, maxLines = 1) })
            Tab(selected = inputTab == 2, onClick = { inputTab = 2 }, text = { Text(strings.liveVoiceTab, maxLines = 1) })
        }

        when (inputTab) {
            0 -> {
                OutlinedTextField(
                    value = topicInput,
                    onValueChange = { topicInput = it },
                    placeholder = { Text(strings.topicHint) },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("council_topic_input")
                )
                OutlinedTextField(
                    value = instructionsInput,
                    onValueChange = { instructionsInput = it },
                    placeholder = { Text(strings.instructionsHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val t = topicInput
                        val inst = instructionsInput
                        topicInput = ""
                        instructionsInput = ""
                        onStartTextSession(t, inst, selectedComplexity)
                    },
                    enabled = !isRunning && topicInput.isNotBlank() && remainingCredits >= 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("council_submit_text_button")
                ) {
                    Text(if (remainingCredits < 0) strings.insufficientCreditsMsg else strings.submitTopic)
                }
            }

            1 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            ensureMicPermission {
                                if (isRecordingNote) {
                                    voiceManager.stopVoiceNoteRecording()
                                } else {
                                    voiceManager.startVoiceNoteRecording()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecordingNote) CoralError else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("voice_note_record_button")
                    ) {
                        Icon(if (isRecordingNote) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isRecordingNote) strings.stopRecording else strings.recordVoiceNote)
                    }

                    if (recordedFile != null && !isRecordingNote) {
                        OutlinedButton(
                            onClick = { voiceManager.togglePreviewRecordedVoiceNote() },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("voice_note_preview_button")
                        ) {
                            Icon(if (isPreviewPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(strings.previewRecording)
                        }
                    }
                }

                if (recordedFile != null && !isRecordingNote) {
                    Button(
                        onClick = {
                            val bytes = recordedFile?.readBytes() ?: return@Button
                            voiceManager.clearRecordedVoiceNote()
                            onSubmitVoiceNote(bytes, selectedComplexity)
                        },
                        enabled = !isRunning && !isTranscribingVoice && remainingCredits >= 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("voice_note_submit_button")
                    ) {
                        if (isTranscribingVoice) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(strings.transcribeAndSubmit)
                    }
                }
            }

            2 -> {
                liveVoiceError?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = CoralError)
                }
                Button(
                    onClick = {
                        ensureMicPermission {
                            liveVoiceError = null
                            if (isListeningLive) {
                                voiceManager.stopLiveListening()
                            } else {
                                voiceManager.startLiveVoiceListening(
                                    language = language,
                                    onResult = { spoken ->
                                        if (activeDiscussion?.status == "completed" && !isRunning) {
                                            onSendFollowUp(spoken)
                                        } else {
                                            onStartLiveVoiceSession(spoken, selectedComplexity)
                                        }
                                    },
                                    onError = { err -> liveVoiceError = err }
                                )
                            }
                        }
                    },
                    enabled = remainingCredits >= 0 || activeDiscussion?.status == "completed",
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListeningLive) CoralError else MaterialTheme.colorScheme.secondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("live_voice_button")
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            isListeningLive -> if (isSw) "Inasikiliza... Gusa kusimama" else "Listening... Tap to stop"
                            isSpeaking -> strings.interruptCouncil
                            else -> strings.startLiveVoice
                        }
                    )
                }
            }
        }
    }
}
