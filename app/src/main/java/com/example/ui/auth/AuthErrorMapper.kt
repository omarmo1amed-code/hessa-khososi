package com.example.ui.auth

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException

object AuthErrorMapper {
    fun mapThrowable(error: Throwable): String {
        return when (error) {
            is GetCredentialCancellationException ->
                "تم إلغاء عملية تسجيل الدخول أو إغلاق النافذة. يمكنك المحاولة مرة أخرى في أي وقت."
            is NoCredentialException ->
                "لا يوجد حساب Google مسجّل على هذا الجهاز حالياً. أضف حساب Google من إعدادات الجهاز ثم أعد المحاولة."
            is GetCredentialUnsupportedException ->
                "هذا الجهاز لا يدعم مدير بيانات الاعتماد (Credential Manager) المطلوب لتسجيل الدخول."
            is GetCredentialProviderConfigurationException ->
                "خدمات Google Play غير مهيأة أو تحتاج إلى تحديث على هذا الجهاز لإتمام تسجيل الدخول."
            is FirebaseNetworkException ->
                "تعذر الاتصال بالخادم. تحقق من اتصال الإنترنت ثم أعد المحاولة."
            is FirebaseAuthInvalidUserException ->
                "هذا الحساب لم يعد مفعلاً أو تم حذفه. سجّل الدخول بحساب Google آخر."
            is FirebaseAuthUserCollisionException ->
                "هذا البريد الإلكتروني مرتبط بالفعل بحساب آخر. سجّل الدخول بنفس الحساب المستخدم سابقاً."
            is FirebaseAuthInvalidCredentialsException ->
                "بيانات الاعتماد غير صالحة أو انتهت صلاحيتها. حاول تسجيل الدخول مرة أخرى."
            is FirebaseAuthException -> mapFirebaseCode(error.errorCode, error.message)
            else -> mapMessageFallback(error.message.orEmpty())
        }
    }

    fun mapFirebaseCode(code: String, rawMessage: String? = null): String {
        return when (code.uppercase()) {
            "ERROR_NETWORK_REQUEST_FAILED" ->
                "تعذر الاتصال بالخادم. تحقق من اتصال الإنترنت ثم أعد المحاولة."
            "ERROR_USER_DISABLED" ->
                "تم إيقاف هذا الحساب مؤقتاً. تواصل مع إدارة التطبيق للمراجعة."
            "ERROR_TOO_MANY_REQUESTS" ->
                "محاولات كثيرة متتالية. انتظر قليلاً ثم أعد المحاولة."
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "طريقة تسجيل الدخول هذه غير مفعلة حالياً في إعدادات Firebase."
            "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_ID_TOKEN" ->
                "تعذر التحقق من جلسة Google. أعد المحاولة مرة أخرى."
            "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
                "يوجد حساب مسجل بنفس البريد الإلكتروني بطريقة دخول مختلفة."
            else -> mapMessageFallback(rawMessage.orEmpty())
        }
    }

    fun mapMessageFallback(rawMessage: String): String {
        val lower = rawMessage.lowercase()
        return when {
            lower.contains("network") || lower.contains("timeout") || lower.contains("unavailable") ->
                "تعذر الاتصال بالإنترنت أو بخادم المصادقة. تأكد من الاتصال وحاول مجدداً."
            lower.contains("developer_error") || lower.contains("10:") || lower.contains("[10]") ->
                "خطأ في إعداد شهادة التطبيق (SHA-1) لدى Google. يرجى التأكد من مطابقة الشهادة في Firebase."
            lower.contains("28444") || lower.contains("12500") ->
                "إعداد Google Sign-In غير مكتمل في خدمات Google Play أو حساب الجهاز."
            lower.contains("no credentials") ->
                "لا يوجد حساب Google متاح على هذا الجهاز. أضف حساباً من الإعدادات ثم حاول مرة أخرى."
            lower.contains("cancel") ->
                "تم إلغاء تسجيل الدخول. اضغط على الزر للمحاولة مرة أخرى."
            rawMessage.isBlank() ->
                "فشل تسجيل الدخول. تأكد من اتصال الإنترنت وتحديث خدمات Google Play ثم أعد المحاولة."
            else ->
                "تعذر إتمام تسجيل الدخول حالياً. تأكد من الإنترنت وحاول مرة أخرى."
        }
    }
}
