package com.muthukumar.recall.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val uid: String, val email: String) : AuthState
}

class AuthException(message: String) : Exception(message)

/** Email/Password authentication wrapper around FirebaseAuth. */
class AuthRepository private constructor(context: Context) {
    init {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
    }

    private val auth = FirebaseAuth.getInstance()
    private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    val projectId: String get() = FirebaseApp.getInstance().options.projectId.orEmpty()
    val currentUid: String? get() = auth.currentUser?.uid
    val currentEmail: String? get() = auth.currentUser?.email

    init {
        publish(auth.currentUser)
        auth.addAuthStateListener { publish(it.currentUser) }
    }

    private fun publish(user: FirebaseUser?) {
        _state.value = if (user == null) {
            AuthState.SignedOut
        } else {
            AuthState.SignedIn(user.uid, user.email.orEmpty())
        }
    }

    suspend fun signIn(email: String, password: String) = friendly {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        Unit
    }

    suspend fun signUp(email: String, password: String) = friendly {
        auth.createUserWithEmailAndPassword(email.trim(), password).await()
        Unit
    }

    suspend fun sendReset(email: String) = friendly {
        auth.sendPasswordResetEmail(email.trim()).await()
        Unit
    }

    fun signOut() = auth.signOut()

    private suspend fun <T> friendly(block: suspend () -> T): T = try {
        block()
    } catch (e: FirebaseAuthWeakPasswordException) {
        throw AuthException("Use at least 6 characters.")
    } catch (e: FirebaseAuthUserCollisionException) {
        throw AuthException("An account already exists with this email. Sign in instead.")
    } catch (e: FirebaseAuthInvalidUserException) {
        throw AuthException("No account with that email.")
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        if (e.errorCode == "ERROR_INVALID_EMAIL") throw AuthException("That email doesn't look right.")
        throw AuthException("Email or password is incorrect.")
    } catch (e: FirebaseTooManyRequestsException) {
        throw AuthException("Too many attempts. Wait a minute and try again.")
    } catch (e: FirebaseNetworkException) {
        throw AuthException("You're offline. Connect to sign in.")
    } catch (e: Exception) {
        throw AuthException(e.message ?: "Something went wrong.")
    }

    companion object {
        @Volatile private var instance: AuthRepository? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: AuthRepository(context.applicationContext).also { instance = it }
        }
    }
}
