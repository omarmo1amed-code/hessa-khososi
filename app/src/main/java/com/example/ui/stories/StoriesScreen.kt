package com.example.ui.stories

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.SpeechManager
import com.example.data.FirestoreRepository
import com.example.data.GeminiTutorRepository
import com.example.data.GeneratedStory
import com.example.data.UserProfile
import com.example.ui.components.HessaTopBar
import com.example.ui.components.StatusBanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun StoriesScreen(
    uid: String,
    profile: UserProfile,
    repo: FirestoreRepository,
    geminiRepo: GeminiTutorRepository,
    speechManager: SpeechManager,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val savedStories by repo.observeStories(uid).collectAsState(initial = emptyList())

    val presets = listOf(
        "الحياة في مصر القديمة",
        "رحلة إلى الفضاء",
        "استكشاف أعماق البحار",
        "رحلة داخل جسم الإنسان",
        "تجربة علمية افتراضية"
    )
    var topicInput by remember { mutableStateOf(presets.first()) }
    var genre by remember { mutableStateOf("تاريخية ومغامرة") }
    var isGeneratingStory by remember { mutableStateOf(false) }
    var generatedStory by remember { mutableStateOf<GeneratedStory?>(null) }
    var currentSceneIdx by remember { mutableIntStateOf(0) }
    val sceneBitmaps = remember { mutableStateMapOf<Int, Bitmap>() }
    val imageLoading = remember { mutableStateMapOf<Int, Boolean>() }
    var errorMsg by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HessaTopBar(
            title = "القصص والمشاهد التفاعلية",
            subtitle = "تعلّم بالمغامرة والصوت والصور",
            onBack = onBack
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { StatusBanner(message = errorMsg, isError = true, onDismiss = { errorMsg = "" }) }

            // Visual preset banners
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StoryPresetBanner(
                        title = "مصر القديمة",
                        resId = R.drawable.img_story_egypt,
                        modifier = Modifier.weight(1f),
                        onClick = { topicInput = "الحياة في مصر القديمة" }
                    )
                    StoryPresetBanner(
                        title = "رحلة إلى الفضاء",
                        resId = R.drawable.img_story_space,
                        modifier = Modifier.weight(1f),
                        onClick = { topicInput = "رحلة إلى الفضاء" }
                    )
                }
            }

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
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { p ->
                                FilterChip(
                                    selected = topicInput == p,
                                    onClick = { topicInput = p },
                                    label = { Text(p) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = topicInput,
                            onValueChange = { topicInput = it },
                            label = { Text("موضوع القصة أو المشهد") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("story_topic_input")
                        )
                        Button(
                            onClick = {
                                if (topicInput.isBlank()) return@Button
                                isGeneratingStory = true
                                errorMsg = ""
                                sceneBitmaps.clear()
                                currentSceneIdx = 0
                                scope.launch {
                                    try {
                                        val story = geminiRepo.generateInteractiveStory(
                                            grade = profile.grade,
                                            topic = topicInput.trim(),
                                            genre = genre
                                        )
                                        generatedStory = story
                                        val summary = story.scenes.joinToString("\n\n") {
                                            "${it.sceneTitle}: ${it.narration}"
                                        }
                                        repo.saveStory(story.title, story.topic, genre, summary)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        errorMsg = e.localizedMessage ?: "تعذر إنشاء القصة."
                                    } finally {
                                        isGeneratingStory = false
                                    }
                                }
                            },
                            enabled = !isGeneratingStory,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("story_generate_button")
                        ) {
                            if (isGeneratingStory) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("جاري تأليف المشاهد...")
                            } else {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("أنشئ قصة تفاعلية")
                            }
                        }
                    }
                }
            }

            // Active Story Viewer
            if (generatedStory != null) {
                val story = generatedStory!!
                val scene = story.scenes.getOrNull(currentSceneIdx)
                if (scene != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${story.title} — المشهد ${currentSceneIdx + 1} من ${story.scenes.size}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = scene.sceneTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )

                                // Generated scene artwork OR explicit generate button
                                val bmp = sceneBitmaps[currentSceneIdx]
                                val loadingImg = imageLoading[currentSceneIdx] == true
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = scene.sceneTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(210.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            imageLoading[currentSceneIdx] = true
                                            errorMsg = ""
                                            val targetIdx = currentSceneIdx
                                            scope.launch {
                                                try {
                                                    val generated = geminiRepo.generateSceneImage(scene.imagePrompt)
                                                    sceneBitmaps[targetIdx] = generated
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    errorMsg = "توليد الصور بالذكاء الاصطناعي يتطلب تفعيل باقة Blaze على Firebase: ${e.localizedMessage ?: "خطأ غير معروف"}"
                                                } finally {
                                                    imageLoading[targetIdx] = false
                                                }
                                            }
                                        },
                                        enabled = !loadingImg,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (loadingImg) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("جاري رسم المشهد (30–60 ثانية)...")
                                        } else {
                                            Icon(Icons.Outlined.Image, contentDescription = null)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("توليد صورة للمشهد بالذكاء الاصطناعي")
                                        }
                                    }
                                }

                                if (profile.soundEffectsEnabled && scene.soundCue.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Outlined.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text("المؤثر الصوتي المقترح: ${scene.soundCue}", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }

                                Text(text = scene.narration, style = MaterialTheme.typography.bodyLarge)

                                if (scene.educationalFact.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "معلومة تعليمية: ${scene.educationalFact}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            speechManager.speak(
                                                "${scene.sceneTitle}. ${scene.narration}",
                                                "story_$currentSceneIdx",
                                                profile.voicePreference,
                                                profile.speechRate.toFloat()
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Outlined.VolumeUp, contentDescription = "اسمع المشهد")
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { if (currentSceneIdx > 0) currentSceneIdx-- },
                                            enabled = currentSceneIdx > 0
                                        ) { Text("السابق") }
                                        Button(
                                            onClick = { if (currentSceneIdx < story.scenes.lastIndex) currentSceneIdx++ },
                                            enabled = currentSceneIdx < story.scenes.lastIndex
                                        ) { Text("التالي") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (savedStories.isNotEmpty()) {
                item {
                    Text(
                        text = "قصصك المحفوظة",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(savedStories, key = { it.id }) { s ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(s.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = s.sceneSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryPresetBanner(
    title: String,
    resId: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(110.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color(0x660B3954))
                .padding(10.dp),
            contentAlignment = Alignment.BottomStart
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = androidx.compose.ui.graphics.Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
