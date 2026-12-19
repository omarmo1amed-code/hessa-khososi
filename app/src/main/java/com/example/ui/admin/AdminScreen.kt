package com.example.ui.admin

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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CurriculumSource
import com.example.data.EgyptianCurriculum
import com.example.data.FirestoreRepository
import com.example.data.SubscriptionPlan
import com.example.ui.components.HessaTopBar
import com.example.ui.components.StatusBanner
import kotlinx.coroutines.launch

@Composable
fun AdminScreen(
    repo: FirestoreRepository,
    curriculumSources: List<CurriculumSource>,
    plans: List<SubscriptionPlan>,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val users by repo.observeAllUsersForAdmin().collectAsState(initial = emptyList())
    val reports by repo.observeReportsForAdmin().collectAsState(initial = emptyList())
    val auditLogs by repo.observeAuditLogs().collectAsState(initial = emptyList())

    var tab by remember { mutableIntStateOf(0) }
    var statusMsg by remember { mutableStateOf("") }
    var showAddSource by remember { mutableStateOf(false) }

    // New curriculum form state
    var srcGrade by remember { mutableIntStateOf(4) }
    var srcSubject by remember { mutableStateOf("الرياضيات") }
    var srcUnit by remember { mutableStateOf("") }
    var srcLesson by remember { mutableStateOf("") }
    var srcRef by remember { mutableStateOf("المرجع الرسمي 2026-2027") }
    var srcSummary by remember { mutableStateOf("") }
    var srcPoints by remember { mutableStateOf("") }

    val totalMessages = users.sumOf { it.messagesUsed }
    val totalVoiceMins = users.sumOf { it.voiceSecondsUsed } / 60
    val totalFiles = users.sumOf { it.filesUploadedCount }
    val paidUsers = users.count { it.planId != "free" }
    val openReports = reports.count { it.status == "open" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HessaTopBar(
            title = "لوحة تحكم المؤسس",
            subtitle = "المؤسس: ${EgyptianCurriculum.FOUNDER_NAME}",
            onBack = onBack
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("الملخص", "الطلاب", "المناهج RAG", "الباقات", "البلاغات", "السجل").forEachIndexed { i, title ->
                FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(title) })
            }
        }

        StatusBanner(message = statusMsg, isError = false, onDismiss = { statusMsg = "" })

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                0 -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KpiCard("إجمالي الطلاب", "${users.size}", Modifier.weight(1f))
                            KpiCard("المشتركين المدفوعين", "$paidUsers", Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KpiCard("إجمالي الرسائل", "$totalMessages", Modifier.weight(1f))
                            KpiCard("دقائق الصوت", "$totalVoiceMins د", Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KpiCard("الملفات المحللة", "$totalFiles", Modifier.weight(1f))
                            KpiCard("بلاغات مفتوحة", "$openReports", Modifier.weight(1f))
                        }
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.Security, contentDescription = null)
                                Text(
                                    text = "صلاحيات الإدارة محمية على مستوى الخادم عبر قواعد أمان Firestore (التحقق من البريد الموثّق للمؤسس أو قائمة /admins).",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                1 -> {
                    items(users, key = { it.id }) { u ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(u.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${EgyptianCurriculum.gradeLabel(u.grade)} • الخطة: ${u.planId} • رسائل: ${u.messagesUsed}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (u.accountSuspended) "موقوف" else "نشط", style = MaterialTheme.typography.labelSmall)
                                        Switch(
                                            checked = !u.accountSuspended,
                                            onCheckedChange = { active ->
                                                scope.launch {
                                                    repo.adminUpdateUserStatus(u.id, !active, u.planId)
                                                        .onSuccess { statusMsg = "تم تحديث حالة الحساب." }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        Button(
                            onClick = { showAddSource = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                            Text("إضافة درس أو مرجع معتمد (RAG)")
                        }
                    }
                    items(curriculumSources, key = { it.id }) { src ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(src.lessonTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${EgyptianCurriculum.gradeLabel(src.grade)} • ${src.subject} • ${src.referenceName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            repo.deleteCurriculumSource(src.id)
                                                .onSuccess { statusMsg = "تم حذف المرجع." }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                3 -> {
                    item {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    EgyptianCurriculum.defaultPlansFallback.forEach { repo.savePlan(it) }
                                    statusMsg = "تمت مزامنة الخطط الأساسية إلى Firestore."
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("مزامنة/تحديث الخطط الأساسية في قاعدة البيانات") }
                    }
                    items(plans, key = { it.id.ifBlank { it.billingCycle } }) { p ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("${p.titleAr} — ${p.priceEgp} ج.م", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "الحدود: ${p.messageLimit} رسالة • ${p.voiceMinutesLimit} د صوت • ${p.filesLimit} ملف • ${p.storiesLimit} قصة",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                4 -> {
                    items(reports, key = { it.id }) { rep ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("السبب: ${rep.reason}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(rep.messageExcerpt, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("الحالة: ${rep.status}", style = MaterialTheme.typography.labelSmall)
                                    if (rep.status != "resolved") {
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    repo.updateReportStatus(rep.id, "resolved")
                                                        .onSuccess { statusMsg = "تم إغلاق البلاغ." }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                                            Spacer(modifier = Modifier.padding(horizontal = 3.dp))
                                            Text("تمت المراجعة")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                5 -> {
                    items(auditLogs, key = { it.id }) { log ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(log.action, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(log.details, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSource) {
        AlertDialog(
            onDismissRequest = { showAddSource = false },
            title = { Text("إضافة مرجع منهج (RAG)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = srcSubject, onValueChange = { srcSubject = it }, label = { Text("المادة") }, singleLine = true)
                    OutlinedTextField(value = srcUnit, onValueChange = { srcUnit = it }, label = { Text("اسم الوحدة") }, singleLine = true)
                    OutlinedTextField(value = srcLesson, onValueChange = { srcLesson = it }, label = { Text("عنوان الدرس") }, singleLine = true)
                    OutlinedTextField(value = srcRef, onValueChange = { srcRef = it }, label = { Text("اسم المرجع/الكتاب") }, singleLine = true)
                    OutlinedTextField(value = srcSummary, onValueChange = { srcSummary = it }, label = { Text("ملخص المحتوى التعليمي") }, minLines = 3)
                    OutlinedTextField(value = srcPoints, onValueChange = { srcPoints = it }, label = { Text("النقاط الأساسية") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (srcLesson.isNotBlank() && srcSummary.trim().length >= 10) {
                        scope.launch {
                            repo.saveCurriculumSource(
                                CurriculumSource(
                                    stage = EgyptianCurriculum.stageForGrade(srcGrade),
                                    grade = srcGrade,
                                    subject = srcSubject,
                                    unitTitle = srcUnit.ifBlank { "الوحدة الأولى" },
                                    lessonTitle = srcLesson,
                                    academicYear = "2026-2027",
                                    referenceName = srcRef,
                                    contentSummary = srcSummary,
                                    keyPoints = srcPoints
                                )
                            ).onSuccess { statusMsg = "تم حفظ المرجع في مكتبة المناهج." }
                        }
                        srcLesson = ""; srcSummary = ""; srcPoints = ""
                        showAddSource = false
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAddSource = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun KpiCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}
