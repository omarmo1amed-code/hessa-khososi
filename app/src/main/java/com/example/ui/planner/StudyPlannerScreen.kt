package com.example.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.EgyptianCurriculum
import com.example.data.FirestoreRepository
import com.example.data.GeminiTutorRepository
import com.example.data.UserProfile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.HessaTopBar
import com.example.ui.components.StatusBanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun StudyPlannerScreen(
    uid: String,
    profile: UserProfile,
    repo: FirestoreRepository,
    geminiRepo: GeminiTutorRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val tasks by repo.observeStudyTasks(uid).collectAsState(initial = emptyList())
    val attempts by repo.observeQuizAttempts(uid).collectAsState(initial = emptyList())

    var showAddDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newSubject by remember { mutableStateOf(EgyptianCurriculum.subjectsForGrade(profile.grade).firstOrNull() ?: "عام") }
    var newDue by remember { mutableStateOf("اليوم") }
    var newPriority by remember { mutableStateOf("medium") }
    var isGeneratingPlan by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    val weakTopicsSummary = remember(attempts) {
        attempts.mapNotNull { it.weakTopics.takeIf(String::isNotBlank) }.take(4).joinToString("، ")
    }
    val completedCount = tasks.count { it.completed }

    Scaffold(
        topBar = {
            HessaTopBar(
                title = "خطة المذاكرة والمتابعة",
                subtitle = "تم إنجاز $completedCount من ${tasks.size} مهام",
                onBack = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("planner_add_task_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "إضافة مهمة")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { StatusBanner(message = errorMsg, isError = true, onDismiss = { errorMsg = "" }) }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "ولّد جدول مذاكرة ذكي لصفك",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (weakTopicsSummary.isNotBlank()) {
                            Text(
                                text = "سيتم التركيز على نقاطك الضعيفة: $weakTopicsSummary",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                isGeneratingPlan = true
                                errorMsg = ""
                                scope.launch {
                                    try {
                                        val suggested = geminiRepo.generateStudyPlan(
                                            grade = profile.grade,
                                            subjects = EgyptianCurriculum.subjectsForGrade(profile.grade).take(5),
                                            weakTopics = weakTopicsSummary
                                        )
                                        suggested.forEach { t ->
                                            repo.addStudyTask(t.title, t.subject, t.dueDateLabel, t.priority, t.notes)
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        errorMsg = e.localizedMessage ?: "تعذر إنشاء خطة المذاكرة."
                                    } finally {
                                        isGeneratingPlan = false
                                    }
                                }
                            },
                            enabled = !isGeneratingPlan
                        ) {
                            if (isGeneratingPlan) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("جاري إنشاء الجدول...")
                            } else {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("اقترح جدول مذاكرة تلقائي")
                            }
                        }
                    }
                }
            }

            if (tasks.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Outlined.CalendarMonth,
                        title = "جدول مذاكرتك فاضي",
                        message = "أضف هدفاً يومياً أو اطلب من المدرس الذكي اقتراح جدول مذاكرة مناسب لصفك."
                    )
                }
            } else {
                items(tasks, key = { it.id }) { task ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = task.completed,
                                onCheckedChange = { checked ->
                                    scope.launch { repo.toggleStudyTask(task.id, checked) }
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${task.subject} • ${task.dueDateLabel.ifBlank { "اليوم" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                if (task.notes.isNotBlank()) {
                                    Text(
                                        text = task.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = { scope.launch { repo.deleteStudyTask(task.id) } }
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "حذف المهمة",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("مهمة مذاكرة جديدة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("عنوان المهمة") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newSubject,
                        onValueChange = { newSubject = it },
                        label = { Text("المادة") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newDue,
                        onValueChange = { newDue = it },
                        label = { Text("الوقت المقترح") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("low" to "عادي", "medium" to "متوسط", "high" to "مهم").forEach { (k, label) ->
                            FilterChip(
                                selected = newPriority == k,
                                onClick = { newPriority = k },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (newTitle.isNotBlank()) {
                        scope.launch {
                            repo.addStudyTask(newTitle, newSubject, newDue, newPriority, "")
                        }
                        newTitle = ""
                        showAddDialog = false
                    }
                }) { Text("إضافة") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("إلغاء") }
            }
        )
    }
}
