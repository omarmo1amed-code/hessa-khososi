package com.example

import com.example.core.FileParser
import com.example.core.SpeechManager
import com.example.data.EgyptianCurriculum
import com.example.ui.auth.AuthErrorMapper
import com.example.ui.voice.VoiceOrbState
import com.example.ui.voice.voiceOrbStatusLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HessaUnitTest {

    @Test
    fun stageAndGradesMapCorrectly() {
        assertEquals("prep", EgyptianCurriculum.stageForGrade(1))
        assertEquals("prep", EgyptianCurriculum.stageForGrade(3))
        assertEquals("secondary", EgyptianCurriculum.stageForGrade(4))
        assertEquals("secondary", EgyptianCurriculum.stageForGrade(6))
        assertEquals("الأول الإعدادي", EgyptianCurriculum.gradeLabel(1))
        assertEquals("الثالث الثانوي", EgyptianCurriculum.gradeLabel(6))
    }

    @Test
    fun subjectsCoverPrepAndSecondary() {
        val prep = EgyptianCurriculum.subjectsForGrade(2)
        val sec = EgyptianCurriculum.subjectsForGrade(5)
        assertTrue(prep.contains("العلوم"))
        assertTrue(prep.contains("الدراسات الاجتماعية"))
        assertTrue(sec.contains("الفيزياء"))
        assertTrue(sec.contains("الكيمياء"))
        assertTrue(sec.contains("الفلسفة والمنطق"))
    }

    @Test
    fun founderNameIsOmarMohamed() {
        assertEquals("عمر محمد", EgyptianCurriculum.FOUNDER_NAME)
    }

    @Test
    fun speechCleanerRemovesMarkdownAndTranslatesMathSymbols() {
        val raw = "**الحل:** س + 2 = 5 ```code```"
        val cleaned = SpeechManager.cleanTextForSpeech(raw)
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("```"))
        assertTrue(cleaned.contains("زائد"))
        assertTrue(cleaned.contains("يساوي"))
    }

    @Test
    fun fileSizeFormatterProducesReadableArabicUnits() {
        assertEquals("512 بايت", FileParser.formatSize(512))
        assertTrue(FileParser.formatSize(2048).contains("ك.ب"))
        assertTrue(FileParser.formatSize(2 * 1024 * 1024).contains("م.ب"))
    }

    @Test
    fun authErrorMapperProducesClearArabicMessages() {
        assertTrue(AuthErrorMapper.mapFirebaseCode("ERROR_NETWORK_REQUEST_FAILED").contains("الإنترنت"))
        assertTrue(AuthErrorMapper.mapFirebaseCode("ERROR_USER_DISABLED").contains("إيقاف"))
        assertTrue(AuthErrorMapper.mapFirebaseCode("ERROR_TOO_MANY_REQUESTS").contains("محاولات"))
        assertTrue(AuthErrorMapper.mapMessageFallback("10: DEVELOPER_ERROR").contains("SHA-1"))
        assertTrue(AuthErrorMapper.mapMessageFallback("No credentials available").contains("Google"))
        assertTrue(AuthErrorMapper.mapMessageFallback("cancelled by user").contains("إلغاء"))
        assertTrue(AuthErrorMapper.mapMessageFallback("").contains("فشل تسجيل الدخول"))
    }

    @Test
    fun audioRmsHelpersComputeRealNormalizedEnergy() {
        assertEquals(0f, SpeechManager.normalizeMicRms(-2f), 0.001f)
        assertEquals(1f, SpeechManager.normalizeMicRms(15f), 0.001f)
        assertTrue(SpeechManager.normalizeMicRms(4f) in 0.4f..0.6f)

        assertEquals(0f, SpeechManager.computePcmWaveformRms(ByteArray(0)), 0.001f)
        val silence = ByteArray(128) { 128.toByte() }
        assertEquals(0f, SpeechManager.computePcmWaveformRms(silence), 0.001f)

        val loudWave = ByteArray(128) { idx -> if (idx % 2 == 0) 210.toByte() else 46.toByte() }
        val loudRms = SpeechManager.computePcmWaveformRms(loudWave)
        assertTrue("Expected loud RMS > 0.6, got $loudRms", loudRms > 0.6f)
    }

    @Test
    fun voiceOrbLabelsMatchArabicStates() {
        assertEquals("أنا بسمعك", voiceOrbStatusLabel(VoiceOrbState.LISTENING))
        assertEquals("بفكر في إجابتك", voiceOrbStatusLabel(VoiceOrbState.THINKING))
        assertEquals("المدرس بيتكلم", voiceOrbStatusLabel(VoiceOrbState.SPEAKING))
        assertEquals("المحادثة متوقفة مؤقتاً", voiceOrbStatusLabel(VoiceOrbState.PAUSED))
        assertTrue(voiceOrbStatusLabel(VoiceOrbState.DISCONNECTED).contains("انقطع الاتصال"))
    }
}
