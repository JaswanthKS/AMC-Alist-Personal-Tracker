package com.alisttracker.data

import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** The checks and messages behind email sign-in. Plain functions, so they can be tested without Firebase. */
object EmailRules {
    /** Same minimum as the password policy in the Firebase console. */
    const val MIN_PASSWORD = 8

    private val EMAIL = Regex("""[^\s@]+@[^\s@.]+(\.[^\s@.]+)+""")

    /** What to fix in a typed email address, or null when it looks right. */
    fun emailProblem(email: String): String? = when {
        email.isBlank() -> "Enter your email"
        !EMAIL.matches(email.trim()) -> "Check the email address"
        else -> null
    }

    /** What to fix in a new password, or null when it is fine. */
    fun newPasswordProblem(password: String): String? = when {
        password.isBlank() -> "Choose a password"
        password.length < MIN_PASSWORD -> "Use at least $MIN_PASSWORD characters"
        else -> null
    }

    /** What to tell the person for a Firebase error code (ERROR_...). */
    fun message(code: String): String = when (code) {
        "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_LOGIN_CREDENTIALS", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" ->
            "That email and password don’t match. If you signed up with Google, use Continue with Google."
        "ERROR_EMAIL_ALREADY_IN_USE" ->
            "This email already has an account. Sign in instead, or use Continue with Google if that’s how you signed up."
        "ERROR_INVALID_EMAIL" -> "Check the email address"
        "ERROR_WEAK_PASSWORD", "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS" -> "Use at least $MIN_PASSWORD characters for the password"
        "ERROR_USER_DISABLED" -> "This account has been turned off. Write to contact@spacecuriosity.com"
        "ERROR_USER_MISMATCH" -> "That’s a different account from the one you’re signed in with"
        else -> "Something went wrong. Try again. (${code.removePrefix("ERROR_").lowercase()})"
    }
}

/** Email and password sign-in. Firebase keeps the password (scrambled); the app never stores it. */
object EmailAuth {
    /** Creates the account and sends the "confirm your email" message. The app opens once the email is confirmed. */
    suspend fun create(email: String, password: String): Result<Unit> = attempt {
        Firebase.auth.useAppLanguage()
        val user = Firebase.auth.createUserWithEmailAndPassword(email.trim(), password).await().user ?: error("No account")
        // the account exists even if this message fails to go out; the next screen can send it again
        runCatching { user.sendEmailVerification().await() }
    }

    suspend fun signIn(email: String, password: String): Result<Unit> = attempt {
        Firebase.auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun resendConfirmation(): Result<Unit> = attempt {
        val user = Firebase.auth.currentUser ?: error("Not signed in")
        user.sendEmailVerification().await()
    }

    /** Emails a link to choose a new password. An unknown address is not reported, so nobody can test who has an account. */
    suspend fun sendReset(email: String): Result<Unit> = attempt {
        Firebase.auth.useAppLanguage()
        try {
            Firebase.auth.sendPasswordResetEmail(email.trim()).await()
        } catch (e: FirebaseAuthException) {
            if (e.errorCode != "ERROR_USER_NOT_FOUND") throw e
        }
    }

    /** Asks Firebase whether the email has been confirmed since; true when the app can open. */
    suspend fun checkConfirmed(): Result<Boolean> = attempt {
        val user = Firebase.auth.currentUser ?: error("Not signed in")
        user.reload().await()
        val ok = Auth.ready(Firebase.auth.currentUser) != null
        if (ok) Auth.refresh()
        ok
    }

    /**
     * Leaves an account whose email was never confirmed, e.g. after a typo. It is removed rather than left behind:
     * nothing can be saved to it before it is confirmed, so there is nothing to lose.
     */
    suspend fun startOver() {
        val user = Firebase.auth.currentUser
        if (user != null && Auth.ready(user) == null) runCatching { user.delete().await() }
        Firebase.auth.signOut()
    }

    fun describe(t: Throwable): String = when (t) {
        is FirebaseNetworkException -> "No internet connection. Check it and try again."
        is FirebaseTooManyRequestsException -> "Too many tries. Wait a few minutes and try again."
        is FirebaseAuthException -> EmailRules.message(t.errorCode)
        else -> "Something went wrong. Try again."
    }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
