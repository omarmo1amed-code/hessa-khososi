package com.example.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.sqrt

private const val TAG = "SpeechManager"

enum class TtsState { IDLE, SPEAKING, PAUSED }

class SpeechManager(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var lastFullText = ""
    private var currentVoicePref = "male"
    private var currentSpeed = 1.0f

    private var mediaPlayer: MediaPlayer? = null
    private var visualizer: Visualizer? = null
    private var tempAudioFile: File? = null
    private var pendingSynthUtteranceId: String? = null
    private var pendingSynthFile: File? = null

    private val _ttsState = MutableStateFlow(TtsState.IDLE)
    val ttsState: StateFlow<TtsState> = _ttsState.asStateFlow()

    private val _activeUtteranceId = MutableStateFlow<String?>(null)
    val activeUtteranceId: StateFlow<String?> = _activeUtteranceId.asStateFlow()

    private val _ttsError = MutableStateFlow<String?>(null)
    val ttsError: StateFlow<String?> = _ttsError.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    // Real incoming microphone RMS amplitude (0f..1f)
    private val _speechLevel = MutableStateFlow(0f)
    val speechLevel: StateFlow<Float> = _speechLevel.asStateFlow()

    // Real outgoing tutor audio amplitude (0f..1f) from Visualizer waveform (or TTS word-boundary pulse fallback)
    private val _outputAudioLevel = MutableStateFlow(0f)
    val outputAudioLevel: StateFlow<Float> = _outputAudioLevel.asStateFlow()

    private val decayRunnable = Runnable {
        if (_ttsState.value == TtsState.SPEAKING) {
            _outputAudioLevel.value = (_outputAudioLevel.value * 0.45f).coerceAtLeast(0.08f)
        } else {
            _outputAudioLevel.value = 0f
        }
    }

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val egLocale = Locale.forLanguageTag("ar-EG")
                    val arLocale = Locale.forLanguageTag("ar")
                    val res = engine.setLanguage(egLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(arLocale)
                    }
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            if (utteranceId == pendingSynthUtteranceId) return
                            _ttsState.value = TtsState.SPEAKING
                        }

                        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                            if (utteranceId == pendingSynthUtteranceId) return
                            // Word-boundary cadence fallback only when direct tts.speak() is active
                            if (mediaPlayer == null && _ttsState.value == TtsState.SPEAKING) {
                                val wordLen = (end - start).coerceIn(1, 12)
                                val energy = (0.35f + (wordLen / 18f)).coerceIn(0.35f, 0.85f)
                                _outputAudioLevel.value = energy
                                mainHandler.removeCallbacks(decayRunnable)
                                mainHandler.postDelayed(decayRunnable, 190L)
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            if (utteranceId != null && utteranceId == pendingSynthUtteranceId) {
                                val file = pendingSynthFile
                                pendingSynthUtteranceId = null
                                pendingSynthFile = null
                                mainHandler.post {
                                    if (file != null && file.exists() && file.length() > 44L) {
                                        playSynthesizedFileWithVisualizer(file)
                                    } else {
                                        fallbackDirectSpeak(lastFullText)
                                    }
                                }
                                return
                            }
                            _ttsState.value = TtsState.IDLE
                            _activeUtteranceId.value = null
                            _outputAudioLevel.value = 0f
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            handleTtsError(utteranceId)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            handleTtsError(utteranceId)
                        }
                    })
                    isTtsReady = true
                    applyVoiceSettings(currentVoicePref, currentSpeed)
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status=$status")
                    _ttsError.value = "محرك النطق الصوتي غير متاح حالياً على هذا الجهاز."
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TTS", e)
            _ttsError.value = "تعذر تشغيل خدمة القراءة الصوتية."
        }
    }

    private fun handleTtsError(utteranceId: String?) {
        if (utteranceId != null && utteranceId == pendingSynthUtteranceId) {
            pendingSynthUtteranceId = null
            pendingSynthFile?.delete()
            pendingSynthFile = null
            mainHandler.post { fallbackDirectSpeak(lastFullText) }
            return
        }
        _ttsState.value = TtsState.IDLE
        _activeUtteranceId.value = null
        _outputAudioLevel.value = 0f
    }

    fun applyVoiceSettings(voicePref: String, speed: Float) {
        currentVoicePref = voicePref
        currentSpeed = speed.coerceIn(0.6f, 1.8f)
        val engine = tts ?: return
        if (!isTtsReady) return
        engine.setSpeechRate(currentSpeed)
        val pitch = if (voicePref == "female") 1.15f else 0.90f
        engine.setPitch(pitch)
        try {
            val arabicVoices = engine.voices.orEmpty().filter {
                it.locale.language.startsWith("ar", ignoreCase = true)
            }
            val matched = arabicVoices.firstOrNull { voice ->
                val name = voice.name.lowercase()
                if (voicePref == "female") {
                    name.contains("female") || name.contains("arz") || name.contains("laila") ||
                        name.contains("salma") || name.contains("f_") || name.contains("ar-xa-x-arc") ||
                        name.contains("ar-xa-x-ard")
                } else {
                    name.contains("male") || name.contains("m_") || name.contains("ar-xa-x-are") ||
                        name.contains("ar-xa-x-arz")
                }
            }
            if (matched != null) {
                engine.voice = matched
            }
        } catch (e: Exception) {
            Log.w(TAG, "Voice selection fallback to pitch adjustment: ${e.message}")
        }
    }

    fun speak(
        rawText: String,
        itemId: String,
        voicePref: String = currentVoicePref,
        speed: Float = currentSpeed,
        reactiveOutput: Boolean = true
    ) {
        val cleaned = cleanTextForSpeech(rawText)
        if (cleaned.isBlank()) return
        if (!isTtsReady || tts == null) {
            _ttsError.value = "خدمة النطق الصوتي غير جاهزة بعد. تأكد من تفعيل حزمة اللغة العربية."
            return
        }
        stopPlaybackOnly()
        _ttsError.value = null
        lastFullText = cleaned
        applyVoiceSettings(voicePref, speed)
        _activeUtteranceId.value = itemId
        _ttsState.value = TtsState.SPEAKING

        val hasAudioPermission = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        // Use real synthesizeToFile + MediaPlayer + Visualizer when reactive audio output is desired & permitted
        if (reactiveOutput && hasAudioPermission && cleaned.length <= 2400) {
            try {
                val outFile = File(appContext.cacheDir, "hessa_tts_${UUID.randomUUID()}.wav")
                val uttId = "synth_${UUID.randomUUID()}"
                pendingSynthUtteranceId = uttId
                pendingSynthFile = outFile
                val result = tts?.synthesizeToFile(cleaned, Bundle(), outFile, uttId)
                if (result == TextToSpeech.SUCCESS) {
                    return
                }
                pendingSynthUtteranceId = null
                pendingSynthFile = null
                outFile.delete()
            } catch (e: Exception) {
                Log.w(TAG, "synthesizeToFile failed, falling back to direct TTS: ${e.message}")
                pendingSynthUtteranceId = null
                pendingSynthFile?.delete()
                pendingSynthFile = null
            }
        }
        fallbackDirectSpeak(cleaned)
    }

    private fun fallbackDirectSpeak(cleaned: String) {
        if (cleaned.isBlank() || tts == null) {
            _ttsState.value = TtsState.IDLE
            _outputAudioLevel.value = 0f
            return
        }
        val utteranceId = UUID.randomUUID().toString()
        _ttsState.value = TtsState.SPEAKING
        tts?.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private fun playSynthesizedFileWithVisualizer(file: File) {
        releaseMediaPlayer()
        tempAudioFile = file
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    releaseMediaPlayer()
                    _ttsState.value = TtsState.IDLE
                    _activeUtteranceId.value = null
                    _outputAudioLevel.value = 0f
                }
                setOnErrorListener { _, _, _ ->
                    releaseMediaPlayer()
                    fallbackDirectSpeak(lastFullText)
                    true
                }
                prepare()
            }
            mediaPlayer = mp
            attachVisualizer(mp.audioSessionId)
            _ttsState.value = TtsState.SPEAKING
            mp.start()
        } catch (e: Exception) {
            Log.w(TAG, "MediaPlayer reactive playback failed, falling back to direct TTS", e)
            releaseMediaPlayer()
            fallbackDirectSpeak(lastFullText)
        }
    }

    private fun attachVisualizer(audioSessionId: Int) {
        try {
            val viz = Visualizer(audioSessionId)
            val range = Visualizer.getCaptureSizeRange()
            val captureSize = range.getOrNull(0)?.coerceAtLeast(128) ?: 128
            viz.captureSize = captureSize
            viz.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int
                    ) {
                        if (waveform != null && _ttsState.value == TtsState.SPEAKING) {
                            _outputAudioLevel.value = computePcmWaveformRms(waveform)
                        }
                    }

                    override fun onFftDataCapture(
                        visualizer: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int
                    ) {}
                },
                (Visualizer.getMaxCaptureRate() / 2).coerceAtLeast(1000),
                true,
                false
            )
            viz.enabled = true
            visualizer = viz
        } catch (e: Exception) {
            Log.w(TAG, "Visualizer attach skipped: ${e.message}")
        }
    }

    private fun releaseMediaPlayer() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Exception) {}
        visualizer = null

        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {}
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null

        try {
            tempAudioFile?.delete()
        } catch (_: Exception) {}
        tempAudioFile = null
    }

    private fun stopPlaybackOnly() {
        mainHandler.removeCallbacks(decayRunnable)
        pendingSynthUtteranceId = null
        try {
            pendingSynthFile?.delete()
        } catch (_: Exception) {}
        pendingSynthFile = null
        releaseMediaPlayer()
        tts?.stop()
        _outputAudioLevel.value = 0f
    }

    fun pauseOrStop() {
        val mp = mediaPlayer
        if (mp != null && mp.isPlaying) {
            mp.pause()
            _ttsState.value = TtsState.PAUSED
            _outputAudioLevel.value = 0f
            return
        }
        stopPlaybackOnly()
        _ttsState.value = if (lastFullText.isNotBlank()) TtsState.PAUSED else TtsState.IDLE
    }

    fun stop() {
        stopPlaybackOnly()
        _ttsState.value = TtsState.IDLE
        _activeUtteranceId.value = null
    }

    fun resumeLast() {
        val mp = mediaPlayer
        if (mp != null && _ttsState.value == TtsState.PAUSED) {
            _ttsState.value = TtsState.SPEAKING
            mp.start()
            return
        }
        val id = _activeUtteranceId.value ?: "resume"
        if (lastFullText.isNotBlank()) {
            speak(lastFullText, id, currentVoicePref, currentSpeed)
        }
    }

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        if (muted && _isListening.value) {
            stopListening()
        }
    }

    fun startListening(
        onResult: (String) -> Unit,
        onError: (String, Boolean) -> Unit
    ) {
        _isMuted.value = false
        stop()
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onError("خدمة التعرف على الصوت غير متاحة على هذا الجهاز.", true)
            return
        }
        stopListening()
        _partialTranscript.value = ""
        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                _speechLevel.value = normalizeMicRms(rmsdB)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _isListening.value = false
                _speechLevel.value = 0f
            }

            override fun onError(error: Int) {
                _isListening.value = false
                _speechLevel.value = 0f
                val isConnectionIssue = error == SpeechRecognizer.ERROR_NETWORK ||
                    error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_SERVER
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "لم أسمع صوتك بوضوح، حاول مرة أخرى."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "انتهى وقت الانتظار للصوت، اضغط وتحدث."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "انقطع الاتصال بالإنترنت أثناء الاستماع."
                    SpeechRecognizer.ERROR_SERVER ->
                        "حدث خطأ في خادم التعرف على الصوت. أعد المحاولة."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "يرجى السماح بصلاحية الميكروفون للتحدث مع المدرس."
                    else -> "تعذر التعرف على الصوت، جرب المحاولة مرة ثانية."
                }
                onError(msg, isConnectionIssue)
            }

            override fun onResults(results: Bundle?) {
                _isListening.value = false
                _speechLevel.value = 0f
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull().orEmpty().trim()
                _partialTranscript.value = spoken
                if (spoken.isNotBlank()) {
                    onResult(spoken)
                } else {
                    onError("لم يتم التقاط كلام واضح.", false)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                _partialTranscript.value = matches?.firstOrNull().orEmpty()
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "SpeechRecognizer start failed", e)
            _isListening.value = false
            onError("حدث خطأ أثناء تشغيل الميكروفون.", false)
        }
    }

    fun startListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        startListening(
            onResult = onResult,
            onError = { msg, _ -> onError(msg) }
        )
    }

    fun stopListening() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        _isListening.value = false
        _speechLevel.value = 0f
    }

    fun release() {
        stopListening()
        stop()
        tts?.shutdown()
        tts = null
        isTtsReady = false
    }

    companion object {
        fun normalizeMicRms(rmsdB: Float): Float {
            return ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        /**
         * Computes real normalized RMS energy (0f..1f) from an unsigned 8-bit PCM waveform
         * buffer returned by android.media.audiofx.Visualizer (silence centered at 128).
         */
        fun computePcmWaveformRms(waveform: ByteArray): Float {
            if (waveform.isEmpty()) return 0f
            var sumSq = 0.0
            for (sample in waveform) {
                val unsigned = (sample.toInt() and 0xFF) - 128
                sumSq += (unsigned * unsigned).toDouble()
            }
            val rms = sqrt(sumSq / waveform.size) / 128.0
            return (rms * 3.2).toFloat().coerceIn(0f, 1f)
        }

        fun cleanTextForSpeech(input: String): String {
            return input
                .replace(Regex("```[\\s\\S]*?```"), " ")
                .replace(Regex("[*#_`~>|]"), " ")
                .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
                .replace("=", " يساوي ")
                .replace("+", " زائد ")
                .replace("÷", " على ")
                .replace("×", " في ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
