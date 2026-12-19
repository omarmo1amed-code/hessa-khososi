package com.example.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WorkspacePremium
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.core.SpeechManager
import com.example.data.EgyptianCurriculum
import com.example.data.FirestoreRepository
import com.example.data.PreferencesManager
import com.example.data.UserProfile
import com.example.ui.auth.signOutUser
import com.example.ui.components.HessaTopBar
import com.example.ui.components.StatusBanner
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    profile: UserProfile,
    isAdmin: Boolean,
    repo: FirestoreRepository,
    prefs: PreferencesManager,
    speechManager: SpeechManager,
    onOpenSubscription: () -> Unit,
    onOpenAdmin: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var name by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var grade by remember(profile.grade) { mutableIntStateOf(profile.grade) }
    var governorate by remember(profile.governorate) { mutableStateOf(profile.governorate) }
    var voicePref by remember(profile.voicePreference) { mutableStateOf(profile.voicePreference) }
    var speechRate by remember(profile.speechRate) { mutableFloatStateOf(profile.speechRate.toFloat()) }
    var themePref by remember(profile.darkModePref) { mutableStateOf(profile.darkModePref) }
    var sfxEnabled by remember(profile.soundEffectsEnabled) { mutableStateOf(profile.soundEffectsEnabled) }
    var notifEnabled by remember(profile.notificationsEnabled) { mutableStateOf(profile.notificationsEnabled) }

    var statusMsg by remember { mutableStateOf("") }
    var showAbout by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifEnabled = granted
        scope.launch { repo.updateUserProfile(mapOf("notificationsEnabled" to granted)) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HessaTopBar(
            title = "الإعدادات والحساب",
            subtitle = profile.email,
            onBack = onBack
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StatusBanner(message = statusMsg, isError = false, onDismiss = { statusMsg = "" })
            }

            // Profile card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("بيانات الطالب", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("الاسم") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = governorate,
                            onValueChange = { governorate = it },
                            label = { Text("المحافظة") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("الصف الدراسي: ${EgyptianCurriculum.gradeLabel(grade)}", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 2, 3).forEach { g ->
                                FilterChip(
                                    selected = grade == g,
                                    onClick = { grade = g },
                                    label = { Text("${g}ع") }
                                )
                            }
                            listOf(4, 5, 6).forEach { g ->
                                FilterChip(
                                    selected = grade == g,
                                    onClick = { grade = g },
                                    label = { Text("${g - 3}ث") }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                if (name.trim().length >= 2) {
                                    scope.launch {
                                        repo.updateUserProfile(
                                            mapOf(
                                                "displayName" to name.trim(),
                                                "governorate" to governorate.trim(),
                                                "grade" to grade,
                                                "stage" to EgyptianCurriculum.stageForGrade(grade)
                                            )
                                        ).onSuccess { statusMsg = "تم حفظ بياناتك بنجاح." }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("حفظ التعديلات") }
                    }
                }
            }

            // Voice & Reading settings
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("صوت المدرس والقراءة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            IconButton(
                                onClick = {
                                    speechManager.speak(
                                        "أهلاً بك يا بطل في حصة خصوصي، جاهز نبدأ مذاكرة النهارده؟",
                                        "voice_sample",
                                        voicePref,
                                        speechRate
                                    )
                                }
                            ) {
                                Icon(Icons.Outlined.VolumeUp, contentDescription = "تجربة الصوت")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = voicePref == "male",
                                onClick = {
                                    voicePref = "male"
                                    speechManager.applyVoiceSettings("male", speechRate)
                                    scope.launch { repo.updateUserProfile(mapOf("voicePreference" to "male")) }
                                },
                                label = { Text("مدرس (صوت رجل)") }
                            )
                            FilterChip(
                                selected = voicePref == "female",
                                onClick = {
                                    voicePref = "female"
                                    speechManager.applyVoiceSettings("female", speechRate)
                                    scope.launch { repo.updateUserProfile(mapOf("voicePreference" to "female")) }
                                },
                                label = { Text("مدرسة (صوت امرأة)") }
                            )
                        }
                        Text("سرعة القراءة: ${String.format("%.1f", speechRate)}x", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = speechRate,
                            onValueChange = { speechRate = it },
                            onValueChangeFinished = {
                                speechManager.applyVoiceSettings(voicePref, speechRate)
                                scope.launch { repo.updateUserProfile(mapOf("speechRate" to speechRate.toDouble())) }
                            },
                            valueRange = 0.7f..1.5f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("المؤثرات الصوتية للقصص")
                            Switch(
                                checked = sfxEnabled,
                                onCheckedChange = {
                                    sfxEnabled = it
                                    scope.launch { repo.updateUserProfile(mapOf("soundEffectsEnabled" to it)) }
                                }
                            )
                        }
                    }
                }
            }

            // Appearance & Notifications
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("المظهر والإشعارات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("system" to "تلقائي", "light" to "نهاري", "dark" to "ليلي").forEach { (k, label) ->
                                FilterChip(
                                    selected = themePref == k,
                                    onClick = {
                                        themePref = k
                                        scope.launch {
                                            prefs.setDarkModePref(k)
                                            repo.updateUserProfile(mapOf("darkModePref" to k))
                                        }
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تذكيرات المذاكرة والإشعارات")
                            Switch(
                                checked = notifEnabled,
                                onCheckedChange = { checked ->
                                    if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        notifEnabled = checked
                                        scope.launch { repo.updateUserProfile(mapOf("notificationsEnabled" to checked)) }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Links
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Outlined.WorkspacePremium,
                            title = "إدارة الاشتراك والباقات",
                            onClick = onOpenSubscription
                        )
                        if (isAdmin) {
                            SettingsActionRow(
                                icon = Icons.Outlined.AdminPanelSettings,
                                title = "لوحة تحكم المؤسس والإدارة",
                                onClick = onOpenAdmin
                            )
                        }
                        SettingsActionRow(
                            icon = Icons.Outlined.Policy,
                            title = "سياسة الخصوصية وشروط الاستخدام",
                            onClick = { showPrivacy = true }
                        )
                        SettingsActionRow(
                            icon = Icons.Outlined.Info,
                            title = "عن تطبيق حصة خصوصي",
                            onClick = { showAbout = true }
                        )
                    }
                }
            }

            // Sign Out & Delete Account
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            speechManager.stopListening()
                            speechManager.stop()
                            signOutUser(credentialManager, scope)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("settings_logout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text("تسجيل الخروج", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("settings_delete_account_button")
                    ) {
                        Icon(
                            Icons.Outlined.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text("حذف الحساب والبيانات", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("عن تطبيق حصة خصوصي") },
            text = {
                Text(
                    "حصة خصوصي (Hessa Khosousy) هو تطبيق تعليمي ذكي مخصص لطلاب المرحلتين الإعدادية والثانوية في مصر.\n\n" +
                        "فكرة وتأسيس المشروع: ${EgyptianCurriculum.FOUNDER_NAME}\n\n" +
                        "الإصدار: 1.0 • مدعوم بـ Firebase وذكاء اصطناعي تعليمي آمن دون تضمين مفاتيح API داخل الهاتف."
                )
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("إغلاق") } }
        )
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("سياسة الخصوصية وشروط الاستخدام") },
            text = {
                Text(
                    "• تُستخدم بيانات الطالب (الاسم، الصف، المحافظة) لتخصيص الشرح التعليمي فقط.\n" +
                        "• تُعزل المحادثات والملفات والاختبارات بحسابك الشخصي باستخدام قواعد أمان Firestore.\n" +
                        "• لا يُسجَّل الصوت في الخلفية، ويُستخدم الميكروفون فقط عند ضغطك على زر التحدث.\n" +
                        "• لا تُباع بيانات الطلاب أو تُشارك لأغراض إعلانية.\n" +
                        "• يمكنك حذف حسابك وجميع بياناتك نهائياً في أي وقت من الإعدادات."
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("فهمت") } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("حذف الحساب نهائياً") },
            text = {
                Text("سيتم حذف جميع محادثاتك واختباراتك ومهامك وبيانات ملفك الشخصي نهائياً ولا يمكن التراجع. هل أنت متأكد؟")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            repo.deleteAccountData()
                                .onSuccess {
                                    speechManager.stopListening()
                                    speechManager.stop()
                                    signOutUser(credentialManager, scope)
                                }
                                .onFailure {
                                    statusMsg = "تعذر حذف بيانات الحساب حالياً. تأكد من الاتصال بالإنترنت وحاول مرة أخرى."
                                }
                        }
                    }
                ) { Text("تأكيد الحذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}
