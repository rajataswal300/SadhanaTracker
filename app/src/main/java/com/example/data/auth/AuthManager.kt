package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

class AuthManager(private val context: Context) {

    val auth: FirebaseAuth?
        get() {
            return try {
                if (FirebaseApp.getApps(context).isEmpty()) {
                    FirebaseApp.initializeApp(context)
                }
                FirebaseAuth.getInstance()
            } catch (e: Exception) {
                Log.e("AuthManager", "Failed to get FirebaseAuth instance", e)
                null
            }
        }

    private val credentialManager: CredentialManager? by lazy {
        try {
            CredentialManager.create(context)
        } catch (e: Exception) {
            Log.e("AuthManager", "Failed to create CredentialManager", e)
            null
        }
    }

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    init {
        try {
            auth?.let { fbAuth ->
                _currentUser.value = fbAuth.currentUser
                fbAuth.addAuthStateListener { updatedAuth ->
                    _currentUser.value = updatedAuth.currentUser
                }
            }
        } catch (e: Exception) {
            Log.e("AuthManager", "Error initializing auth state listener", e)
        }
    }

    fun getServerClientId(): String {
        return try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            Log.e("AuthManager", "default_web_client_id not found in resources", e)
            ""
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): Result<FirebaseUser> {
        val fbAuth = auth ?: return Result.failure(IllegalStateException("Firebase Auth is not available"))
        val credManager = credentialManager ?: return Result.failure(IllegalStateException("Google Credential Manager is not supported on this device"))
        val serverClientId = getServerClientId()

        if (serverClientId.isBlank()) {
            return Result.failure(IllegalStateException("Google Sign-In configuration missing: default_web_client_id not found"))
        }

        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = serverClientId).build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val targetContext = if (activityContext is Activity) activityContext else context
            val response = credManager.getCredential(context = targetContext, request = request)
            val credential = response.credential

            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = fbAuth.signInWithCredential(firebaseCredential).await()
                val user = authResult.user
                if (user != null) {
                    _currentUser.value = user
                    Result.success(user)
                } else {
                    Result.failure(IllegalStateException("Firebase user was null after sign-in"))
                }
            } else {
                Result.failure(IllegalStateException("Unexpected credential type: ${credential.type}"))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("AuthManager", "Google Sign-In cancelled: ${e.message}", e)
            Result.failure(e)
        } catch (e: Exception) {
            Log.e("AuthManager", "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    suspend fun signOut() {
        try {
            auth?.signOut()
            _currentUser.value = null
            credentialManager?.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            // Ignore sign-out exceptions
        }
    }
}
