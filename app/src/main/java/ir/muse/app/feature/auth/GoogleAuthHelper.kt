package ir.muse.app.feature.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import ir.muse.app.BuildConfig

sealed interface GoogleSignInResult {
    data class Success(val idToken: String) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data class Error(val message: String) : GoogleSignInResult
}

/**
 * Requests a Google ID token via Android Credential Manager using the public
 * Web OAuth Client ID as serverClientId (required for backend `aud` validation).
 */
suspend fun requestGoogleIdToken(context: Context): GoogleSignInResult {
    val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
    if (webClientId.isEmpty()) {
        return GoogleSignInResult.Error("ورود با گوگل در این نسخه فعال نیست.")
    }

    val credentialManager = CredentialManager.create(context)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setServerClientId(webClientId)
        .setFilterByAuthorizedAccounts(false)
        .setAutoSelectEnabled(false)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    return try {
        val result = credentialManager.getCredential(
            context = context,
            request = request,
        )
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            GoogleSignInResult.Success(googleCred.idToken)
        } else {
            GoogleSignInResult.Error("نوع اعتبارنامه گوگل پشتیبانی نمی‌شود.")
        }
    } catch (_: GetCredentialCancellationException) {
        GoogleSignInResult.Cancelled
    } catch (_: NoCredentialException) {
        GoogleSignInResult.Error("هیچ حساب گوگلی روی این دستگاه یافت نشد.")
    } catch (e: Exception) {
        GoogleSignInResult.Error(e.message ?: "خطا در ارتباط با سرویس گوگل.")
    }
}
