package com.example.ui.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.SpeechManager
import com.example.core.TtsState
import com.example.data.ChatMessage
import com.example.data.FirestoreRepository
import com.example.data.GeminiTutorRepository
import com.example.data.UserProfile
import com.example.ui.components.HessaTopBar
import com.example.ui.components.StatusBanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VoiceTutorScreen(
    profile: UserProfile,
    repo: FirestoreRepository,
    geminiRepo: GeminiTutorRepository,
    speechManager: SpeechManager,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isListening by speechManager.isListening.collectAsState()
    val isMuted by speechManager.isMuted.collectAsState()
    val partialText by speechManager.partialTranscript.collectAsState()
    val speechLevel by speechManager.speechLevel.collectAsState()
    val outputLevel by speechManager.outputAudioLevel.collectAsState()
    val ttsState by speechManager.ttsState.collectAsState()
    val ttsError by speechManager.ttsError.collectAsState()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var showRationale by remember { mutableStateOf(false) }
    var voicePref by remember(profile.voicePreference) { mutableStateOf(profile.voicePreference) }
    var isThinking by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var isDisconnected by remember { mutableStateOf(false) }
    var lastUserText by remember { mutableStateOf("") }
    var lastTutorReply by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }
    var sessionSeconds by remember { mutableLongStateOf(0L) }
    val sessionHistory = remember { mutableStateListOf<ChatMessage>() }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (!granted) {
            errorMsg = "يرجى تفعيل صلاحية الميكروفون من إعدادات التطبيق للتحدث مع المدرس."
        }
    }

    LaunchedEffect(isListening, isThinking, ttsState) {
        if (isListening || isThinking || ttsState == TtsState.SPEAKING) {
            while (true) {
                delay(1000)
                sessionSeconds += 1
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            speechManager.stopListening()
            speechManager.stop()
            if (sessionSeconds > 0) {
                scope.launch { repo.incrementUsage(voiceSecondsDelta = sessionSeconds) }
            }
        }
    }

    fun processSpokenQuestion(spoken: String) {
        lastUserText = spoken
        isThinking = true
        isPaused = false
        isDisconnected = false
        errorMsg = ""
        scope.launch {
            try {
                val reply = geminiRepo.streamTutorReply(
                    grade = profile.grade,
                    subject = "محادثة صوتية",
                    history = sessionHistory.toList(),
                    userMessage = "$spoken\n(رد بإيجاز ووضوح مناسب للاستماع الصوتي باللهجة المصرية.)",
                    onChunk = { partial -> lastTutorReply = partial }
                )
                if (reply.isNotBlank()) {
                    sessionHistory.add(ChatMessage(senderRole = "user", content = spoken))
                    sessionHistory.add(ChatMessage(senderRole = "model", content = reply))
                    repo.incrementUsage(messagesDelta = 1L)
                    speechManager.speak(
                        rawText = reply,
                        itemId = "voice_reply",
                        voicePref = voicePref,
                        speed = profile.speechRate.toFloat(),
                        reactiveOutput = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                isDisconnected = true
                errorMsg = "انقطع الاتصال بالمدرس الصوتي. تأكد من الإنترنت ثم اضغط «إعادة الاتصال»."
            } finally {
                isThinking = false
            }
        }
    }

    fun startMicTurn() {
        if (!hasMicPermission) {
            showRationale = true
            return
        }
        isPaused = false
        isDisconnected = false
        errorMsg = ""
        speechManager.stop()
        speechManager.startListening(
            onResult = { spoken -> processSpokenQuestion(spoken) },
            onError = { msg, connectionIssue ->
                errorMsg = msg
                if (connectionIssue) isDisconnected = true
            }
        )
    }

    val orbState = when {
        isDisconnected -> VoiceOrbState.DISCONNECTED
        isThinking -> VoiceOrbState.THINKING
        isListening -> VoiceOrbState.LISTENING
        ttsState == TtsState.SPEAKING -> VoiceOrbState.SPEAKING
        isPaused || ttsState == TtsState.PAUSED -> VoiceOrbState.PAUSED
        else -> VoiceOrbState.IDLE
    }

    val liveAudioLevel = when (orbState) {
        VoiceOrbState.LISTENING -> speechLevel
        VoiceOrbState.SPEAKING -> outputLevel
        else -> 0f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        HessaTopBar(
            title = "المحادثة الصوتية",
            subtitle = "الوقت: ${sessionSeconds / 60}:${String.format("%02d", sessionSeconds % 60)}",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Voice gender selector
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = voicePref == "male",
                    onClick = {
                        voicePref = "male"
                        speechManager.applyVoiceSettings("male", profile.speechRate.toFloat())
                        scope.launch { repo.updateUserProfile(mapOf("voicePreference" to "male")) }
                    },
                    label = { Text("مدرس (رجل)") }
                )
                FilterChip(
                    selected = voicePref == "female",
                    onClick = {
                        voicePref = "female"
                        speechManager.applyVoiceSettings("female", profile.speechRate.toFloat())
                        scope.launch { repo.updateUserProfile(mapOf("voicePreference" to "female")) }
                    },
                    label = { Text("مدرسة (امرأة)") }
                )
            }

            StatusBanner(
                message = errorMsg.ifBlank { ttsError.orEmpty() },
                isError = true,
                onDismiss = { errorMsg = "" }
            )

            // Large Centered Interactive Live Voice Orb
            VoiceOrb(
                state = orbState,
                inputLevel = speechLevel,
                outputLevel = outputLevel,
                size = 248.dp,
                modifier = Modifier.testTag("voice_orb")
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = voiceOrbStatusLabel(orbState),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("voice_orb_status_label")
                )
                Text(
                    text = when {
                        isMuted -> "الميكروفون مكتوم حالياً"
                        orbState == VoiceOrbState.LISTENING -> "تفاعل مباشر مع صوتك • مستوى ${(liveAudioLevel * 100).toInt()}%"
                        orbState == VoiceOrbState.SPEAKING -> "صوت المدرس يتفاعل مباشرةً مع الموجة الصوتية"
                        orbState == VoiceOrbState.THINKING -> "جاري تحليل سؤالك وتجهيز الإجابة..."
                        orbState == VoiceOrbState.PAUSED -> "اضغط «استئناف» للمتابعة من حيث توقفت"
                        orbState == VoiceOrbState.DISCONNECTED -> "اضغط «إعادة الاتصال» لاستكمال المحادثة"
                        else -> "اضغط زر الميكروفون واسأل بصوتك"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            // Reconnect CTA when disconnected
            if (isDisconnected) {
                Button(
                    onClick = {
                        if (lastUserText.isNotBlank() && lastTutorReply.isBlank()) {
                            processSpokenQuestion(lastUserText)
                        } else {
                            startMicTurn()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("voice_reconnect_button")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("إعادة الاتصال", fontWeight = FontWeight.Bold)
                }
            }

            // Control Dock: Mute | Primary Mic / Resume | End Call
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // Mute / Unmute Mic
                    Surface(
                        shape = CircleShape,
                        color = if (isMuted) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(56.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (isMuted) {
                                    speechManager.setMuted(false)
                                } else {
                                    speechManager.setMuted(true)
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("voice_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                                contentDescription = if (isMuted) "إلغاء كتم الميكروفون" else "كتم الميكروفون",
                                tint = if (isMuted) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Primary Mic / Pause / Resume Action
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(72.dp)
                    ) {
                        IconButton(
                            onClick = {
                                when {
                                    isListening -> {
                                        speechManager.stopListening()
                                        isPaused = true
                                    }
                                    ttsState == TtsState.SPEAKING -> {
                                        speechManager.pauseOrStop()
                                        isPaused = true
                                    }
                                    ttsState == TtsState.PAUSED -> {
                                        isPaused = false
                                        speechManager.resumeLast()
                                    }
                                    else -> startMicTurn()
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("voice_mic_button")
                        ) {
                            Icon(
                                imageVector = when {
                                    isListening -> Icons.Outlined.Stop
                                    ttsState == TtsState.SPEAKING -> Icons.Outlined.Pause
                                    ttsState == TtsState.PAUSED || isPaused -> Icons.Outlined.PlayArrow
                                    else -> Icons.Outlined.Mic
                                },
                                contentDescription = when {
                                    isListening -> "إيقاف الاستماع"
                                    ttsState == TtsState.SPEAKING -> "إيقاف مؤقت"
                                    ttsState == TtsState.PAUSED || isPaused -> "استئناف المحادثة"
                                    else -> "بدء التحدث"
                                },
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    // End Conversation
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.size(56.dp)
                    ) {
                        IconButton(
                            onClick = {
                                speechManager.stopListening()
                                speechManager.stop()
                                isPaused = false
                                isDisconnected = false
                                onBack()
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("voice_end_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CallEnd,
                                contentDescription = "إنهاء المحادثة",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            if (partialText.isNotBlank() || lastUserText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "سؤالك:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isListening && partialText.isNotBlank()) partialText else lastUserText,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            if (lastTutorReply.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "رد المدرس:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = lastTutorReply,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "ملاحظة تقنية: تتفاعل الكرة الصوتية مع شدة صوت الميكروفون الفعلية (SpeechRecognizer RMS) ومع الموجة الصوتية الحقيقية لصوت المدرس (MediaPlayer Visualizer، مع التحول لإشارات الكلمات من TTS عند عدم دعم الجهاز). وضع البث الصوتي المباشر عبر Gemini Live WebSocket يتطلب خادم وسيط مخصصاً في بيئة الإنتاج.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }

    if (showRationale) {
        AlertDialog(
            onDismissRequest = { showRationale = false },
            title = { Text("إذن الميكروفون") },
            text = {
                Box {
                    Text("يحتاج تطبيق حصة خصوصي إلى إذن الميكروفون فقط أثناء ضغطك على زر التحدث لسماع سؤالك وتحريك الكرة الصوتية على شدة الصوت الحقيقية. لا يتم تسجيل أي صوت في الخلفية مطلقاً.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showRationale = false
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text("السماح") }
            },
            dismissButton = {
                TextButton(onClick = { showRationale = false }) { Text("إلغاء") }
            }
        )
    }
}
