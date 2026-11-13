package app.hopcrumb.core.designsystem.brand

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import io.github.alexzhirkevich.compottie.Compottie
import io.github.alexzhirkevich.compottie.LottieClipSpec
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.animateLottieCompositionAsState
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter

/**
 * The animated Hopcrumb bird (branding/mascot). Files live in `composeResources/files/mascot/`.
 *
 * @property stillFrame the frame shown under reduced motion (README §5).
 */
enum class MascotState(
    val file: String,
    val frames: Int,
    val loops: Boolean,
    val stillFrame: Int,
    val aspect: Float = 900f / 700f,
) {
    Idle("idle", 120, true, 0),
    Hop("hop", 96, false, 95),
    Wave("wave", 60, false, 34),
    Thinking("thinking", 60, true, 0),
    Celebrate("celebrate", 45, false, 31),
    Focus("focus", 240, true, 0),
    Sleepy("sleepy", 180, true, 0),
    Hello("hello", 48, false, 47),
    Peck("peck", 36, false, 11),
    Loader("loader", 36, true, 0, 420f / 350f),
    LoaderInk("loader-ink", 36, true, 0, 420f / 350f),
}

/** Frames 0–18 of `celebrate`: the short hop for a done step (≤ 600 ms). */
val CelebrateStepClip: LottieClipSpec = LottieClipSpec.Frame(min = 0, max = 18)

/**
 * Plays one mascot state. The bird is decoration: no content description; the text beside it carries the meaning.
 *
 * Rules (branding/mascot/README §3): under reduced motion it shows [MascotState.stillFrame]; loops play
 * [iterations] times (default 3, then hold frame 0) unless the caller passes [Compottie.IterateForever] for states
 * that stand for running work (thinking, loader, peck) or barely move (sleepy, focus).
 */
@Composable
fun Mascot(
    state: MascotState,
    modifier: Modifier = Modifier,
    still: Boolean = HopcrumbTheme.reducedMotion,
    iterations: Int = if (state.loops) 3 else 1,
    clip: LottieClipSpec? = null,
    isPlaying: Boolean = true,
    onFinished: () -> Unit = {},
) {
    val composition by rememberLottieComposition(state) {
        LottieCompositionSpec.JsonString(Res.readBytes("files/mascot/${state.file}.json").decodeToString())
    }
    val progress = animateLottieCompositionAsState(
        composition = composition,
        isPlaying = isPlaying && !still,
        iterations = iterations,
        clipSpec = clip,
        useCompositionFrameRate = true,
    )
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(progress.isAtEnd, composition) {
        if (composition != null && progress.isAtEnd && !still) finished()
    }
    Image(
        painter = rememberLottiePainter(
            composition = composition,
            progress = { if (still) state.stillFrame / state.frames.toFloat() else progress.progress },
        ),
        contentDescription = null,
        modifier = modifier.aspectRatio(state.aspect),
    )
}

/** Cross-fades (120 ms) between mascot states; cuts instantly under reduced motion. */
@Composable
fun MascotSwitcher(
    state: MascotState,
    modifier: Modifier = Modifier,
    iterations: (MascotState) -> Int = { if (it.loops) 3 else 1 },
    onFinished: (MascotState) -> Unit = {},
) {
    Crossfade(
        targetState = state,
        animationSpec = if (HopcrumbTheme.reducedMotion) snap() else tween(120),
        label = "mascot",
    ) { s ->
        Mascot(state = s, modifier = modifier, iterations = iterations(s), onFinished = { onFinished(s) })
    }
}

/** Loops while work runs: `Compottie.IterateForever`. */
const val MascotForever: Int = Compottie.IterateForever
