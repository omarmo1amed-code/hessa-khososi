package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EgyptianCurriculum
import com.example.data.FirestoreRepository
import com.example.ui.components.StatusBanner
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    repo: FirestoreRepository,
    onCompleted: () -> Unit,
    onSignOut: () -> Unit = {}
) {
    val authUser = Firebase.auth.currentUser
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf(authUser?.displayName.orEmpty()) }
    var stage by remember { mutableStateOf("secondary") }
    var grade by remember { mutableIntStateOf(4) }
    var governorate by remember { mutableStateOf("القاهرة") }
    var govExpanded by remember { mutableStateOf(false) }
    var isMinor by remember { mutableStateOf(true) }
    var guardianConsent by remember { mutableStateOf(false) }
    var termsAccepted by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    val stageGrades = if (stage == "prep") listOf(1, 2, 3) else listOf(4, 5, 6)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_hessa_mark),
                        contentDescription = "شعار حصة خصوصي",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Column {
                        Text(
                            text = "أكمل ملفك الدراسي",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (!authUser?.email.isNullOrBlank()) {
                            Text(
                                text = authUser?.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = "اختَر صفك ومرحلتك علشان المدرس الذكي يشرح لك على قد منهجك بالظبط.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("اسم الطالب") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_name_input")
                        )

                        Text(
                            text = "المرحلة الدراسية",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = stage == "prep",
                                onClick = {
                                    stage = "prep"
                                    if (grade > 3) grade = 1
                                },
                                label = { Text("المرحلة الإعدادية") },
                                modifier = Modifier.testTag("stage_prep_chip")
                            )
                            FilterChip(
                                selected = stage == "secondary",
                                onClick = {
                                    stage = "secondary"
                                    if (grade <= 3) grade = 4
                                },
                                label = { Text("المرحلة الثانوية") },
                                modifier = Modifier.testTag("stage_secondary_chip")
                            )
                        }

                        Text(
                            text = "الصف الدراسي",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            stageGrades.forEach { g ->
                                FilterChip(
                                    selected = grade == g,
                                    onClick = { grade = g },
                                    label = { Text(EgyptianCurriculum.gradeLabel(g)) }
                                )
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = govExpanded,
                            onExpandedChange = { govExpanded = !govExpanded }
                        ) {
                            OutlinedTextField(
                                value = governorate,
                                onValueChange = {},
                                readOnly = true,
                                shape = RoundedCornerShape(14.dp),
                                label = { Text("المحافظة (اختياري)") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = govExpanded) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = govExpanded,
                                onDismissRequest = { govExpanded = false }
                            ) {
                                EgyptianCurriculum.governorates.forEach { gov ->
                                    DropdownMenuItem(
                                        text = { Text(gov) },
                                        onClick = {
                                            governorate = gov
                                            govExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = isMinor, onCheckedChange = { isMinor = it })
                            Text(
                                text = "أقل من 18 سنة (تطبيق إعدادات حماية القاصرين)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (isMinor) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = guardianConsent, onCheckedChange = { guardianConsent = it })
                                Text(
                                    text = "أؤكد وجود موافقة ولي الأمر على استخدام التطبيق للتعلم.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = termsAccepted, onCheckedChange = { termsAccepted = it })
                            Text(
                                text = "أوافق على سياسة الخصوصية وشروط الاستخدام.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                StatusBanner(
                    message = errorMsg,
                    isError = true,
                    onDismiss = { errorMsg = "" }
                )

                Button(
                    onClick = {
                        when {
                            name.trim().length < 2 -> errorMsg = "من فضلك اكتب اسمك (حرفين على الأقل)."
                            !termsAccepted -> errorMsg = "يجب الموافقة على سياسة الخصوصية وشروط الاستخدام."
                            isMinor && !guardianConsent -> errorMsg = "يرجى تأكيد موافقة ولي الأمر للاستمرار."
                            else -> {
                                isSaving = true
                                errorMsg = ""
                                scope.launch {
                                    val result = repo.createUserProfile(
                                        displayName = name,
                                        stage = stage,
                                        grade = grade,
                                        governorate = governorate,
                                        minorFlag = isMinor,
                                        guardianConsent = guardianConsent
                                    )
                                    isSaving = false
                                    result.onSuccess { onCompleted() }
                                        .onFailure {
                                            errorMsg = "تعذر حفظ بياناتك. تأكد من الاتصال بالإنترنت ثم أعد المحاولة."
                                        }
                                }
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("onboarding_save_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Text(
                            text = "ابدأ رحلتك التعليمية",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("onboarding_signout_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    Text("تبديل الحساب / تسجيل الخروج")
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}
