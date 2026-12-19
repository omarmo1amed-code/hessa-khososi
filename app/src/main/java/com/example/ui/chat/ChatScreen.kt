package com.example.ui.chat

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.FileParser
import com.example.core.ParsedAttachment
import com.example.core.SpeechManager
import com.example.core.TtsState
import com.example.data.ChatMessage
import com.example.data.CurriculumSource
import com.example.data.EgyptianCurriculum
import com.example.data.FirestoreRepository
import com.example.data.GeminiTutorRepository
import com.example.data.UserProfile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.HessaTopBar
import com.example.ui.components.StatusBanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    uid: String,
    profile: UserProfile,
    initialConversationId: String?,
    initialSubject: String,
    initialPrompt: String,
    curriculumSources: List<CurriculumSource>,
    repo: FirestoreRepository,
    geminiRepo: GeminiTutorRepository,
    speechManager: SpeechManager,
    onOpenHistory: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var activeConvId by remember(initialConversationId) { mutableStateOf(initialConversationId) }
    var selectedSubject by remember(initialSubject) {
        mutableStateOf(
            if (initialSubject.isNotBlank()) initialSubject
            else EgyptianCurriculum.subjectsForGrade(profile.grade).firstOrNull() ?: "عام"
        )
    }
    var inputText by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var pendingAttachment by remember { mutableStateOf<ParsedAttachment?>(null) }
    var streamingText by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    var generationJob by remember { mutableStateOf<Job?>(null) }
    var errorMsg by remember { mutableStateOf("") }
    var infoMsg by remember { mutableStateOf("") }
    var reportTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var reportReason by remember { mutableStateOf("") }

    val messagesFlow = remember(uid, activeConvId) {
        val cid = activeConvId
        if (cid.isNullOrBlank()) null else repo.observeMessages(uid, cid)
    }
    val messages by messagesFlow?.collectAsState(initial = emptyList())
        ?: remember { mutableStateOf(emptyList()) }

    val ttsState by speechManager.ttsState.collectAsState()
    val activeTtsId by speechManager.activeUtteranceId.collectAsState()

    // RAG matching from Firestore curriculum sources
    val matchingRagSources = remember(curriculumSources, profile.grade, selectedSubject) {
        curriculumSources.filter {
            it.grade == profile.grade && (selectedSubject == "عام" || it.subject == selectedSubject)
        }.take(2)
    }
    val ragContext = remember(matchingRagSources) {
        if (matchingRagSources.isEmpty()) null
        else matchingRagSources.joinToString("\n---\n") {
            "المرجع: ${it.referenceName} (${it.academicYear})\nالوحدة: ${it.unitTitle} — الدرس: ${it.lessonTitle}\nالملخص: ${it.contentSummary}\nالنقاط الأساسية: ${it.keyPoints}"
        }
    }
    val ragSourceLabel = remember(matchingRagSources) {
        matchingRagSources.firstOrNull()?.let { "${it.referenceName} — ${it.lessonTitle}" }.orEmpty()
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            FileParser.parseFromUri(context, uri)
                .onSuccess { pendingAttachment = it; errorMsg = "" }
                .onFailure { errorMsg = it.localizedMessage ?: "تعذر قراءة الصورة." }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            FileParser.parseFromUri(context, uri)
                .onSuccess { pendingAttachment = it; errorMsg = "" }
                .onFailure { errorMsg = it.localizedMessage ?: "تعذر قراءة الملف." }
        }
    }

    LaunchedEffect(messages.size, streamingText) {
        val total = messages.size + if (streamingText.isNotBlank()) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    fun sendMessage(overrideText: String? = null) {
        val textToSend = (overrideText ?: inputText).trim()
        val attach = pendingAttachment
        if (textToSend.isBlank() && attach == null) return
        if (isGenerating) return

        val finalPrompt = textToSend.ifBlank { "اشرح لي الملف المرفق وحل الأسئلة الموجودة فيه بالتفصيل." }
        inputText = ""
        pendingAttachment = null
        errorMsg = ""
        streamingText = ""
        isGenerating = true

        generationJob = scope.launch {
            try {
                var convId = activeConvId
                if (convId.isNullOrBlank()) {
                    val created = repo.createConversation(
                        title = finalPrompt.take(50),
                        subject = selectedSubject,
                        grade = profile.grade
                    )
                    convId = created.getOrThrow()
                    activeConvId = convId
                }

                val historySnapshot = messages.toList()
                repo.saveMessage(
                    convId = convId,
                    senderRole = "user",
                    content = finalPrompt,
                    attachmentName = attach?.fileName.orEmpty(),
                    attachmentType = attach?.mimeType.orEmpty()
                )

                val fullReply = geminiRepo.streamTutorReply(
                    grade = profile.grade,
                    subject = selectedSubject,
                    history = historySnapshot,
                    userMessage = finalPrompt,
                    attachment = attach,
                    ragContext = ragContext,
                    onChunk = { partial -> streamingText = partial }
                )

                if (fullReply.isNotBlank()) {
                    repo.saveMessage(
                        convId = convId,
                        senderRole = "model",
                        content = fullReply,
                        sourceTag = ragSourceLabel
                    )
                    repo.incrementUsage(messagesDelta = 1L, filesDelta = if (attach != null) 1L else 0L)
                } else {
                    errorMsg = "لم يرجع المدرس الذكي رداً. حاول صياغة سؤالك مرة أخرى."
                }
            } catch (e: TimeoutCancellationException) {
                errorMsg = "انتهت مهلة الاتصال بالمدرس الذكي. تأكد من الإنترنت وحاول مجدداً."
            } catch (e: CancellationException) {
                infoMsg = "تم إيقاف توليد الإجابة."
                throw e
            } catch (e: Exception) {
                errorMsg = e.localizedMessage ?: "حدث خطأ أثناء الاتصال بالمدرس الذكي."
            } finally {
                streamingText = ""
                isGenerating = false
            }
        }
    }

    val subjects = remember(profile.grade) {
        listOf("عام") + EgyptianCurriculum.subjectsForGrade(profile.grade)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HessaTopBar(
            title = "المدرس الذكي",
            subtitle = "${EgyptianCurriculum.gradeLabel(profile.grade)} • $selectedSubject",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("chat_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = "المحادثات السابقة"
                    )
                }
            }
        )

        // Subject selector bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            subjects.forEach { subj ->
                FilterChip(
                    selected = selectedSubject == subj,
                    onClick = { selectedSubject = subj },
                    label = { Text(subj) }
                )
            }
        }

        if (ragSourceLabel.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "مدعوم بالمرجع: $ragSourceLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        StatusBanner(message = errorMsg, isError = true, onDismiss = { errorMsg = "" })
        StatusBanner(message = infoMsg, isError = false, onDismiss = { infoMsg = "" })

        // Messages List
        Box(modifier = Modifier.weight(1f)) {
            if (messages.isEmpty() && !isGenerating) {
                EmptyStateView(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "إزيك يا ${profile.displayName.substringBefore(' ')}؟",
                    message = "اكتب سؤالك، أو ارفع صورة مسألة، أو اختار درس من المناهج وهشرحلك بالتفصيل."
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id.ifBlank { it.createdAt.toString() + it.content.hashCode() } }) { msg ->
                        ChatBubble(
                            message = msg,
                            isSpeaking = ttsState == TtsState.SPEAKING && activeTtsId == msg.id,
                            onToggleSpeak = {
                                if (ttsState == TtsState.SPEAKING && activeTtsId == msg.id) {
                                    speechManager.stop()
                                } else {
                                    speechManager.speak(
                                        rawText = msg.content,
                                        itemId = msg.id.ifBlank { "msg" },
                                        voicePref = profile.voicePreference,
                                        speed = profile.speechRate.toFloat()
                                    )
                                }
                            },
                            onCopy = {
                                clipboard.setText(AnnotatedString(msg.content))
                                infoMsg = "تم نسخ الرد."
                            },
                            onShare = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, msg.content)
                                }
                                context.startActivity(Intent.createChooser(intent, "مشاركة الشرح"))
                            },
                            onRegenerate = if (msg.senderRole == "model") {
                                {
                                    val lastUser = messages.lastOrNull { it.senderRole == "user" }
                                    if (lastUser != null) sendMessage(lastUser.content)
                                }
                            } else null,
                            onReport = if (msg.senderRole == "model") {
                                { reportTarget = msg; reportReason = "" }
                            } else null
                        )
                    }

                    if (isGenerating) {
                        item(key = "streaming_indicator") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth(0.92f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Text(
                                            text = if (streamingText.isBlank()) "المدرس بيفكر في الشرح..." else "بيكتبلك الرد...",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (streamingText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = streamingText,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Attachment chip
        if (pendingAttachment != null) {
            val att = pendingAttachment!!
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${att.fileName} (${FileParser.formatSize(att.sizeBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1
                    )
                    IconButton(onClick = { pendingAttachment = null }) {
                        Icon(Icons.Outlined.Close, contentDescription = "إزالة الملف", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Composer
        Surface(
            tonalElevation = 3.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("chat_attach_image_button")
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = "إرفاق صورة سؤال")
                }
                IconButton(
                    onClick = {
                        filePicker.launch(
                            arrayOf(
                                "application/pdf",
                                "text/plain",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                            )
                        )
                    },
                    modifier = Modifier.testTag("chat_attach_file_button")
                ) {
                    Icon(Icons.Outlined.AttachFile, contentDescription = "إرفاق ملف")
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("اكتب سؤالك هنا...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (isGenerating) {
                    IconButton(
                        onClick = { generationJob?.cancel() },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                            .testTag("chat_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Stop,
                            contentDescription = "إيقاف التوليد",
                            tint = MaterialTheme.colorScheme.onError
                        )
                    }
                } else {
                    IconButton(
                        onClick = { sendMessage() },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "إرسال",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }

    if (reportTarget != null) {
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            title = { Text("الإبلاغ عن إجابة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "وضح سبب الإبلاغ (معلومة خاطئة، شرح غير واضح، أو محتوى غير مناسب):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        label = { Text("سبب الإبلاغ") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = reportTarget ?: return@TextButton
                        val reason = reportReason.trim().ifBlank { "معلومة تحتاج مراجعة" }
                        scope.launch {
                            repo.submitReport(
                                conversationId = activeConvId.orEmpty(),
                                messageExcerpt = target.content.take(500),
                                reason = reason
                            ).onSuccess {
                                infoMsg = "تم إرسال البلاغ بنجاح للمراجعة."
                            }.onFailure {
                                errorMsg = "تعذر إرسال البلاغ."
                            }
                        }
                        reportTarget = null
                    }
                ) { Text("إرسال البلاغ") }
            },
            dismissButton = {
                TextButton(onClick = { reportTarget = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    isSpeaking: Boolean,
    onToggleSpeak: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRegenerate: (() -> Unit)?,
    onReport: (() -> Unit)?
) {
    val isUser = message.senderRole == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.Start else Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 6.dp else 20.dp,
                bottomEnd = if (isUser) 20.dp else 6.dp
            ),
            color = if (isUser) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surface,
            border = if (isUser) null else androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            ),
            tonalElevation = if (isUser) 0.dp else 1.dp,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (message.attachmentName.isNotBlank()) {
                    Text(
                        text = "📎 ${message.attachmentName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                SelectionContainer {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isUser) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
                if (message.sourceTag.isNotBlank() && !isUser) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "المصدر: ${message.sourceTag}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (!isUser) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onToggleSpeak) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Outlined.Pause else Icons.Outlined.VolumeUp,
                                contentDescription = if (isSpeaking) "إيقاف القراءة" else "قراءة بالصوت",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "نسخ",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onShare) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "مشاركة",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (onRegenerate != null) {
                            IconButton(onClick = onRegenerate) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "إعادة توليد",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (onReport != null) {
                            IconButton(onClick = onReport) {
                                Icon(
                                    imageVector = Icons.Outlined.Flag,
                                    contentDescription = "إبلاغ",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
