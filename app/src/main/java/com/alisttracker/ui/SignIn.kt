package com.alisttracker.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.alisttracker.data.Auth
import com.alisttracker.data.EmailAuth
import com.alisttracker.data.EmailRules
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val PRIVACY_URL = "https://apps.spacecuriosity.com/a-list-tracker/privacy/"

/** What the sign-in screen is showing. */
private enum class Step { Start, SignIn, Create, Forgot }

private val White80 = Color.White.copy(alpha = 0.8f)
/** The blue behind the sign-in page, the same in both looks. */
private val SignInBlue = listOf(Color(0xFF1E78C2), Color(0xFF0B2F52), Color(0xFF081426))
private val ErrorPink = Color(0xFFFFB4AB)


/** Shown when nobody is signed in, and while a new email account still has to be confirmed. */
@Composable
fun SignInScreen() {
    val unconfirmed by Auth.unconfirmed.collectAsState(Auth.unconfirmedEmail())
    var step by rememberSaveable { mutableStateOf(Step.Start) }
    var email by rememberSaveable { mutableStateOf("") }

    MaterialTheme(colorScheme = darkColorScheme(primary = BrightRed, onPrimary = Color.White, background = Color(0xFF0B0B12), onBackground = Color.White,
        surface = Color(0xFF14141F), onSurface = Color.White, onSurfaceVariant = Color.White.copy(alpha = 0.75f), outline = Color.White.copy(alpha = 0.4f),
        error = ErrorPink)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(SignInBlue)).safeDrawingPadding()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.weight(1f).height(32.dp))
                val waiting = unconfirmed
                if (waiting != null) ConfirmEmail(waiting) { step = Step.Create }
                else when (step) {
                    Step.Start -> StartStep { step = Step.SignIn }
                    else -> {
                        BackHandler { step = if (step == Step.SignIn) Step.Start else Step.SignIn }
                        // a fresh form for each step, so an old error or password never carries over
                        key(step) { EmailForm(step, email, { email = it }) { step = it } }
                    }
                }
                Spacer(Modifier.weight(1f).height(24.dp))
            }
        }
    }
}

@Composable
private fun Badge(icon: ImageVector) {
    Box(Modifier.size(88.dp).clip(RoundedCornerShape(24.dp)).background(BrightRed), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(46.dp))
    }
}

/** The app's name and the ways in: Google or an email. */
@Composable
private fun StartStep(onEmail: () -> Unit) {
    val activity = LocalContext.current as Activity
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Badge(Icons.Default.Theaters)
    Spacer(Modifier.height(24.dp))
    Text("A-List Tracker", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
    Spacer(Modifier.height(10.dp))
    Text(
        "Sign in to keep your movies safe in your own account and see them on every phone you use. Your visits already on this phone are kept.",
        fontSize = 15.sp, color = White80, textAlign = TextAlign.Center, lineHeight = 21.sp
    )
    Spacer(Modifier.height(32.dp))
    BigButton("Continue with Google", busy) {
        error = null; busy = true
        scope.launch {
            Auth.signIn(activity).onFailure { t ->
                if (!Auth.cancelled(t)) {
                    val (msg, code) = Auth.describeFailure(t)
                    error = "$msg ($code)"
                }
            }
            busy = false
        }
    }
    Spacer(Modifier.height(12.dp))
    OutlinedButton(
        onClick = onEmail, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
    ) { Text("Continue with email", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    ErrorText(error)
    Spacer(Modifier.height(18.dp))
    Text(
        "Your movies are private to your account, and there are no ads or analytics.",
        fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f), textAlign = TextAlign.Center, lineHeight = 17.sp
    )
    TextButton(onClick = { uriHandler.openUri(PRIVACY_URL) }) { Text("Privacy policy", color = Color.White.copy(alpha = 0.85f)) }
}

/** Sign in, create an account, or ask for a password reset link: the same form with different fields. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun EmailForm(step: Step, email: String, onEmail: (String) -> Unit, go: (Step) -> Unit) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sentTo by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy) return
        val problem = EmailRules.emailProblem(email) ?: when (step) {
            Step.Create -> EmailRules.newPasswordProblem(password)
            Step.SignIn -> if (password.isEmpty()) "Enter your password" else null
            else -> null
        }
        error = problem
        if (problem != null) return
        busy = true
        scope.launch {
            val result = when (step) {
                Step.Create -> EmailAuth.create(email, password)
                Step.Forgot -> EmailAuth.sendReset(email).onSuccess { sentTo = email.trim() }
                else -> EmailAuth.signIn(email, password)
            }
            result.onFailure { error = EmailAuth.describe(it) }
            busy = false
        }
    }

    Text(when (step) { Step.Create -> "Create your account"; Step.Forgot -> "Reset your password"; else -> "Sign in with email" },
        fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    Text(when (step) {
        Step.Create -> "We’ll email you a link to confirm the address."
        Step.Forgot -> "Enter your email and we’ll send you a link to choose a new password."
        else -> "Use the email and password you signed up with."
    }, fontSize = 14.sp, color = White80, textAlign = TextAlign.Center)
    Spacer(Modifier.height(24.dp))

    OutlinedTextField(
        email, { onEmail(it.take(200)); error = null; sentTo = null }, label = { Text("Email") }, singleLine = true, enabled = !busy,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email,
            imeAction = if (step == Step.Forgot) ImeAction.Done else ImeAction.Next),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().autofill(AutofillType.EmailAddress) { onEmail(it) }
    )
    if (step != Step.Forgot) {
        Spacer(Modifier.height(10.dp))
        PasswordField(
            password, { password = it; error = null }, "Password", Modifier.fillMaxWidth(), enabled = !busy,
            isNew = step == Step.Create, hint = if (step == Step.Create) "At least ${EmailRules.MIN_PASSWORD} characters" else null, onDone = { submit() })
    }
    ErrorText(error)
    sentTo?.let {
        Spacer(Modifier.height(14.dp))
        Text("If $it has an account, a link is on its way. Check your spam folder too, then come back and sign in.",
            fontSize = 14.sp, color = Color.White, textAlign = TextAlign.Center, lineHeight = 20.sp)
    }
    Spacer(Modifier.height(20.dp))
    BigButton(when (step) { Step.Create -> "Create account"; Step.Forgot -> if (sentTo == null) "Send link" else "Send again"; else -> "Sign in" }, busy) { submit() }
    Spacer(Modifier.height(8.dp))
    when (step) {
        Step.SignIn -> {
            LinkButton("Forgot password?", !busy) { go(Step.Forgot) }
            LinkButton("New here? Create an account", !busy) { go(Step.Create) }
        }
        Step.Create -> LinkButton("Already have an account? Sign in", !busy) { go(Step.SignIn) }
        else -> LinkButton("Back to sign in", !busy) { go(Step.SignIn) }
    }
    LinkButton("Other ways to sign in", !busy) { go(Step.Start) }
}

/** After creating an account: waits for the link in the email. Checks by itself when the person comes back to the app. */
@Composable
private fun ConfirmEmail(email: String, onStartOver: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableIntStateOf(30) }   // seconds until the message can be sent again
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait-- } }

    fun check(quiet: Boolean) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            EmailAuth.checkConfirmed()
                .onSuccess { ok -> if (!ok && !quiet) error = "Not confirmed yet. Tap the link in the email, then try again." }
                .onFailure { if (!quiet) error = EmailAuth.describe(it) }
            busy = false
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { check(quiet = true) }

    Badge(Icons.Default.MarkEmailUnread)
    Spacer(Modifier.height(24.dp))
    Text("Confirm your email", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
    Spacer(Modifier.height(10.dp))
    Text("We sent a link to $email. Tap it, then come back here. If you can’t find it, check your spam folder.",
        fontSize = 15.sp, color = White80, textAlign = TextAlign.Center, lineHeight = 21.sp)
    ErrorText(error)
    note?.let {
        Spacer(Modifier.height(14.dp))
        Text(it, fontSize = 13.sp, color = Color.White, textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(24.dp))
    BigButton("I’ve confirmed it", busy) { note = null; check(quiet = false) }
    Spacer(Modifier.height(8.dp))
    LinkButton(if (wait > 0) "Send again in ${wait}s" else "Send the email again", wait == 0 && !busy) {
        busy = true; error = null; note = null
        scope.launch {
            EmailAuth.resendConfirmation().onSuccess { note = "Sent again to $email"; wait = 60 }.onFailure { error = EmailAuth.describe(it) }
            busy = false
        }
    }
    LinkButton("Use a different email", !busy) {
        busy = true
        scope.launch { onStartOver(); EmailAuth.startOver() }
    }
}

/** A password box with a show/hide eye, used here and when deleting an account. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PasswordField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    enabled: Boolean = true, isNew: Boolean = false, hint: String? = null, onDone: () -> Unit = {}
) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, { onChange(it.take(200)) }, label = { Text(label) }, singleLine = true, enabled = enabled,
        supportingText = hint?.let { { Text(it) } },
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (show) "Hide password" else "Show password")
            }
        },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.autofill(if (isNew) AutofillType.NewPassword else AutofillType.Password, onChange)
    )
}

@Composable
private fun BigButton(text: String, busy: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1B1B1F),
            disabledContainerColor = Color.White.copy(alpha = 0.7f), disabledContentColor = Color(0xFF1B1B1F))
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Color(0xFF1B1B1F))
        else Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LinkButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) { Text(text, color = Color.White.copy(alpha = if (enabled) 0.9f else 0.5f)) }
}

@Composable
private fun ErrorText(text: String?) {
    if (text == null) return
    Spacer(Modifier.height(14.dp))
    Text(text, color = ErrorPink, fontSize = 13.sp, textAlign = TextAlign.Center)
}

/** Lets password managers fill this box. */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.autofill(type: AutofillType, onFill: (String) -> Unit): Modifier = composed {
    val service = LocalAutofill.current
    val fill by rememberUpdatedState(onFill)
    val node = remember { AutofillNode(listOf(type), onFill = { fill(it) }) }
    LocalAutofillTree.current += node
    onGloballyPositioned { node.boundingBox = it.boundsInWindow() }
        .onFocusChanged {
            if (node.boundingBox != null) {
                if (it.isFocused) service?.requestAutofillForNode(node) else service?.cancelAutofillForNode(node)
            }
        }
}
