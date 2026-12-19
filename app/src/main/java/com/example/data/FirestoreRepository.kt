package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول أولاً للوصول إلى البيانات.")

    fun currentEmailVerifiedFounder(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(EgyptianCurriculum.FOUNDER_EMAIL, ignoreCase = true) &&
            user.isEmailVerified
    }

    // --- USER PROFILE ---
    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createUserProfile(
        displayName: String,
        stage: String,
        grade: Int,
        governorate: String,
        minorFlag: Boolean,
        guardianConsent: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val path = "users/$uid"
        return try {
            val cleanName = displayName.trim().take(80)
            require(cleanName.length >= 2) { "الاسم يجب أن يكون حرفين على الأقل." }
            val userDocRef = db.collection("users").document(uid)
            val existing = userDocRef.get().await()
            if (existing.exists()) {
                return Result.success(Unit)
            }
            val payload = hashMapOf<String, Any?>(
                "userId" to uid,
                "displayName" to cleanName,
                "email" to (auth.currentUser?.email.orEmpty().take(120)),
                "stage" to stage,
                "grade" to grade.coerceIn(1, 6),
                "governorate" to governorate.trim().take(50),
                "voicePreference" to "male",
                "speechRate" to 1.0,
                "darkModePref" to "system",
                "soundEffectsEnabled" to true,
                "notificationsEnabled" to true,
                "minorFlag" to minorFlag,
                "guardianConsent" to guardianConsent,
                "termsAccepted" to true,
                "role" to "student",
                "planId" to "free",
                "messagesUsed" to 0L,
                "voiceSecondsUsed" to 0L,
                "filesUploadedCount" to 0L,
                "storiesGeneratedCount" to 0L,
                "accountSuspended" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            userDocRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(fields: Map<String, Any>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val path = "users/$uid"
        return try {
            val payload = fields.toMutableMap()
            payload["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("users").document(uid).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementUsage(
        messagesDelta: Long = 0L,
        voiceSecondsDelta: Long = 0L,
        filesDelta: Long = 0L,
        storiesDelta: Long = 0L
    ): Result<Unit> {
        val updates = mutableMapOf<String, Any>()
        if (messagesDelta > 0) updates["messagesUsed"] = FieldValue.increment(messagesDelta)
        if (voiceSecondsDelta > 0) updates["voiceSecondsUsed"] = FieldValue.increment(voiceSecondsDelta)
        if (filesDelta > 0) updates["filesUploadedCount"] = FieldValue.increment(filesDelta)
        if (storiesDelta > 0) updates["storiesGeneratedCount"] = FieldValue.increment(storiesDelta)
        if (updates.isEmpty()) return Result.success(Unit)
        return updateUserProfile(updates)
    }

    suspend fun deleteAccountData(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val path = "users/$uid"
        return try {
            val userRef = db.collection("users").document(uid)
            val convs = userRef.collection("conversations").get().await()
            for (conv in convs.documents) {
                val msgs = conv.reference.collection("messages").get().await()
                for (m in msgs.documents) m.reference.delete().await()
                conv.reference.delete().await()
            }
            listOf("quizAttempts", "studyTasks", "stories", "uploadedFiles").forEach { col ->
                val docs = userRef.collection(col).get().await()
                for (d in docs.documents) d.reference.delete().await()
            }
            userRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- CONVERSATIONS & MESSAGES ---
    fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/conversations"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createConversation(title: String, subject: String, grade: Int): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val colRef = db.collection("users").document(uid).collection("conversations")
        val docRef = colRef.document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "محادثة جديدة" }.take(120),
                "subject" to subject.trim().ifBlank { "عام" }.take(60),
                "grade" to grade.coerceIn(1, 6),
                "lastMessagePreview" to "",
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun renameConversation(convId: String, newTitle: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val docRef = db.collection("users").document(uid).collection("conversations").document(convId)
        return try {
            docRef.update(
                mapOf(
                    "title" to newTitle.trim().take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(convId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val docRef = db.collection("users").document(uid).collection("conversations").document(convId)
        return try {
            val msgs = docRef.collection("messages").get().await()
            for (m in msgs.documents) m.reference.delete().await()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeMessages(uid: String, convId: String): Flow<List<ChatMessage>> = flow {
        if (uid.isBlank() || convId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/conversations/$convId/messages"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .document(convId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveMessage(
        convId: String,
        senderRole: String,
        content: String,
        attachmentName: String = "",
        attachmentType: String = "",
        sourceTag: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val convRef = db.collection("users").document(uid).collection("conversations").document(convId)
        val msgRef = convRef.collection("messages").document()
        return try {
            val trimmed = content.trim().take(29500)
            require(trimmed.isNotBlank()) { "الرسالة فارغة." }
            val payload = hashMapOf<String, Any>(
                "userId" to uid,
                "senderRole" to senderRole,
                "content" to trimmed,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (attachmentName.isNotBlank()) payload["attachmentName"] = attachmentName.take(160)
            if (attachmentType.isNotBlank()) payload["attachmentType"] = attachmentType.take(80)
            if (sourceTag.isNotBlank()) payload["sourceTag"] = sourceTag.take(200)
            msgRef.set(payload).await()
            convRef.update(
                mapOf(
                    "lastMessagePreview" to trimmed.replace("\n", " ").take(250),
                    "messageCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    // --- QUIZZES ---
    fun observeQuizAttempts(uid: String): Flow<List<QuizAttempt>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        val path = "users/$uid/quizAttempts"
        emitAll(
            db.collection("users").document(uid).collection("quizAttempts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(QuizAttempt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveQuizAttempt(attempt: QuizAttempt): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val docRef = db.collection("users").document(uid).collection("quizAttempts").document()
        return try {
            val payload = hashMapOf<String, Any>(
                "userId" to uid,
                "subject" to attempt.subject.take(60).ifBlank { "عام" },
                "lessonTitle" to attempt.lessonTitle.take(160).ifBlank { "اختبار سريع" },
                "difficulty" to attempt.difficulty,
                "totalQuestions" to attempt.totalQuestions.coerceIn(1, 50),
                "correctAnswers" to attempt.correctAnswers.coerceIn(0, attempt.totalQuestions.coerceIn(1, 50)),
                "percentage" to attempt.percentage.coerceIn(0, 100),
                "weakTopics" to attempt.weakTopics.take(500),
                "strongTopics" to attempt.strongTopics.take(500),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- STUDY TASKS ---
    fun observeStudyTasks(uid: String): Flow<List<StudyTask>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        val path = "users/$uid/studyTasks"
        emitAll(
            db.collection("users").document(uid).collection("studyTasks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(StudyTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun addStudyTask(
        title: String,
        subject: String,
        dueDateLabel: String,
        priority: String,
        notes: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val docRef = db.collection("users").document(uid).collection("studyTasks").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().take(160),
                "subject" to subject.trim().take(60).ifBlank { "عام" },
                "dueDateLabel" to dueDateLabel.trim().take(60),
                "priority" to priority,
                "completed" to false,
                "notes" to notes.trim().take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleStudyTask(taskId: String, completed: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val docRef = db.collection("users").document(uid).collection("studyTasks").document(taskId)
        return try {
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudyTask(taskId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val docRef = db.collection("users").document(uid).collection("studyTasks").document(taskId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- STORIES ---
    fun observeStories(uid: String): Flow<List<StoryRecord>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        val path = "users/$uid/stories"
        emitAll(
            db.collection("users").document(uid).collection("stories")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(StoryRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveStory(title: String, topic: String, genre: String, sceneSummary: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val docRef = db.collection("users").document(uid).collection("stories").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "title" to title.take(160),
                "topic" to topic.take(200),
                "genre" to genre.take(60),
                "sceneSummary" to sceneSummary.take(11500),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            incrementUsage(storiesDelta = 1L)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- UPLOADED FILE METADATA ---
    fun observeUploadedFiles(uid: String): Flow<List<UploadedFileMeta>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        val path = "users/$uid/uploadedFiles"
        emitAll(
            db.collection("users").document(uid).collection("uploadedFiles")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(UploadedFileMeta::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveUploadedFileMeta(
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        analysisTask: String,
        summaryPreview: String,
        status: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val docRef = db.collection("users").document(uid).collection("uploadedFiles").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "fileName" to fileName.take(180),
                "mimeType" to mimeType.take(120),
                "sizeBytes" to sizeBytes.coerceAtLeast(0L),
                "analysisTask" to analysisTask.take(200),
                "summaryPreview" to summaryPreview.take(1900),
                "status" to status,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            if (status == "processed") incrementUsage(filesDelta = 1L)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- CURRICULUM RAG SOURCES ---
    fun observeCurriculumSources(): Flow<List<CurriculumSource>> = flow {
        val uid = requireUserId()
        val path = "curriculum_sources"
        emitAll(
            db.collection(path)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(CurriculumSource::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveCurriculumSource(source: CurriculumSource): Result<Unit> {
        val uid = requireUserId()
        val docRef = if (source.id.isNotBlank()) {
            db.collection("curriculum_sources").document(source.id)
        } else {
            db.collection("curriculum_sources").document()
        }
        return try {
            val payload = hashMapOf<String, Any>(
                "stage" to source.stage,
                "grade" to source.grade.coerceIn(1, 6),
                "subject" to source.subject.trim().take(60),
                "unitTitle" to source.unitTitle.trim().take(120),
                "lessonTitle" to source.lessonTitle.trim().take(160),
                "academicYear" to source.academicYear.trim().take(20),
                "referenceName" to source.referenceName.trim().take(160),
                "contentSummary" to source.contentSummary.trim().take(7800),
                "keyPoints" to source.keyPoints.trim().take(1900),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (source.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            writeAuditLog(uid, "SAVE_CURRICULUM", docRef.id, "حفظ درس: ${source.lessonTitle}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCurriculumSource(sourceId: String): Result<Unit> {
        val uid = requireUserId()
        val docRef = db.collection("curriculum_sources").document(sourceId)
        return try {
            docRef.delete().await()
            writeAuditLog(uid, "DELETE_CURRICULUM", sourceId, "حذف مرجع منهج")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- PLANS ---
    fun observePlans(): Flow<List<SubscriptionPlan>> = flow {
        val uid = requireUserId()
        val path = "plans"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { it.toObjects(SubscriptionPlan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun savePlan(plan: SubscriptionPlan): Result<Unit> {
        val uid = requireUserId()
        val planId = plan.id.ifBlank { plan.billingCycle }
        val docRef = db.collection("plans").document(planId)
        return try {
            val payload = mapOf(
                "titleAr" to plan.titleAr.trim().take(80),
                "priceEgp" to plan.priceEgp.coerceIn(0, 50000),
                "billingCycle" to plan.billingCycle,
                "messageLimit" to plan.messageLimit.coerceIn(1, 100000),
                "voiceMinutesLimit" to plan.voiceMinutesLimit.coerceIn(0, 10000),
                "filesLimit" to plan.filesLimit.coerceIn(0, 5000),
                "storiesLimit" to plan.storiesLimit.coerceIn(0, 5000),
                "features" to plan.features.take(1500),
                "active" to plan.active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            writeAuditLog(uid, "SAVE_PLAN", planId, "تحديث خطة ${plan.titleAr}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    // --- REPORTS ---
    suspend fun submitReport(
        conversationId: String,
        messageExcerpt: String,
        reason: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجل الدخول"))
        val docRef = db.collection("reports").document()
        return try {
            val payload = hashMapOf<String, Any>(
                "userId" to uid,
                "conversationId" to conversationId.take(128),
                "messageExcerpt" to messageExcerpt.trim().take(580),
                "reason" to reason.trim().take(380),
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- ADMIN / FOUNDER ---
    fun observeAllUsersForAdmin(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("users")
                .snapshots()
                .map { it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, "users")
                    throw error
                }
        )
    }

    fun observeReportsForAdmin(): Flow<List<AnswerReport>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("reports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(AnswerReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, "reports")
                    throw error
                }
        )
    }

    fun observeAuditLogs(): Flow<List<AuditLog>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("audit_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { it.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsError ?: error, OperationType.LIST, "audit_logs")
                    throw error
                }
        )
    }

    suspend fun updateReportStatus(reportId: String, status: String): Result<Unit> {
        val uid = requireUserId()
        val docRef = db.collection("reports").document(reportId)
        return try {
            docRef.update(mapOf("status" to status)).await()
            writeAuditLog(uid, "UPDATE_REPORT", reportId, "تغيير حالة البلاغ إلى $status")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateUserStatus(targetUid: String, suspended: Boolean, planId: String): Result<Unit> {
        val uid = requireUserId()
        val docRef = db.collection("users").document(targetUid)
        return try {
            docRef.update(
                mapOf(
                    "accountSuspended" to suspended,
                    "planId" to planId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(uid, "UPDATE_USER", targetUid, "إيقاف=$suspended | خطة=$planId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    private suspend fun writeAuditLog(adminUid: String, action: String, targetId: String, details: String) {
        try {
            db.collection("audit_logs").document().set(
                mapOf(
                    "adminUid" to adminUid,
                    "action" to action.take(100),
                    "targetId" to targetId.take(128),
                    "details" to details.take(600),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "audit_logs")
        }
    }
}
