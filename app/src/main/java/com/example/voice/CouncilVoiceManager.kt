package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.CouncilRole
import com.example.data.DiscussionMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

private const val TAG = "CouncilVoiceManager"

class CouncilVoiceManager(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var speechRecognizer: SpeechRecognizer? = null
    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null

    private var ttsReady = false
    private var activeLanguage = "sw"
    private var speechQueue: MutableList<Pair<CouncilRole, String>> = mutableListOf()
    private var currentQueueIndex = 0
    private var isPaused = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isAudioPaused = MutableStateFlow(false)
    val isAudioPaused: StateFlow<Boolean> = _isAudioPaused.asStateFlow()

    private val _activeSpeakingRole = MutableStateFlow<CouncilRole?>(null)
    val activeSpeakingRole: StateFlow<CouncilRole?> = _activeSpeakingRole.asStateFlow()

    private val _isListeningLive = MutableStateFlow(false)
    val isListeningLive: StateFlow<Boolean> = _isListeningLive.asStateFlow()

    private val _isRecordingVoiceNote = MutableStateFlow(false)
    val isRecordingVoiceNote: StateFlow<Boolean> = _isRecordingVoiceNote.asStateFlow()

    private val _recordedVoiceFile = MutableStateFlow<File?>(null)
    val recordedVoiceFile: StateFlow<File?> = _recordedVoiceFile.asStateFlow()

    private val _isPreviewPlaying = MutableStateFlow(false)
    val isPreviewPlaying: StateFlow<Boolean> = _isPreviewPlaying.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            applyTtsLanguage(activeLanguage)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    if (!isPaused && currentQueueIndex + 1 < speechQueue.size) {
                        currentQueueIndex += 1
                        speakCurrentQueueItem()
                    } else if (!isPaused) {
                        _isSpeaking.value = false
                        _activeSpeakingRole.value = null
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    _activeSpeakingRole.value = null
                }
            })
        } else {
            Log.w(TAG, "TextToSpeech init failed with status $status")
        }
    }

    fun setLanguage(language: String) {
        activeLanguage = language
        if (ttsReady) applyTtsLanguage(language)
    }

    private fun applyTtsLanguage(language: String) {
        val swLocale = Locale.forLanguageTag("sw-TZ")
        val enLocale = Locale.US
        val target = if (language == "en") enLocale else swLocale
        val res = tts?.setLanguage(target)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Fallback cleanly if device lacks sw-TZ pack
            tts?.setLanguage(Locale.forLanguageTag("sw"))
        }
    }

    fun speakSingle(role: CouncilRole, text: String) {
        if (!ttsReady || text.isBlank()) return
        isPaused = false
        _isAudioPaused.value = false
        speechQueue = mutableListOf(role to text)
        currentQueueIndex = 0
        speakCurrentQueueItem()
    }

    fun speakConversation(messages: List<DiscussionMessage>) {
        if (!ttsReady || messages.isEmpty()) return
        isPaused = false
        _isAudioPaused.value = false
        speechQueue = messages.map { CouncilRole.fromCode(it.roleCode) to it.content }.toMutableList()
        currentQueueIndex = 0
        speakCurrentQueueItem()
    }

    private fun speakCurrentQueueItem() {
        val item = speechQueue.getOrNull(currentQueueIndex) ?: return
        val (role, rawText) = item
        val cleanText = rawText.replace("*", "").replace("#", "").take(3800)
        _activeSpeakingRole.value = role
        _isSpeaking.value = true
        tts?.setPitch(role.voicePitch)
        tts?.setSpeechRate(role.voiceRate)
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "${role.code}_$currentQueueIndex")
    }

    fun pauseSpeech() {
        isPaused = true
        _isAudioPaused.value = true
        _isSpeaking.value = false
        tts?.stop()
    }

    fun resumeSpeech() {
        if (!ttsReady || speechQueue.isEmpty()) return
        isPaused = false
        _isAudioPaused.value = false
        if (currentQueueIndex < speechQueue.size) {
            speakCurrentQueueItem()
        }
    }

    fun stopSpeech() {
        isPaused = false
        _isAudioPaused.value = false
        _isSpeaking.value = false
        _activeSpeakingRole.value = null
        speechQueue.clear()
        tts?.stop()
    }

    // --- VOICE NOTE RECORDING & PREVIEW ---
    fun startVoiceNoteRecording(): Boolean {
        return try {
            stopSpeech()
            stopVoiceNotePreview()
            val file = File(context.cacheDir, "lusuka_voicenote_${System.currentTimeMillis()}.m4a")
            _recordedVoiceFile.value = file
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = rec
            _isRecordingVoiceNote.value = true
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaRecorder", e)
            _isRecordingVoiceNote.value = false
            false
        }
    }

    fun stopVoiceNoteRecording(): File? {
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping MediaRecorder", e)
        } finally {
            mediaRecorder = null
            _isRecordingVoiceNote.value = false
        }
        return _recordedVoiceFile.value
    }

    fun clearRecordedVoiceNote() {
        stopVoiceNotePreview()
        _recordedVoiceFile.value?.delete()
        _recordedVoiceFile.value = null
    }

    fun togglePreviewRecordedVoiceNote() {
        if (_isPreviewPlaying.value) {
            stopVoiceNotePreview()
            return
        }
        val file = _recordedVoiceFile.value ?: return
        if (!file.exists()) return
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    _isPreviewPlaying.value = false
                }
                start()
            }
            _isPreviewPlaying.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play voice note preview", e)
            _isPreviewPlaying.value = false
        }
    }

    fun stopVoiceNotePreview() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
            _isPreviewPlaying.value = false
        }
    }

    // --- LIVE VOICE CONVERSATION (Barge-in interrupt + SpeechRecognizer) ---
    fun startLiveVoiceListening(
        language: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        // Barge-in: immediately silence council TTS so user can interrupt & clarify
        stopSpeech()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError(if (language == "en") "Speech recognition unavailable on this device." else "Utambuzi wa sauti haupatikani kwenye kifaa hiki.")
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListeningLive.value = true
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    _isListeningLive.value = false
                }

                override fun onError(error: Int) {
                    _isListeningLive.value = false
                    onError(
                        if (language == "en") "Could not capture speech (code $error). Try again."
                        else "Sauti haikusikika vizuri (kosa $error). Jaribu tena."
                    )
                }

                override fun onResults(results: Bundle?) {
                    _isListeningLive.value = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!spoken.isNullOrBlank()) {
                        onResult(spoken)
                    } else {
                        onError(if (language == "en") "No speech detected." else "Hakuna maneno yaliyosikika.")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (language == "en") "en-US" else "sw-TZ")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        speechRecognizer?.startListening(intent)
    }

    fun stopLiveListening() {
        _isListeningLive.value = false
        speechRecognizer?.stopListening()
    }

    fun release() {
        stopSpeech()
        stopVoiceNotePreview()
        if (_isRecordingVoiceNote.value) stopVoiceNoteRecording()
        tts?.shutdown()
        tts = null
        speechRecognizer?.destroy()
        speechRecognizer = null
    }
}
