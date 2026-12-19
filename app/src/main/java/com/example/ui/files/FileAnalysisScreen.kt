package com.example.ui.files

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.FileParser
import com.example.core.ParsedAttachment
import com.example.core.SpeechManager
import com.example.data.FirestoreRepository
import com.example.data.GeminiTutorRepository
import com.example.data.UploadedFileMeta
import com.example.data.UserProfile
import com.example.ui.components.HessaTopBar
import com.example.ui.components.StatusBanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

@Composable
fun FileAnalysisScreen(
    uid: String,
    profile: UserProfile,
    repo: FirestoreRepository,
    geminiRepo: GeminiTutorRepository,
    speechManager: SpeechManager,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val history by repo.observeUploadedFiles(uid).collectAsState(initial = emptyList())

    var selectedFile by remember { mutableStateOf<ParsedAttachment?>(null) }
    var selectedTask by remember { mutableStateOf("تلخيص الملف وتوضيح أهم النقاط") }
    var analysisResult by remember { mutableStateOf("") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    val tasks = listOf(
        "تلخيص الملف وتوضيح أهم النقاط",
        "شرح الأجزاء الصعبة بأسلوب مبسط",
        "حل المسائل والأسئلة الموجودة",
        "استخراج أسئلة تدريبية وإجاباتها"
    )

    val docPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            FileParser.parseFromUri(context, uri)
                .onSuccess {
                    selectedFile = it
                    analysisResult = ""
                    errorMsg = ""
                }
                .onFailure { errorMsg = it.localizedMessage ?: "ملف غير صالح." }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            FileParser.parseFromUri(context, uri)
                .onSuccess {
                    selectedFile = it
                    analysisResult = ""
                    errorMsg = ""
                }
                .onFailure { errorMsg = it.localizedMessage ?: "صورة غير صالحة." }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
            selectedFile = ParsedAttachment(
                fileName = "صورة_الكاميرا_${System.currentTimeMillis()}.jpg",
                mimeType = "image/jpeg",
                sizeBytes = stream.size().toLong(),
                bitmap = bitmap
            )
            analysisResult = ""
            errorMsg = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HessaTopBar(
            title = "تحليل الملفات والواجبات",
            subtitle = "PDF • DOCX • TXT • JPG • PNG",
            onBack = onBack
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StatusBanner(message = errorMsg, isError = true, onDismiss = { errorMsg = "" })
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "اختر ملف أو صورة سؤال (الحد الأقصى 15 م.ب)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    docPicker.launch(
                                        arrayOf(
                                            "application/pdf",
                                            "text/plain",
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("files_pick_doc_button")
                            ) {
                                Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("ملف")
                            }
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("files_pick_image_button")
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("صورة")
                            }
                            OutlinedButton(
                                onClick = { cameraLauncher.launch(null) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("files_camera_button")
                            ) {
                                Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("كاميرا")
                            }
                        }

                        if (selectedFile != null) {
                            val f = selectedFile!!
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (f.bitmap != null) {
                                        Image(
                                            bitmap = f.bitmap.asImageBitmap(),
                                            contentDescription = f.fileName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    } else {
                                        Icon(
                                            Icons.Outlined.Description,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = f.fileName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${FileParser.formatSize(f.sizeBytes)} • جاهز للتحليل الآمن",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "ماذا تريد أن يفعل المدرس الذكي؟",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tasks.forEach { t ->
                                FilterChip(
                                    selected = selectedTask == t,
                                    onClick = { selectedTask = t },
                                    label = { Text(t) }
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val f = selectedFile ?: return@Button
                                isAnalyzing = true
                                analysisResult = ""
                                errorMsg = ""
                                scope.launch {
                                    try {
                                        val result = geminiRepo.analyzeAttachment(
                                            grade = profile.grade,
                                            attachment = f,
                                            taskPrompt = selectedTask,
                                            onChunk = { partial -> analysisResult = partial }
                                        )
                                        if (result.isNotBlank()) {
                                            repo.saveUploadedFileMeta(
                                                fileName = f.fileName,
                                                mimeType = f.mimeType,
                                                sizeBytes = f.sizeBytes,
                                                analysisTask = selectedTask,
                                                summaryPreview = result.take(1500),
                                                status = "processed"
                                            )
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        errorMsg = e.localizedMessage ?: "فشل تحليل الملف."
                                        repo.saveUploadedFileMeta(
                                            fileName = f.fileName,
                                            mimeType = f.mimeType,
                                            sizeBytes = f.sizeBytes,
                                            analysisTask = selectedTask,
                                            summaryPreview = errorMsg,
                                            status = "failed"
                                        )
                                    } finally {
                                        isAnalyzing = false
                                    }
                                }
                            },
                            enabled = selectedFile != null && !isAnalyzing,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("files_analyze_button")
                        ) {
                            if (isAnalyzing) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("جاري التحليل...")
                            } else {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("ابدأ التحليل بالذكاء الاصطناعي")
                            }
                        }

                        Text(
                            text = "خصوصية ملفاتك: تتم معالجة محتوى الملف داخل الذاكرة الآمنة وإرساله للتحليل فقط دون تخزينه علناً. مزامنة الملفات الأصلية بين الأجهزة تتطلب تفعيل Firebase Storage في لوحة Firebase.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (analysisResult.isNotBlank()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "نتيجة التحليل",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = {
                                        speechManager.speak(
                                            analysisResult,
                                            "file_analysis",
                                            profile.voicePreference,
                                            profile.speechRate.toFloat()
                                        )
                                    }
                                ) {
                                    Icon(Icons.Outlined.VolumeUp, contentDescription = "قراءة التحليل")
                                }
                            }
                            SelectionContainer {
                                Text(text = analysisResult, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }

            if (history.isNotEmpty()) {
                item {
                    Text(
                        text = "سجل الملفات المحللة",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(history, key = { it.id }) { item: UploadedFileMeta ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = item.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${FileParser.formatSize(item.sizeBytes)} • ${item.analysisTask} • ${if (item.status == "processed") "تم التحليل" else "فشل"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            if (item.summaryPreview.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = item.summaryPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
