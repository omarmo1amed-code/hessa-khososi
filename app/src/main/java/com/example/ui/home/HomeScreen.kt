package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EgyptianCurriculum
import com.example.data.SubscriptionPlan
import com.example.data.UserProfile
import com.example.ui.components.FeatureCardTile
import com.example.ui.components.GradientActionTile
import com.example.ui.components.QuotaMetricBar
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.CyanDeep
import com.example.ui.theme.IndigoDeep
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.IrisTertiary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VioletGlow

@Composable
fun HomeScreen(
    profile: UserProfile,
    activePlan: SubscriptionPlan,
    isAdmin: Boolean,
    onStartChat: (initialSubject: String, initialPrompt: String) -> Unit,
    onOpenVoice: () -> Unit,
    onOpenCurriculum: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenQuizzes: () -> Unit,
    onOpenStories: () -> Unit,
    onOpenPlanner: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSubscription: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    val gradeText = EgyptianCurriculum.gradeLabel(profile.grade)
    val stageText = EgyptianCurriculum.stageLabel(profile.stage)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header greeting
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_hessa_mark),
                            contentDescription = "شعار حصة خصوصي",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(15.dp))
                        )
                    }
                    Column {
                        Text(
                            text = "أهلاً يا ${profile.displayName.substringBefore(' ')}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = "$stageText • $gradeText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isAdmin) {
                        IconButton(
                            onClick = onOpenAdmin,
                            modifier = Modifier.testTag("home_admin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AdminPanelSettings,
                                contentDescription = "لوحة المؤسس",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "الإعدادات"
                        )
                    }
                }
            }
        }

        // Main AI Tutor Hero CTA
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .clickable { onStartChat("عام", "") }
                    .testTag("home_start_chat_cta"),
                shape = RoundedCornerShape(26.dp),
                tonalElevation = 4.dp
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                listOf(IndigoDeep, IndigoPrimary, CyanDeep)
                            )
                        )
                        .padding(22.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ابدأ حصة مع المدرس الذكي",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "اسأل في أي درس أو مسألة وهشرحلك باللهجة المصرية خطوة بخطوة",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "ابدأ المحادثة الآن",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Primary Duo Row: Live Voice Orb & Homework Helper
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GradientActionTile(
                    title = "محادثة صوتية",
                    subtitle = "كرة صوتية تفاعلية بتسمعك وترد عليك فوراً",
                    icon = Icons.Outlined.Mic,
                    colors = listOf(CyanAccent, CyanDeep),
                    modifier = Modifier.weight(1f),
                    testTag = "home_voice_tile",
                    onClick = onOpenVoice
                )
                GradientActionTile(
                    title = "حل الواجبات",
                    subtitle = "ارفع صورة سؤال أو ملف وحلّه خطوة بخطوة",
                    icon = Icons.Outlined.UploadFile,
                    colors = listOf(IrisTertiary, IndigoPrimary),
                    modifier = Modifier.weight(1f),
                    testTag = "home_files_tile",
                    onClick = onOpenFiles
                )
            }
        }

        // Section title
        item {
            Text(
                text = "أدوات المذاكرة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        // 2x3 Feature Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FeatureCardTile(
                    title = "شرح المناهج",
                    subtitle = "دروس ومراجع صفك الدراسي",
                    icon = Icons.Outlined.MenuBook,
                    tint = IndigoPrimary,
                    modifier = Modifier.weight(1f),
                    testTag = "home_curriculum_tile",
                    onClick = onOpenCurriculum
                )
                FeatureCardTile(
                    title = "الاختبارات",
                    subtitle = "اختبر فهمك واعرف نقاط ضعفك",
                    icon = Icons.Outlined.Quiz,
                    tint = CyanAccent,
                    modifier = Modifier.weight(1f),
                    testTag = "home_quiz_tile",
                    onClick = onOpenQuizzes
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FeatureCardTile(
                    title = "القصص التعليمية",
                    subtitle = "مشاهد تاريخية وعلمية ممتعة",
                    icon = Icons.Outlined.AutoStories,
                    tint = VioletGlow,
                    modifier = Modifier.weight(1f),
                    testTag = "home_stories_tile",
                    onClick = onOpenStories
                )
                FeatureCardTile(
                    title = "خطة المذاكرة",
                    subtitle = "جدول يومي ومهام وتذكيرات",
                    icon = Icons.Outlined.CalendarMonth,
                    tint = SuccessGreen,
                    modifier = Modifier.weight(1f),
                    testTag = "home_planner_tile",
                    onClick = onOpenPlanner
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FeatureCardTile(
                    title = "المحادثات السابقة",
                    subtitle = "ابحث واستكمل أي حصة قديمة",
                    icon = Icons.Outlined.History,
                    tint = IndigoPrimary,
                    modifier = Modifier.weight(1f),
                    testTag = "home_history_tile",
                    onClick = onOpenHistory
                )
                FeatureCardTile(
                    title = "الاشتراك والباقات",
                    subtitle = activePlan.titleAr,
                    icon = Icons.Outlined.WorkspacePremium,
                    tint = CyanAccent,
                    modifier = Modifier.weight(1f),
                    testTag = "home_subscription_tile",
                    onClick = onOpenSubscription
                )
            }
        }

        // Subscription & Remaining Usage Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSubscription),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "حالة الاشتراك: ${activePlan.titleAr}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "عرض الباقات",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    QuotaMetricBar(
                        label = "الرسائل المستخدمة",
                        used = profile.messagesUsed,
                        limit = activePlan.messageLimit,
                        unit = "رسالة"
                    )
                    QuotaMetricBar(
                        label = "الملفات المحللة",
                        used = profile.filesUploadedCount,
                        limit = activePlan.filesLimit,
                        unit = "ملف"
                    )
                    QuotaMetricBar(
                        label = "القصص التفاعلية",
                        used = profile.storiesGeneratedCount,
                        limit = activePlan.storiesLimit,
                        unit = "قصة"
                    )
                }
            }
        }

        if (isAdmin) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAdmin)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "لوحة تحكم المؤسس والإدارة",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "إدارة الطلاب، الباقات، المناهج (RAG)، البلاغات وسجل العمليات.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}
