package com.example.ui.quiz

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CurriculumSource
import com.example.data.EgyptianCurriculum
import com.example.data.FirestoreRepository
import com.example.data.GeminiTutorRepository
import com.example.data.GeneratedQuiz
import com.example.data.QuizAttempt
import com.example.data.UserProfile
import com.example.ui.components.HessaTopBar
import com.example.ui.components.StatusBanner
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun QuizScreen(
    uid: String,
    profile: UserProfile,
    initialSubject: String,
    initialLesson: String,
    curriculumSources: List<CurriculumSource>,
    repo: FirestoreRepository,
    geminiRepo: GeminiTutorRepository,
    onReviewWeakTopic: (subject: String, prompt: String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val attempts by repo.observeQuizAttempts(uid).collectAsState(initial = emptyList())
    val subjects = remember(profile.grade) { EgyptianCurriculum.subjectsForGrade(profile.grade) }

    var selectedSubject by remember(initialSubject) {
        mutableStateOf(if (initialSubject.isNotBlank()) initialSubject else subjects.firstOrNull() ?: "اللغة العربية")
    }
    var lessonTitle by remember(initialLesson) { mutableStateOf(initialLesson) }
    var questionCount by remember { mutableIntStateOf(5) }
    var difficulty by remember { mutableStateOf("medium") }
    var isGenerating by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    var activeQuiz by remember { mutableStateOf<GeneratedQuiz?>(null) }
    val answers = remember { mutableStateMapOf<Int, String>() }
    var isSubmitted by remember { mutableStateOf(false) }
    var scorePct by remember { mutableIntStateOf(0) }
    var correctTotal by remember { mutableIntStateOf(0) }
    var weakList by remember { mutableStateOf("") }
    var strongList by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HessaTopBar(
            title = "الاختبارات والتدريبات",
            subtitle = EgyptianCurriculum.gradeLabel(profile.grade),
            onBack = onBack
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { StatusBanner(message = errorMsg, isError = true, onDismiss = { errorMsg = "" }) }

            if (activeQuiz == null) {
                // Quiz Builder Card
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "أنشئ اختبارك الذكي",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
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
                            OutlinedTextField(
                                value = lessonTitle,
                                onValueChange = { lessonTitle = it },
                                label = { Text("اسم الدرس أو الوحدة") },
                                placeholder = { Text("مثال: المعادلات التربيعية أو قانون أوم") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quiz_lesson_input")
                            )
                            Text("عدد الأسئلة", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(3, 5, 8).forEach { count ->
                                    FilterChip(
                                        selected = questionCount == count,
                                        onClick = { questionCount = count },
                                        label = { Text("$count أسئلة") }
                                    )
                                }
                            }
                            Text("مستوى الصعوبة", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("easy" to "سهل", "medium" to "متوسط", "hard" to "صعب").forEach { (key, label) ->
                                    FilterChip(
                                        selected = difficulty == key,
                                        onClick = { difficulty = key },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    val topic = lessonTitle.trim().ifBlank { "مراجعة عامة في $selectedSubject" }
                                    isGenerating = true
                                    errorMsg = ""
                                    val rag = curriculumSources
                                        .firstOrNull { it.grade == profile.grade && it.subject == selectedSubject }
                                        ?.contentSummary
                                    scope.launch {
                                        try {
                                            val quiz = geminiRepo.generateQuiz(
                                                grade = profile.grade,
                                                subject = selectedSubject,
                                                lessonTitle = topic,
                                                questionCount = questionCount,
                                                difficulty = difficulty,
                                                ragContext = rag
                                            )
                                            answers.clear()
                                            isSubmitted = false
                                            activeQuiz = quiz
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            errorMsg = e.localizedMessage ?: "تعذر إنشاء الاختبار حالياً."
                                        } finally {
                                            isGenerating = false
                                        }
                                    }
                                },
                                enabled = !isGenerating,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("quiz_generate_button")
                            ) {
                                if (isGenerating) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("جاري إعداد الأسئلة...")
                                } else {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("ابدأ الاختبار")
                                }
                            }
                        }
                    }
                }

                // Attempt History
                if (attempts.isNotEmpty()) {
                    item {
                        Text(
                            text = "سجل اختباراتك وتقدمك",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(attempts, key = { it.id }) { a ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(a.lessonTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${a.percentage}%",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (a.percentage >= 70) SuccessGreen else MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "${a.subject} • ${a.correctAnswers}/${a.totalQuestions} صحيح",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (a.weakTopics.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "يحتاج مراجعة: ${a.weakTopics}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            onReviewWeakTopic(a.subject, "عايز أراجع نقطة «${a.weakTopics}» اللي غلطت فيها في اختبار ${a.lessonTitle}.")
                                        },
                                        modifier = Modifier.padding(top = 6.dp)
                                    ) {
                                        Text("راجع مع المدرس")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val quiz = activeQuiz!!
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(quiz.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            if (isSubmitted) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "نتيجتك: $correctTotal من ${quiz.questions.size} ($scorePct%)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (scorePct >= 70) SuccessGreen else MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                                if (weakList.isNotBlank()) {
                                    Text("نقاط تحتاج مراجعة: $weakList", style = MaterialTheme.typography.bodySmall)
                                }
                                if (strongList.isNotBlank()) {
                                    Text("نقاط قوتك: $strongList", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                items(quiz.questions.size) { idx ->
                    val q = quiz.questions[idx]
                    val userAns = answers[idx].orEmpty()
                    val isRight = userAns.trim().equals(q.correctAnswer.trim(), ignoreCase = true) ||
                        (q.type == "essay" && userAns.trim().length >= 4 &&
                            q.correctAnswer.split(" ").any { word -> word.length > 3 && userAns.contains(word) })

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${idx + 1}. ${q.question}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (q.options.isNotEmpty()) {
                                q.options.forEach { opt ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        RadioButton(
                                            selected = userAns == opt,
                                            onClick = { if (!isSubmitted) answers[idx] = opt }
                                        )
                                        Text(opt, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = userAns,
                                    onValueChange = { if (!isSubmitted) answers[idx] = it },
                                    label = { Text("اكتب إجابتك هنا") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            if (isSubmitted) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isRight) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel,
                                        contentDescription = null,
                                        tint = if (isRight) SuccessGreen else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "الإجابة الصحيحة: ${q.correctAnswer}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isRight) SuccessGreen else MaterialTheme.colorScheme.error
                                    )
                                }
                                Text(
                                    text = "الشرح: ${q.explanation}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!isSubmitted) {
                            Button(
                                onClick = {
                                    var correct = 0
                                    val weak = mutableSetOf<String>()
                                    val strong = mutableSetOf<String>()
                                    quiz.questions.forEachIndexed { idx, q ->
                                        val userAns = answers[idx].orEmpty()
                                        val ok = userAns.trim().equals(q.correctAnswer.trim(), ignoreCase = true) ||
                                            (q.type == "essay" && userAns.trim().length >= 4 &&
                                                q.correctAnswer.split(" ").any { w -> w.length > 3 && userAns.contains(w) })
                                        if (ok) {
                                            correct++
                                            strong.add(q.topicTag)
                                        } else {
                                            weak.add(q.topicTag)
                                        }
                                    }
                                    correctTotal = correct
                                    scorePct = ((correct * 100f) / quiz.questions.size.coerceAtLeast(1)).toInt()
                                    weakList = weak.joinToString("، ")
                                    strongList = strong.joinToString("، ")
                                    isSubmitted = true
                                    scope.launch {
                                        repo.saveQuizAttempt(
                                            QuizAttempt(
                                                subject = quiz.subject,
                                                lessonTitle = quiz.title,
                                                difficulty = difficulty,
                                                totalQuestions = quiz.questions.size,
                                                correctAnswers = correct,
                                                percentage = scorePct,
                                                weakTopics = weakList,
                                                strongTopics = strongList
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("تسليم وتصحيح الاختبار") }
                        } else {
                            Button(
                                onClick = { activeQuiz = null },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Quiz, contentDescription = null)
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("اختبار جديد")
                            }
                        }
                        OutlinedButton(onClick = { activeQuiz = null }) {
                            Text("إلغاء")
                        }
                    }
                }
            }
        }
    }
}
