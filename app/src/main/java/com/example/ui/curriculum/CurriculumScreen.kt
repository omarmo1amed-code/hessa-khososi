package com.example.ui.curriculum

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CurriculumSource
import com.example.data.EgyptianCurriculum
import com.example.data.UserProfile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.HessaTopBar

@Composable
fun CurriculumScreen(
    profile: UserProfile,
    sources: List<CurriculumSource>,
    onExplainLesson: (subject: String, prompt: String) -> Unit,
    onQuizLesson: (subject: String, lesson: String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    var selectedGrade by remember(profile.grade) { mutableIntStateOf(profile.grade) }
    val subjects = remember(selectedGrade) { EgyptianCurriculum.subjectsForGrade(selectedGrade) }
    var selectedSubject by remember(selectedGrade) { mutableStateOf(subjects.firstOrNull() ?: "اللغة العربية") }

    val filteredSources = remember(sources, selectedGrade, selectedSubject) {
        sources.filter { it.grade == selectedGrade && it.subject == selectedSubject }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HessaTopBar(
            title = "شرح المناهج المصرية",
            subtitle = EgyptianCurriculum.gradeLabel(selectedGrade),
            onBack = onBack
        )

        // Grade chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            (1..6).forEach { g ->
                FilterChip(
                    selected = selectedGrade == g,
                    onClick = {
                        selectedGrade = g
                        selectedSubject = EgyptianCurriculum.subjectsForGrade(g).firstOrNull() ?: "اللغة العربية"
                    },
                    label = { Text(EgyptianCurriculum.gradeLabel(g)) }
                )
            }
        }

        // Subject chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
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

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Honest RAG status card + instant general tutor launch
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "اسأل عن أي درس في $selectedSubject",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (filteredSources.isEmpty()) {
                                "لم يتم رفع مراجع رسمية مخصصة لهذا الصف والمادة من لوحة الإدارة بعد. يمكنك بدء الشرح العام بالمدرس الذكي، وسينبهك عندما تكون المعلومة عامة وليست من مرجع مرفوع."
                            } else {
                                "يتوفر ${filteredSources.size} مرجع/درس موثق في مكتبة RAG لدعم إجابات المدرس الذكي بدقة."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    onExplainLesson(
                                        selectedSubject,
                                        "اشرح لي أهم وحدات ودروس مادة $selectedSubject لصف ${EgyptianCurriculum.gradeLabel(selectedGrade)} بطريقة مبسطة."
                                    )
                                }
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                                Spacer(modifier = Modifier.padding(horizontal = 3.dp))
                                Text("اشرح المادة")
                            }
                            OutlinedButton(
                                onClick = {
                                    onQuizLesson(selectedSubject, "مراجعة عامة في $selectedSubject")
                                }
                            ) {
                                Icon(Icons.Outlined.Quiz, contentDescription = null)
                                Spacer(modifier = Modifier.padding(horizontal = 3.dp))
                                Text("اختبار سريع")
                            }
                        }
                    }
                }
            }

            if (filteredSources.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Outlined.MenuBook,
                        title = "مكتبة المراجع قيد التحديث",
                        message = "يمكن للمؤسس أو المشرف إضافة الكتب والمذكرات المعتمدة لـ $selectedSubject من لوحة الإدارة دون تحديث التطبيق."
                    )
                }
            } else {
                items(filteredSources, key = { it.id }) { src ->
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = src.unitTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = src.academicYear,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = src.lessonTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "المرجع: ${src.referenceName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = src.contentSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 4
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        onExplainLesson(
                                            src.subject,
                                            "اشرح لي درس «${src.lessonTitle}» من وحدة «${src.unitTitle}» بالاعتماد على المرجع المعتمد."
                                        )
                                    }
                                ) {
                                    Text("اشرح الدرس")
                                }
                                OutlinedButton(
                                    onClick = { onQuizLesson(src.subject, src.lessonTitle) }
                                ) {
                                    Text("اختبرني فيه")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
