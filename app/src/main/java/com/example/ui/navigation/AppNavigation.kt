package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.core.SpeechManager
import com.example.data.EgyptianCurriculum
import com.example.data.FirestoreRepository
import com.example.data.GeminiTutorRepository
import com.example.data.PreferencesManager
import com.example.data.UserProfile
import com.example.ui.admin.AdminScreen
import com.example.ui.chat.ChatScreen
import com.example.ui.chat.HistoryScreen
import com.example.ui.curriculum.CurriculumScreen
import com.example.ui.files.FileAnalysisScreen
import com.example.ui.home.HomeScreen
import com.example.ui.planner.StudyPlannerScreen
import com.example.ui.quiz.QuizScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.stories.StoriesScreen
import com.example.ui.subscription.SubscriptionScreen
import com.example.ui.voice.VoiceTutorScreen

sealed class AppRoute {
    data object Home : AppRoute()
    data class Chat(
        val conversationId: String? = null,
        val subject: String = "عام",
        val prompt: String = ""
    ) : AppRoute()
    data object History : AppRoute()
    data object Voice : AppRoute()
    data object Curriculum : AppRoute()
    data object Files : AppRoute()
    data class Quizzes(val subject: String = "", val lesson: String = "") : AppRoute()
    data object Stories : AppRoute()
    data object Planner : AppRoute()
    data object Subscription : AppRoute()
    data object Settings : AppRoute()
    data object Admin : AppRoute()
}

@Composable
fun HessaAppScaffold(
    uid: String,
    profile: UserProfile,
    repo: FirestoreRepository,
    geminiRepo: GeminiTutorRepository,
    prefs: PreferencesManager,
    speechManager: SpeechManager
) {
    var currentRoute by remember { mutableStateOf<AppRoute>(AppRoute.Home) }
    val curriculumSources by remember(uid) { repo.observeCurriculumSources() }
        .collectAsState(initial = emptyList())
    val firestorePlans by remember(uid) { repo.observePlans() }
        .collectAsState(initial = emptyList())
    val conversations by remember(uid) { repo.observeConversations(uid) }
        .collectAsState(initial = emptyList())

    val plans = if (firestorePlans.isNotEmpty()) firestorePlans else EgyptianCurriculum.defaultPlansFallback
    val activePlan = plans.firstOrNull { it.id == profile.planId || it.billingCycle == profile.planId }
        ?: plans.first()
    val isAdmin = remember(uid, profile.role) {
        repo.currentEmailVerifiedFounder() || profile.role == "founder" || profile.role == "admin"
    }

    val isTopLevelTab = currentRoute is AppRoute.Home ||
        currentRoute is AppRoute.Chat ||
        currentRoute is AppRoute.Curriculum ||
        currentRoute is AppRoute.Quizzes ||
        currentRoute is AppRoute.Settings

    // Handle back navigation on secondary routes
    if (currentRoute !is AppRoute.Home) {
        BackHandler {
            currentRoute = AppRoute.Home
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (isTopLevelTab) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute is AppRoute.Home,
                        onClick = { currentRoute = AppRoute.Home },
                        icon = {
                            Icon(
                                if (currentRoute is AppRoute.Home) Icons.Filled.Home else Icons.Outlined.Home,
                                contentDescription = "الرئيسية"
                            )
                        },
                        label = { Text("الرئيسية") },
                        modifier = Modifier.testTag("nav_home")
                    )
                    NavigationBarItem(
                        selected = currentRoute is AppRoute.Chat,
                        onClick = { currentRoute = AppRoute.Chat() },
                        icon = {
                            Icon(
                                if (currentRoute is AppRoute.Chat) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                                contentDescription = "المدرس"
                            )
                        },
                        label = { Text("المدرس") },
                        modifier = Modifier.testTag("nav_chat")
                    )
                    NavigationBarItem(
                        selected = currentRoute is AppRoute.Curriculum,
                        onClick = { currentRoute = AppRoute.Curriculum },
                        icon = {
                            Icon(
                                if (currentRoute is AppRoute.Curriculum) Icons.Filled.MenuBook else Icons.Outlined.MenuBook,
                                contentDescription = "المناهج"
                            )
                        },
                        label = { Text("المناهج") },
                        modifier = Modifier.testTag("nav_curriculum")
                    )
                    NavigationBarItem(
                        selected = currentRoute is AppRoute.Quizzes,
                        onClick = { currentRoute = AppRoute.Quizzes() },
                        icon = {
                            Icon(
                                if (currentRoute is AppRoute.Quizzes) Icons.Filled.Quiz else Icons.Outlined.Quiz,
                                contentDescription = "الاختبارات"
                            )
                        },
                        label = { Text("اختبارات") },
                        modifier = Modifier.testTag("nav_quiz")
                    )
                    NavigationBarItem(
                        selected = currentRoute is AppRoute.Settings,
                        onClick = { currentRoute = AppRoute.Settings },
                        icon = {
                            Icon(
                                if (currentRoute is AppRoute.Settings) Icons.Filled.Settings else Icons.Outlined.Settings,
                                contentDescription = "الإعدادات"
                            )
                        },
                        label = { Text("حسابي") },
                        modifier = Modifier.testTag("nav_settings")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val route = currentRoute) {
                is AppRoute.Home -> HomeScreen(
                    profile = profile,
                    activePlan = activePlan,
                    isAdmin = isAdmin,
                    onStartChat = { subj, prompt ->
                        currentRoute = AppRoute.Chat(subject = subj, prompt = prompt)
                    },
                    onOpenVoice = { currentRoute = AppRoute.Voice },
                    onOpenCurriculum = { currentRoute = AppRoute.Curriculum },
                    onOpenFiles = { currentRoute = AppRoute.Files },
                    onOpenQuizzes = { currentRoute = AppRoute.Quizzes() },
                    onOpenStories = { currentRoute = AppRoute.Stories },
                    onOpenPlanner = { currentRoute = AppRoute.Planner },
                    onOpenHistory = { currentRoute = AppRoute.History },
                    onOpenSettings = { currentRoute = AppRoute.Settings },
                    onOpenSubscription = { currentRoute = AppRoute.Subscription },
                    onOpenAdmin = { if (isAdmin) currentRoute = AppRoute.Admin }
                )

                is AppRoute.Chat -> ChatScreen(
                    uid = uid,
                    profile = profile,
                    initialConversationId = route.conversationId,
                    initialSubject = route.subject,
                    initialPrompt = route.prompt,
                    curriculumSources = curriculumSources,
                    repo = repo,
                    geminiRepo = geminiRepo,
                    speechManager = speechManager,
                    onOpenHistory = { currentRoute = AppRoute.History },
                    onBack = if (route.conversationId != null) {
                        { currentRoute = AppRoute.History }
                    } else null
                )

                is AppRoute.History -> HistoryScreen(
                    conversations = conversations,
                    repo = repo,
                    onOpenConversation = { conv ->
                        currentRoute = AppRoute.Chat(
                            conversationId = conv.id,
                            subject = conv.subject
                        )
                    },
                    onNewChat = { currentRoute = AppRoute.Chat() },
                    onBack = { currentRoute = AppRoute.Home }
                )

                is AppRoute.Voice -> VoiceTutorScreen(
                    profile = profile,
                    repo = repo,
                    geminiRepo = geminiRepo,
                    speechManager = speechManager,
                    onBack = { currentRoute = AppRoute.Home }
                )

                is AppRoute.Curriculum -> CurriculumScreen(
                    profile = profile,
                    sources = curriculumSources,
                    onExplainLesson = { subj, prompt ->
                        currentRoute = AppRoute.Chat(subject = subj, prompt = prompt)
                    },
                    onQuizLesson = { subj, lesson ->
                        currentRoute = AppRoute.Quizzes(subject = subj, lesson = lesson)
                    }
                )

                is AppRoute.Files -> FileAnalysisScreen(
                    uid = uid,
                    profile = profile,
                    repo = repo,
                    geminiRepo = geminiRepo,
                    speechManager = speechManager,
                    onBack = { currentRoute = AppRoute.Home }
                )

                is AppRoute.Quizzes -> QuizScreen(
                    uid = uid,
                    profile = profile,
                    initialSubject = route.subject,
                    initialLesson = route.lesson,
                    curriculumSources = curriculumSources,
                    repo = repo,
                    geminiRepo = geminiRepo,
                    onReviewWeakTopic = { subj, prompt ->
                        currentRoute = AppRoute.Chat(subject = subj, prompt = prompt)
                    }
                )

                is AppRoute.Stories -> StoriesScreen(
                    uid = uid,
                    profile = profile,
                    repo = repo,
                    geminiRepo = geminiRepo,
                    speechManager = speechManager,
                    onBack = { currentRoute = AppRoute.Home }
                )

                is AppRoute.Planner -> StudyPlannerScreen(
                    uid = uid,
                    profile = profile,
                    repo = repo,
                    geminiRepo = geminiRepo,
                    onBack = { currentRoute = AppRoute.Home }
                )

                is AppRoute.Subscription -> SubscriptionScreen(
                    profile = profile,
                    plans = plans,
                    activePlan = activePlan,
                    onBack = { currentRoute = AppRoute.Home }
                )

                is AppRoute.Settings -> SettingsScreen(
                    profile = profile,
                    isAdmin = isAdmin,
                    repo = repo,
                    prefs = prefs,
                    speechManager = speechManager,
                    onOpenSubscription = { currentRoute = AppRoute.Subscription },
                    onOpenAdmin = { if (isAdmin) currentRoute = AppRoute.Admin }
                )

                is AppRoute.Admin -> {
                    if (isAdmin) {
                        AdminScreen(
                            repo = repo,
                            curriculumSources = curriculumSources,
                            plans = plans,
                            onBack = { currentRoute = AppRoute.Home }
                        )
                    } else {
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            currentRoute = AppRoute.Home
                        }
                    }
                }
            }
        }
    }
}
