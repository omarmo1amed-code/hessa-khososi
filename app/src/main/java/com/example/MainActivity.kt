package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.core.SpeechManager
import com.example.core.configureAppCheck
import com.example.data.FirestoreRepository
import com.example.data.GeminiTutorRepository
import com.example.data.PreferencesManager
import com.example.data.UserProfile
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.OnboardingScreen
import com.example.ui.auth.signOutUser
import com.example.ui.navigation.HessaAppScaffold
import com.example.ui.theme.HessaKhosousyTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory App Check configuration with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val prefs = remember(context) { PreferencesManager(context) }
            val localTheme by prefs.darkModePref.collectAsState(initial = "system")
            val repo = remember(context) { FirestoreRepository(context) }
            val geminiRepo = remember { GeminiTutorRepository() }
            val speechManager = remember(context) { SpeechManager(context) }

            DisposableEffect(Unit) {
                onDispose { speechManager.release() }
            }

            HessaRoot(
                localTheme = localTheme,
                repo = repo,
                geminiRepo = geminiRepo,
                prefs = prefs,
                speechManager = speechManager
            )
        }
    }
}

@Composable
private fun HessaRoot(
    localTheme: String,
    repo: FirestoreRepository,
    geminiRepo: GeminiTutorRepository,
    prefs: PreferencesManager,
    speechManager: SpeechManager
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val uid = currentUser?.uid

    // Validate persisted session without kicking offline users out
    LaunchedEffect(uid) {
        val user = currentUser ?: return@LaunchedEffect
        try {
            user.reload().await()
        } catch (e: FirebaseAuthInvalidUserException) {
            Log.w("Auth", "Persisted user invalidated on server, signing out", e)
            signOutUser(credentialManager, scope)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Auth", "Session reload skipped (likely offline): ${e.message}")
        }
    }

    if (uid.isNullOrBlank()) {
        HessaKhosousyTheme(darkModePref = localTheme) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        key(uid) {
            var retryKey by remember { mutableIntStateOf(0) }

            val profileState by remember(uid, retryKey) {
                flow {
                    try {
                        repo.observeUserProfile(uid)
                            .map<UserProfile?, ProfileLoadState> { p -> ProfileLoadState.Loaded(p) }
                            .collect { emit(it) }
                    } catch (e: CancellationException) {
                        val fsErr = generateSequence(e as Throwable) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsErr == null) throw e
                        emit(ProfileLoadState.Error(mapProfileError(fsErr)))
                    } catch (e: Exception) {
                        emit(ProfileLoadState.Error(mapProfileError(e)))
                    }
                }
            }.collectAsState(initial = ProfileLoadState.Loading)

            val themeToUse = (profileState as? ProfileLoadState.Loaded)?.profile?.darkModePref ?: localTheme

            HessaKhosousyTheme(darkModePref = themeToUse) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (val state = profileState) {
                        is ProfileLoadState.Loading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.safeDrawing),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    CircularProgressIndicator(strokeWidth = 3.dp)
                                    Text(
                                        text = "جاري تجهيز حسابك...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // FIXED: Never send an already-registered student to Onboarding when Firestore load fails!
                        is ProfileLoadState.Error -> {
                            ProfileErrorScreen(
                                message = state.message,
                                onRetry = { retryKey += 1 },
                                onSignOut = {
                                    speechManager.stopListening()
                                    speechManager.stop()
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }

                        is ProfileLoadState.Loaded -> {
                            val profile = state.profile
                            if (profile == null) {
                                OnboardingScreen(
                                    repo = repo,
                                    onCompleted = { retryKey += 1 },
                                    onSignOut = {
                                        speechManager.stopListening()
                                        speechManager.stop()
                                        signOutUser(credentialManager, scope)
                                    }
                                )
                            } else {
                                HessaAppScaffold(
                                    uid = uid,
                                    profile = profile,
                                    repo = repo,
                                    geminiRepo = geminiRepo,
                                    prefs = prefs,
                                    speechManager = speechManager
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileErrorScreen(
    message: String,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Text(
                text = "تعذر تحميل بيانات الحساب",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("profile_retry_button")
            ) {
                Text("إعادة المحاولة", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("profile_error_signout_button")
            ) {
                Text("تسجيل الخروج أو تبديل الحساب")
            }
        }
    }
}

private fun mapProfileError(error: Throwable): String {
    val fsErr = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    return when (fsErr?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "ليس لديك صلاحية للوصول إلى هذا الحساب. سجّل الدخول بحسابك الصحيح أو تواصل مع الإدارة."
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
            "تعذر الاتصال بقاعدة البيانات حالياً. تأكد من اتصال الإنترنت ثم أعد المحاولة."
        FirebaseFirestoreException.Code.UNAUTHENTICATED ->
            "انتهت صلاحية جلسة تسجيل الدخول. يرجى تسجيل الدخول مرة أخرى."
        else -> "حدث خطأ أثناء تحميل بيانات ملفك الدراسي. حاول إعادة المحاولة بعد التأكد من الإنترنت."
    }
}

private sealed interface ProfileLoadState {
    data object Loading : ProfileLoadState
    data class Error(val message: String) : ProfileLoadState
    data class Loaded(val profile: UserProfile?) : ProfileLoadState
}
