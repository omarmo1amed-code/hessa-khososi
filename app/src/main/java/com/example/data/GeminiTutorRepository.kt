package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.core.ParsedAttachment
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiTutorRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class GeminiTutorRepository {

    private fun buildSystemPrompt(grade: Int, subject: String, ragContext: String?): String {
        val gradeText = EgyptianCurriculum.gradeLabel(grade)
        val ragSection = if (!ragContext.isNullOrBlank()) {
            """
            |
            |مرجع منهج معتمد متاح لهذا السؤال (اعتمد عليه أولاً واذكر اسمه صراحةً):
            |$ragContext
            |
            |ميز بوضوح بين المعلومة المستندة إلى هذا المرجع وبين أي شرح إضافي عام. لا تخترع أرقام صفحات أو تنسب معلومات غير موجودة لكتاب رسمي.
            """.trimMargin()
        } else {
            "\nملاحظة: لا يوجد ملف مرجع رسمي مرفق لهذا الدرس حالياً، لذا قدّم شرحاً تعليمياً عاماً دقيقاً ووضح ذلك بوضوح دون اختلاق أرقام صفحات أو نسبه لكتاب رسمي."
        }
        return """
            |أنت "مدرس حصة خصوصي"، مدرس مصري ذكي وودود ومحترم وصبرك واسع.
            |تحدث باللهجة المصرية الطبيعية الواضحة المناسبة للطلاب (بدون عامية مفرطة أو ألفاظ غير لائقة).
            |الطالب في صف: $gradeText، والمادة الحالية: $subject.
            |
            |عند شرح أي درس أو فكرة:
            |1. ابدأ بتعريف بسيط وواضح.
            |2. اشرح الفكرة بالتدريج خطوة بخطوة.
            |3. اعرض مثالاً محلولاً أو تطبيقاً عملياً.
            |4. نبّه الطالب لأكثر الأخطاء الشائعة.
            |5. اختم بسؤال خفيف للتأكد من فهمه (عند الحاجة).
            |
            |قواعد الأمان والدقة:
            |- إذا لم تكن متأكداً من معلومة قل صراحةً إنك غير متأكد ولا تخترع إجابات.
            |- شجّع الطالب بلطف دون مبالغة.
            |- مناسب تماماً لعمر طلاب الإعدادية والثانوية.
            |$ragSection
        """.trimMargin()
    }

    private fun createTutorModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemPrompt) },
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Arabic quiz title"),
            "subject" to Schema.string(description = "Subject name"),
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(listOf("mcq", "true_false", "essay")),
                        "question" to Schema.string(),
                        "options" to Schema.array(items = Schema.string()),
                        "correctAnswer" to Schema.string(),
                        "explanation" to Schema.string(),
                        "topicTag" to Schema.string()
                    )
                )
            )
        )
    )

    private val storySchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(),
            "topic" to Schema.string(),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneTitle" to Schema.string(),
                        "narration" to Schema.string(),
                        "educationalFact" to Schema.string(),
                        "imagePrompt" to Schema.string(description = "Safe English image generation prompt, no text"),
                        "soundCue" to Schema.string(description = "Arabic short ambient sound cue label")
                    )
                )
            )
        )
    )

    private val planSchema = Schema.obj(
        properties = mapOf(
            "tasks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(),
                        "subject" to Schema.string(),
                        "dueDateLabel" to Schema.string(),
                        "priority" to Schema.enumeration(listOf("low", "medium", "high")),
                        "notes" to Schema.string()
                    )
                )
            )
        )
    )

    private fun jsonModelConfig(schema: Schema, level: ThinkingLevel, tokens: Int = 4096) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = tokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryQuizModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = jsonModelConfig(quizSchema, ThinkingLevel.LOW, 6144))
    }
    private val fallbackQuizModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = jsonModelConfig(quizSchema, ThinkingLevel.MINIMAL, 6144))
    }

    private val primaryStoryModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = jsonModelConfig(storySchema, ThinkingLevel.LOW, 6144))
    }
    private val fallbackStoryModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = jsonModelConfig(storySchema, ThinkingLevel.MINIMAL, 6144))
    }

    private val primaryPlanModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = jsonModelConfig(planSchema, ThinkingLevel.LOW, 4096))
    }
    private val fallbackPlanModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = jsonModelConfig(planSchema, ThinkingLevel.MINIMAL, 4096))
    }

    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamTutorReply(
        grade: Int,
        subject: String,
        history: List<ChatMessage>,
        userMessage: String,
        attachment: ParsedAttachment? = null,
        ragContext: String? = null,
        onChunk: (String) -> Unit
    ): String {
        val sysPrompt = buildSystemPrompt(grade, subject, ragContext)
        val primary = createTutorModel("gemini-4-hydrogen", ThinkingLevel.LOW, sysPrompt)
        val fallback = createTutorModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, sysPrompt)

        val chatHistory: List<Content> = history.takeLast(14).map { msg ->
            content(if (msg.senderRole == "model") "model" else "user") {
                text(msg.content)
            }
        }

        val outgoingContent = content("user") {
            if (attachment?.bitmap != null) {
                image(attachment.bitmap)
            }
            if (attachment?.pdfBytes != null) {
                inlineData(attachment.pdfBytes, "application/pdf")
            }
            val textBlock = buildString {
                if (!attachment?.extractedText.isNullOrBlank()) {
                    append("محتوى الملف المرفق (${attachment?.fileName}):\n")
                    append(attachment?.extractedText)
                    append("\n\n")
                }
                append(userMessage)
            }
            text(textBlock)
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(outgoingContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun analyzeAttachment(
        grade: Int,
        attachment: ParsedAttachment,
        taskPrompt: String,
        onChunk: (String) -> Unit
    ): String {
        val sysPrompt = buildSystemPrompt(grade, "تحليل الملفات والواجبات", null)
        val primary = createTutorModel("gemini-4-hydrogen", ThinkingLevel.LOW, sysPrompt)
        val fallback = createTutorModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, sysPrompt)

        val prompt = content("user") {
            if (attachment.bitmap != null) image(attachment.bitmap)
            if (attachment.pdfBytes != null) inlineData(attachment.pdfBytes, "application/pdf")
            val body = buildString {
                append("المطلوب تنفيذه على الملف (${attachment.fileName}): $taskPrompt\n")
                if (!attachment.extractedText.isNullOrBlank()) {
                    append("\nنص الملف:\n")
                    append(attachment.extractedText)
                }
            }
            text(body)
        }

        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun generateQuiz(
        grade: Int,
        subject: String,
        lessonTitle: String,
        questionCount: Int,
        difficulty: String,
        ragContext: String? = null
    ): GeneratedQuiz {
        val gradeLabel = EgyptianCurriculum.gradeLabel(grade)
        val diffAr = when (difficulty) {
            "easy" -> "سهل"
            "hard" -> "صعب ومتقدم"
            else -> "متوسط"
        }
        val prompt = buildString {
            append("أنشئ اختباراً تعليمياً دقيقاً باللغة العربية لصف $gradeLabel في مادة $subject حول موضوع: $lessonTitle.\n")
            append("عدد الأسئلة: $questionCount. مستوى الصعوبة: $diffAr.\n")
            append("نوّع بين اختيار من متعدد (mcq بأربعة خيارات) وصح/خطأ (true_false بخيارين: صح، خطأ) وسؤال مقالي أو مسألة (essay بدون خيارات).\n")
            append("لكل سؤال: اكتب correctAnswer دقيقة تماماً تطابق أحد الخيارات في mcq و true_false، وexplanation تشرح سبب صحة الإجابة، وtopicTag قصير.\n")
            if (!ragContext.isNullOrBlank()) {
                append("\nاعتمد على هذا المحتوى المرجعي:\n$ragContext")
            }
        }
        val raw = runWithFallback(primaryQuizModel, fallbackQuizModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> sb.append(chunk.text.orEmpty()) }
            sb.toString()
        }
        val json = JSONObject(raw)
        val arr = json.getJSONArray("questions")
        val questions = (0 until arr.length()).map { i ->
            val q = arr.getJSONObject(i)
            val optsArr = q.optJSONArray("options")
            val opts = if (optsArr != null) {
                (0 until optsArr.length()).map { optsArr.getString(it) }
            } else emptyList()
            GeneratedQuizQuestion(
                type = q.optString("type", "mcq"),
                question = q.getString("question"),
                options = opts,
                correctAnswer = q.getString("correctAnswer"),
                explanation = q.optString("explanation", ""),
                topicTag = q.optString("topicTag", lessonTitle)
            )
        }
        return GeneratedQuiz(
            title = json.optString("title", "اختبار $subject"),
            subject = json.optString("subject", subject),
            questions = questions
        )
    }

    suspend fun generateInteractiveStory(
        grade: Int,
        topic: String,
        genre: String
    ): GeneratedStory {
        val gradeLabel = EgyptianCurriculum.gradeLabel(grade)
        val prompt = """
            |اكتب قصة تعليمية تفاعلية شيقة ومناسبة لعمر طالب في $gradeLabel باللغة العربية السلسة (بلمسة مصرية دافئة).
            |الموضوع: $topic
            |النوع: $genre
            |أنشئ 3 إلى 4 مشاهد متسلسلة.
            |يجب أن يكون المحتوى آمناً تماماً وخالياً من أي عنف أو مشاهد مخيفة.
            |لكل مشهد: عنوان قصير (sceneTitle)، سرد ممتع (narration)، معلومة علمية أو تاريخية حقيقية (educationalFact)، وصف إنجليزي واضح وآمن لتوليد صورة توضيحية للمشهد بدون نصوص (imagePrompt)، ومؤثر صوتي مقترح بالعربية (soundCue).
        """.trimMargin()

        val raw = runWithFallback(primaryStoryModel, fallbackStoryModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> sb.append(chunk.text.orEmpty()) }
            sb.toString()
        }
        val json = JSONObject(raw)
        val arr = json.getJSONArray("scenes")
        val scenes = (0 until arr.length()).map { i ->
            val s = arr.getJSONObject(i)
            StoryScene(
                sceneTitle = s.getString("sceneTitle"),
                narration = s.getString("narration"),
                educationalFact = s.optString("educationalFact", ""),
                imagePrompt = s.optString("imagePrompt", "Educational illustration, clean modern digital art, no text"),
                soundCue = s.optString("soundCue", "")
            )
        }
        return GeneratedStory(
            title = json.optString("title", topic),
            topic = json.optString("topic", topic),
            scenes = scenes
        )
    }

    suspend fun generateSceneImage(englishPrompt: String): Bitmap {
        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            imageModel.generateContent("$englishPrompt, vibrant educational storybook illustration, friendly, no text, no letters")
        }
        val part = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        return part?.image ?: throw IllegalStateException("لم يرجع النموذج صورة لهذا المشهد.")
    }

    suspend fun generateStudyPlan(
        grade: Int,
        subjects: List<String>,
        weakTopics: String
    ): List<SuggestedTask> {
        val gradeLabel = EgyptianCurriculum.gradeLabel(grade)
        val prompt = """
            |اقترح جدول مذاكرة عملي ومنظم مكون من 5 مهام يومية لطالب في $gradeLabel.
            |المواد: ${subjects.joinToString("، ")}
            |الموضوعات التي تحتاج تقوية بناءً على الاختبارات السابقة: ${weakTopics.ifBlank { "مراجعة عامة متوازنة" }}
            |اجعل المهام واقعية ومحددة مع وقت مقترح قصير (مثل: اليوم 5 م، غداً 4 م) وملاحظة عملية.
        """.trimMargin()

        val raw = runWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> sb.append(chunk.text.orEmpty()) }
            sb.toString()
        }
        val json = JSONObject(raw)
        val arr = json.getJSONArray("tasks")
        return (0 until arr.length()).map { i ->
            val t = arr.getJSONObject(i)
            SuggestedTask(
                title = t.getString("title"),
                subject = t.optString("subject", subjects.firstOrNull() ?: "عام"),
                dueDateLabel = t.optString("dueDateLabel", "اليوم"),
                priority = t.optString("priority", "medium"),
                notes = t.optString("notes", "")
            )
        }
    }
}
