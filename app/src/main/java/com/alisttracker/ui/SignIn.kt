package com.alisttracker.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alisttracker.data.Auth
import kotlinx.coroutines.launch

const val PRIVACY_URL = "https://apps.spacecuriosity.com/a-list-tracker/privacy/"

/** Shown when nobody is signed in (first start after the update, and after signing out). */
@Composable
fun SignInScreen() {
    val activity = LocalContext.current as Activity
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    MaterialTheme(colorScheme = darkColorScheme(primary = Red, onPrimary = Color.White, background = Color(0xFF0B0B12), onBackground = Color.White,
        surface = Color(0xFF14141F), onSurface = Color.White)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(GradientPresets[0].colors)).safeDrawingPadding()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.weight(1f).height(32.dp))
                Box(Modifier.size(88.dp).clip(RoundedCornerShape(24.dp)).background(Red), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Theaters, null, tint = Color.White, modifier = Modifier.size(46.dp))
                }
                Spacer(Modifier.height(24.dp))
                Text("A-List Tracker", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                Text(
                    "Sign in to keep your movies safe in your own Google account and see them on every phone you use. Your visits already on this phone are kept.",
                    fontSize = 15.sp, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center, lineHeight = 21.sp
                )
                Spacer(Modifier.height(32.dp))
                Button(
                    onClick = {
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
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1B1B1F))
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Color(0xFF1B1B1F))
                    else Text("Continue with Google", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                error?.let {
                    Spacer(Modifier.height(14.dp))
                    Text(it, color = Color(0xFFFFB4AB), fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "Only you can see your data. It is stored in your account, and there are no ads or analytics.",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f), textAlign = TextAlign.Center, lineHeight = 17.sp
                )
                TextButton(onClick = { uriHandler.openUri(PRIVACY_URL) }) { Text("Privacy policy", color = Color.White.copy(alpha = 0.85f)) }
                Spacer(Modifier.weight(1f).height(24.dp))
            }
        }
    }
}
