package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val stage: String = "secondary",
    val grade: Int = 4,
    val governorate: String = "",
    val voicePreference: String = "male",
    val speechRate: Double = 1.0,
    val darkModePref: String = "system",
    val soundEffectsEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val minorFlag: Boolean = false,
    val guardianConsent: Boolean = false,
    val termsAccepted: Boolean = false,
    val role: String = "student",
    val planId: String = "free",
    val messagesUsed: Long = 0L,
    val voiceSecondsUsed: Long = 0L,
    val filesUploadedCount: Long = 0L,
    val storiesGeneratedCount: Long = 0L,
    val accountSuspended: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "محادثة جديدة",
    val subject: String = "عام",
    val grade: Int = 4,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val senderRole: String = "user",
    val content: String = "",
    val attachmentName: String = "",
    val attachmentType: String = "",
    val sourceTag: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuizAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "",
    val lessonTitle: String = "",
    val difficulty: String = "medium",
    val totalQuestions: Int = 0,
    val correctAnswers: Int = 0,
    val percentage: Int = 0,
    val weakTopics: String = "",
    val strongTopics: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val dueDateLabel: String = "",
    val priority: String = "medium",
    val completed: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoryRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val topic: String = "",
    val genre: String = "",
    val sceneSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UploadedFileMeta(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fileName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val analysisTask: String = "",
    val summaryPreview: String = "",
    val status: String = "processed",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CurriculumSource(
    @DocumentId val id: String = "",
    val stage: String = "secondary",
    val grade: Int = 4,
    val subject: String = "",
    val unitTitle: String = "",
    val lessonTitle: String = "",
    val academicYear: String = "2026-2027",
    val referenceName: String = "",
    val contentSummary: String = "",
    val keyPoints: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionPlan(
    @DocumentId val id: String = "",
    val titleAr: String = "الخطة المجانية",
    val priceEgp: Int = 0,
    val billingCycle: String = "free",
    val messageLimit: Int = 30,
    val voiceMinutesLimit: Int = 10,
    val filesLimit: Int = 5,
    val storiesLimit: Int = 5,
    val features: String = "",
    val active: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AnswerReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val messageExcerpt: String = "",
    val reason: String = "",
    val status: String = "open",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val action: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// AI-generated structured quiz models
data class GeneratedQuizQuestion(
    val type: String, // "mcq" | "true_false" | "essay"
    val question: String,
    val options: List<String>,
    val correctAnswer: String,
    val explanation: String,
    val topicTag: String
)

data class GeneratedQuiz(
    val title: String,
    val subject: String,
    val questions: List<GeneratedQuizQuestion>
)

// AI-generated structured interactive story models
data class StoryScene(
    val sceneTitle: String,
    val narration: String,
    val educationalFact: String,
    val imagePrompt: String,
    val soundCue: String
)

data class GeneratedStory(
    val title: String,
    val topic: String,
    val scenes: List<StoryScene>
)

data class SuggestedTask(
    val title: String,
    val subject: String,
    val dueDateLabel: String,
    val priority: String,
    val notes: String
)

// Static Egyptian Curriculum Metadata
object EgyptianCurriculum {
    const val FOUNDER_NAME = "عمر محمد"
    const val FOUNDER_EMAIL = "omar.0.mo1amed@gmail.com"

    val governorates = listOf(
        "القاهرة", "الجيزة", "الإسكندرية", "الدقهلية", "الشرقية",
        "القليوبية", "المنوفية", "الغربية", "البحيرة", "كفر الشيخ",
        "دمياط", "بورسعيد", "الإسماعيلية", "السويس", "الفيوم",
        "بني سويف", "المنيا", "أسيوط", "سوهاج", "قنا",
        "الأقصر", "أسوان", "البحر الأحمر", "مطروح", "شمال سيناء", "جنوب سيناء", "الوادي الجديد"
    )

    val gradeLabels = mapOf(
        1 to "الأول الإعدادي",
        2 to "الثاني الإعدادي",
        3 to "الثالث الإعدادي",
        4 to "الأول الثانوي",
        5 to "الثاني الثانوي",
        6 to "الثالث الثانوي"
    )

    fun stageForGrade(grade: Int): String = if (grade <= 3) "prep" else "secondary"

    fun stageLabel(stage: String): String =
        if (stage == "prep") "المرحلة الإعدادية" else "المرحلة الثانوية"

    fun gradeLabel(grade: Int): String = gradeLabels[grade] ?: "الأول الثانوي"

    fun subjectsForGrade(grade: Int): List<String> = if (grade <= 3) {
        listOf(
            "اللغة العربية", "اللغة الإنجليزية", "الرياضيات", "العلوم", "الدراسات الاجتماعية"
        )
    } else {
        listOf(
            "اللغة العربية", "اللغة الإنجليزية", "الرياضيات",
            "الفيزياء", "الكيمياء", "الأحياء",
            "التاريخ", "الجغرافيا", "الفلسفة والمنطق"
        )
    }

    val defaultPlansFallback = listOf(
        SubscriptionPlan(
            id = "free",
            titleAr = "الخطة المجانية",
            priceEgp = 0,
            billingCycle = "free",
            messageLimit = 30,
            voiceMinutesLimit = 10,
            filesLimit = 5,
            storiesLimit = 5,
            features = "المدرس الذكي باللهجة المصرية • محادثة صوتية محدودة • حفظ المحادثات • اختبارات تدريبية",
            active = true
        ),
        SubscriptionPlan(
            id = "monthly",
            titleAr = "الخطة الشهرية",
            priceEgp = 99,
            billingCycle = "monthly",
            messageLimit = 500,
            voiceMinutesLimit = 120,
            filesLimit = 40,
            storiesLimit = 30,
            features = "أولوية في سرعة الرد • تحليل ملفات وصور أكبر • قصص تعليمية تفاعلية • خطة مذاكرة ذكية",
            active = true
        ),
        SubscriptionPlan(
            id = "yearly",
            titleAr = "الخطة السنوية",
            priceEgp = 890,
            billingCycle = "yearly",
            messageLimit = 7000,
            voiceMinutesLimit = 1500,
            filesLimit = 500,
            storiesLimit = 400,
            features = "توفير 25% سنوياً • دعم كافة المناهج الإعدادية والثانوية • تقارير تقدم تفصيلية",
            active = true
        )
    )
}
