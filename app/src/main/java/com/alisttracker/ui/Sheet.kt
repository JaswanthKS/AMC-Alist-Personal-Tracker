package com.alisttracker.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Material 3 motion: sheets come in with the emphasized decelerate curve and leave with the accelerate one. */
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * An invisible resting place for the cursor. When a menu or dialog closes, Android gives focus to the first thing on
 * the screen that takes it, which used to be a text box (Movie in Log a visit), so the form jumped there and the
 * keyboard opened. Put this first on the screen and nothing jumps.
 */
@Composable
internal fun FocusRest() = Box(Modifier.size(1.dp).clearAndSetSemantics { }.focusable())

/** Slides the sheet away, then runs the given action (dismiss, save, show results). */
typealias CloseSheet = (then: () -> Unit) -> Unit

/**
 * A Material 3 bottom sheet drawn inside the app's own window, over a scrim.
 *
 * It is not a Dialog on purpose: on this Compose version a full-screen Dialog was measured taller than
 * the screen, which pushed the pinned Save button below the bottom edge, and the keyboard both panned
 * the window and padded it, so the form jumped twice. Inside the app window the system and keyboard
 * insets are exact.
 *
 * [header] sits under the drag handle (or at the top of a full-height sheet); [content] fills the rest.
 * Both get a [CloseSheet] so a button can slide the sheet away before it acts.
 */
@Composable
internal fun SheetOverlay(
    onDismiss: () -> Unit,
    fullHeight: Boolean = false,
    dismissOnScrimTap: Boolean = true,
    dragToDismiss: Boolean = true,
    header: @Composable RowScope.(close: CloseSheet) -> Unit,
    content: @Composable ColumnScope.(close: CloseSheet) -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }   // 0 = off screen, 1 = fully up
    var drag by remember { mutableFloatStateOf(0f) }   // how far a finger has pulled the sheet down
    var closing by remember { mutableStateOf(false) }
    val close: CloseSheet = remember {
        { then: () -> Unit ->
            if (!closing) {
                closing = true
                scope.launch {
                    progress.animateTo(0f, tween(220, easing = EmphasizedAccelerate))
                    then()
                }
            }
        }
    }
    // a box being typed in behind this sheet lets go, so its keyboard doesn't stay up over the sheet
    val focus = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.clearFocus() }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(380, easing = EmphasizedDecelerate)) }
    BackHandler { close(dismiss) }

    // While a sheet is up, the keyboard only reports its height (no window pan), so imePadding alone moves the form.
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val old = window?.attributes?.softInputMode
        @Suppress("DEPRECATION")
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        onDispose { if (window != null && old != null) window.setSoftInputMode(old) }
    }

    val density = LocalDensity.current
    val dragState = rememberDraggableState { dy -> drag = (drag + dy).coerceAtLeast(0f) }
    val dragHandle = if (dragToDismiss && !fullHeight) Modifier.draggable(
        state = dragState,
        orientation = Orientation.Vertical,
        onDragStopped = { velocity ->
            if (drag > with(density) { 96.dp.toPx() } || velocity > 1400f) close(dismiss)
            else animate(drag, 0f) { value, _ -> drag = value }
        },
    ) else Modifier

    Box(Modifier.fillMaxSize()) {
        // the scrim: dims the app and keeps its taps away from what is underneath
        Box(
            Modifier.fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = 0.5f * progress.value) }
                .pointerInput(dismissOnScrimTap) { detectTapGestures { if (dismissOnScrimTap) close(dismiss) } }
        )
        Column(
            Modifier.align(Alignment.BottomCenter)
                .then(if (fullHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .statusBarsPadding()
                .padding(top = if (fullHeight) 12.dp else 48.dp)
                // read in the draw layer only, so the slide and the drag never recompose the form
                .graphicsLayer { translationY = (1f - progress.value) * size.height + drag }
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(T.containerLow)
                .pointerInput(Unit) { detectTapGestures { } }   // a tap on the sheet's background stays on the sheet
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(dragHandle) {
                if (dragToDismiss && !fullHeight) {
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(width = 32.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(Muted.copy(alpha = 0.5f)))
                    }
                } else Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { header(close) }
            }
            content(close)
        }
    }
}
