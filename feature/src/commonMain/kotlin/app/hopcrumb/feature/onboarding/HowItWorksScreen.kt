package app.hopcrumb.feature.onboarding

import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.heading
import app.hopcrumb.core.designsystem.resources.onboarding_helper_highlight
import app.hopcrumb.core.designsystem.resources.onboarding_helper_highlight_sub

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.Mascot
import app.hopcrumb.core.designsystem.brand.MascotForever
import app.hopcrumb.core.designsystem.brand.MascotState
import app.hopcrumb.core.designsystem.brand.MascotSwitcher
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.NoticeCard
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SwitchRow
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.designsystem.theme.motionSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.hopcrumb.feature.common.HelperDownloadProgress
import app.hopcrumb.feature.common.HelperDownloadUi
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * O2 How your steps get written, as a small explainer: the onboarding crumb progress (2 of 3), three crumbs that
 * rise like stairs (dump it, tiny steps, one at a time) with the bird hopping up them and waving at the top, then a
 * card with exactly one AC-F1-3 variant, the download offer (AC-F1-5) and notices. The buttons never wait for the
 * animation.
 * Test tags: `how_it_works_screen`, `how_it_works_back_button`, `how_it_works_skip_button`, `how_it_works_detecting`,
 * `how_it_works_variant_text`, `how_it_works_offer`, `how_it_works_wifi_switch`, `how_it_works_notice`,
 * `how_it_works_continue_button`, `how_it_works_set_up_button`, `how_it_works_not_now_button`,
 * `how_it_works_download_button`, `how_it_works_templates_button`.
 */
@Composable
fun HowItWorksScreen(state: HowItWorksUiState, onEvent: (HowItWorksEvent) -> Unit, modifier: Modifier = Modifier) {
    OnboardingFrame(
        tag = "how_it_works_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_how_it_works),
                onBack = { onEvent(HowItWorksEvent.Back) },
                tagPrefix = "how_it_works",
            ) {
                if (!state.fromSettings) {
                    TertiaryButton(
                        text = stringResource(Res.string.action_skip),
                        onClick = { onEvent(HowItWorksEvent.Skip) },
                        modifier = Modifier.testTag("how_it_works_skip_button"),
                    )
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .animateContentSize(motionSpec(spring(stiffness = Spring.StiffnessMediumLow))),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HowItWorksButtons(state, onEvent)
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!state.fromSettings) StepProgress()
            CrumbStairs()
            VariantCard(state)
            val offer = state.offer
            if (state.variant == HowItWorksVariant.LOCAL_ELIGIBLE && offer != null && state.notice == null) {
                OfferCard(offer, state.download, onEvent, Modifier.enterStagger(0), highlighted = state.highlightHelper)
            }
            when (val notice = state.notice) {
                HowItWorksNotice.NoNetwork -> NoticeCard(
                    text = stringResource(Res.string.onboarding_no_network),
                    tag = "how_it_works_notice",
                    modifier = Modifier.enterStagger(0),
                )
                is HowItWorksNotice.NoSpace -> NoticeCard(
                    text = stringResource(Res.string.onboarding_no_space, notice.neededMb.toString()),
                    tag = "how_it_works_notice",
                    modifier = Modifier.enterStagger(0),
                )
                null -> Unit
            }
        }
    }
}

/** The crumb progress fills its second crumb shortly after O2 slides in, continuing the count from O1. */
@Composable
private fun StepProgress() {
    var filled by remember { mutableIntStateOf(1) }
    LaunchedEffect(Unit) {
        delay(280)
        filled = 2
    }
    OnboardingProgress(filled = filled, label = 2)
}

private val BlockHeights = listOf(52.dp, 80.dp, 108.dp)
private val BlockTilts = listOf(-4f, 3f, -2f)
private val StairsHeight = 184.dp
private val BirdWidth = 76.dp

/**
 * The illustration: three Butter crumbs rise like stairs, numbered 1–3, joined by dotted hop arcs, each labelled
 * underneath. The bird hops from the first crumb to the third and waves. Decoration plus the labels (which are
 * read as one sentence by screen readers). Under reduced motion everything is shown at rest, bird on top.
 */
@Composable
private fun CrumbStairs(modifier: Modifier = Modifier) {
    val reduced = HopcrumbTheme.reducedMotion
    val blocks = remember { List(3) { Animatable(if (reduced) 1f else 0f) } }
    val hop = remember { Animatable(if (reduced) 2f else 0f) }
    var landed by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) {
        if (reduced) return@LaunchedEffect
        blocks.forEachIndexed { i, block ->
            launch {
                delay(140L + i * 120L)
                block.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
            }
        }
        delay(820)
        for (target in 1..2) {
            hop.animateTo(target.toFloat(), tween(460, easing = Motion.Standard))
            delay(140)
        }
        landed = true
    }
    val labels = listOf(
        stringResource(Res.string.onboarding_how_step_dump),
        stringResource(Res.string.onboarding_how_step_tiny),
        stringResource(Res.string.onboarding_how_step_focus),
    )
    val spoken = labels.mapIndexed { i, label -> "${i + 1}. $label" }.joinToString(", ")
    val arcColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    Column(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(StairsHeight)) {
            val density = LocalDensity.current
            val colW = maxWidth / 3
            val blockW = minOf(colW - Spacing.lg, 88.dp)
            // Dotted hop arcs between the tops of the crumbs.
            Canvas(Modifier.fillMaxSize()) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx()))
                for (i in 0 until 2) {
                    val a = blocks[i + 1].value.coerceIn(0f, 1f)
                    if (a <= 0f) continue
                    val x0 = colW.toPx() * (i + 0.5f) + blockW.toPx() * 0.22f
                    val y0 = size.height - BlockHeights[i].toPx() - 6.dp.toPx()
                    val x1 = colW.toPx() * (i + 1.5f) - blockW.toPx() * 0.22f
                    val y1 = size.height - BlockHeights[i + 1].toPx() - 6.dp.toPx()
                    val path = Path().apply {
                        moveTo(x0, y0)
                        quadraticTo((x0 + x1) / 2f, minOf(y0, y1) - 34.dp.toPx(), x1, y1)
                    }
                    drawPath(path, arcColor.copy(alpha = arcColor.alpha * a), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
                }
            }
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
                for (i in 0 until 3) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) {
                        StairBlock(number = i + 1, height = BlockHeights[i], width = blockW, tilt = BlockTilts[i]) {
                            blocks[i].value
                        }
                    }
                }
            }
            // The bird: stands on crumb 1, hops along the arcs to crumb 3.
            val birdH = BirdWidth * (700f / 900f)
            Box(
                Modifier
                    .width(BirdWidth)
                    .offset {
                        val p = hop.value.coerceIn(0f, 2f)
                        val seg = p.toInt().coerceAtMost(1)
                        val f = p - seg
                        val cx = with(density) { lerp(colW.toPx() * (seg + 0.5f), colW.toPx() * (seg + 1.5f), f) }
                        val topA = with(density) { StairsHeight.toPx() - BlockHeights[seg].toPx() }
                        val topB = with(density) { StairsHeight.toPx() - BlockHeights[seg + 1].toPx() }
                        val lift = with(density) { 30.dp.toPx() } * sin(PI * f).toFloat()
                        val feet = with(density) { birdH.toPx() - 6.dp.toPx() }
                        val x = cx - with(density) { BirdWidth.toPx() } / 2f
                        val y = lerp(topA, topB, f) - lift - feet
                        IntOffset(x.roundToInt(), y.roundToInt())
                    }
                    .graphicsLayer { alpha = blocks[0].value.coerceIn(0f, 1f) },
            ) {
                MascotSwitcher(
                    state = if (landed) MascotState.Wave else MascotState.Idle,
                    modifier = Modifier.width(BirdWidth),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
            labels.forEachIndexed { i, label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = Spacing.xs).enterStagger(i + 1),
                )
            }
        }
    }
}

/** One Butter crumb of the stairs with its number; grows up from its base with a springy overshoot. */
@Composable
private fun StairBlock(number: Int, height: androidx.compose.ui.unit.Dp, width: androidx.compose.ui.unit.Dp, tilt: Float, progress: () -> Float) {
    val ext = HopcrumbTheme.extendedColors
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .graphicsLayer {
                val p = progress()
                transformOrigin = TransformOrigin(0.5f, 1f)
                scaleY = p.coerceAtLeast(0f)
                scaleX = (0.6f + 0.4f * p).coerceAtLeast(0f)
                alpha = (p * 2f).coerceIn(0f, 1f)
                rotationZ = tilt
            }
            .background(ext.crumb, RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = number.toString(),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = ext.onCrumb,
        )
    }
}

/** The card that says who writes the steps on this phone: "Checking…" with the loader, then one variant. */
@Composable
private fun VariantCard(state: HowItWorksUiState) {
    val reduced = HopcrumbTheme.reducedMotion
    OnboardingCard(Modifier.enterStagger(4)) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                CrumbBullet(size = 12.dp, tilt = -8f)
                Text(
                    text = stringResource(Res.string.onboarding_how_eyebrow),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            AnimatedContent(
                targetState = state.variant,
                transitionSpec = {
                    if (reduced) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(tween(Motion.MEDIUM, delayMillis = 90)) + slideInVertically(tween(Motion.MEDIUM, easing = Motion.EmphasizedDecelerate)) { it / 5 }) togetherWith
                            fadeOut(tween(Motion.SHORT))
                    }
                },
                label = "variant",
            ) { variant ->
                if (variant == HowItWorksVariant.DETECTING) {
                    Row(
                        modifier = Modifier.fillMaxWidth().testTag("how_it_works_detecting")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        // The loader runs only while detection runs (mascot README §3) and never without its text.
                        Mascot(
                            state = if (HopcrumbTheme.extendedColors.isDark) MascotState.Loader else MascotState.LoaderInk,
                            iterations = MascotForever,
                            modifier = Modifier.width(48.dp),
                        )
                        Paragraph(stringResource(Res.string.onboarding_detecting), modifier = Modifier.weight(1f))
                    }
                } else {
                    Text(
                        text = variantText(variant, state.offer),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().testTag("how_it_works_variant_text"),
                    )
                }
            }
        }
    }
}

/** The helper download offer (AC-F1-5), as a card. */
@Composable
private fun OfferCard(
    offer: HelperOffer,
    download: HelperDownloadUi?,
    onEvent: (HowItWorksEvent) -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    // From the O1b preview: scrolled into view, a Coral outline, a soft glow that breathes twice (none with reduced
    // motion) and a "Download your helper" heading. The two buttons below stay as they are (AC-F1-4).
    val bringIntoView = remember { BringIntoViewRequester() }
    val reduced = HopcrumbTheme.reducedMotion
    val glow = remember { Animatable(0f) }
    LaunchedEffect(highlighted) {
        if (!highlighted) return@LaunchedEffect
        delay(350)
        bringIntoView.bringIntoView()
        if (!reduced) repeat(2) {
            glow.animateTo(1f, tween(650))
            glow.animateTo(0.35f, tween(650))
        } else {
            glow.snapTo(0.35f)
        }
    }
    val coral = HopcrumbTheme.extendedColors.timerRing
    val highlight = if (highlighted) {
        Modifier
            .bringIntoViewRequester(bringIntoView)
            .drawBehind {
                val spread = 10.dp.toPx() * glow.value
                drawRoundRect(
                    color = coral.copy(alpha = 0.22f * glow.value),
                    topLeft = androidx.compose.ui.geometry.Offset(-spread, -spread),
                    size = androidx.compose.ui.geometry.Size(size.width + spread * 2, size.height + spread * 2),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(28.dp.toPx() + spread),
                )
            }
            .border(2.dp, coral, MaterialTheme.shapes.large)
            .testTag("how_it_works_offer_highlight")
    } else {
        Modifier
    }
    OnboardingCard(modifier.then(highlight).testTag("how_it_works_offer")) {
        if (highlighted && download == null) {
            Column(Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(Res.string.onboarding_helper_highlight),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(Res.string.onboarding_helper_highlight_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (download != null) {
            // Reopened from Settings while the helper downloads: show where it is instead of the offer.
            HelperDownloadProgress(
                ui = download,
                tagPrefix = "how_it_works",
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
            )
            return@OnboardingCard
        }
        Column(Modifier.padding(vertical = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Paragraph(
                stringResource(Res.string.onboarding_offer_size, offer.sizeMb.toString()),
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
            Paragraph(
                stringResource(Res.string.onboarding_offer_space, offer.freeSpaceNeededMb.toString()),
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
            SwitchRow(
                title = stringResource(Res.string.onboarding_offer_wifi),
                checked = offer.wifiOnly,
                onCheckedChange = { onEvent(HowItWorksEvent.WifiOnlyChanged(it)) },
                modifier = Modifier.testTag("how_it_works_wifi_switch"),
            )
            Paragraph(
                stringResource(Res.string.onboarding_offer_one_way),
                muted = true,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
        }
    }
}

@Composable
private fun variantText(variant: HowItWorksVariant, offer: HelperOffer?): String = when (variant) {
    HowItWorksVariant.PLATFORM_AVAILABLE -> stringResource(Res.string.onboarding_variant_platform)
    HowItWorksVariant.PLATFORM_NEEDS_SETUP -> stringResource(Res.string.onboarding_variant_needs_setup)
    HowItWorksVariant.LOCAL_ELIGIBLE -> stringResource(Res.string.onboarding_variant_local, (offer?.sizeMb ?: 0).toString())
    HowItWorksVariant.NONE, HowItWorksVariant.DETECTING -> stringResource(Res.string.onboarding_variant_none)
}

@Composable
private fun HowItWorksButtons(state: HowItWorksUiState, onEvent: (HowItWorksEvent) -> Unit) {
    val continueButton = @Composable {
        PrimaryButton(
            text = stringResource(Res.string.action_continue),
            onClick = { onEvent(HowItWorksEvent.Continue) },
            enabled = state.variant != HowItWorksVariant.DETECTING,
            modifier = Modifier.testTag("how_it_works_continue_button"),
        )
    }
    if (state.notice != null || state.download != null) {
        continueButton()
        return
    }
    when (state.variant) {
        HowItWorksVariant.DETECTING, HowItWorksVariant.PLATFORM_AVAILABLE, HowItWorksVariant.NONE -> continueButton()
        HowItWorksVariant.PLATFORM_NEEDS_SETUP -> {
            PrimaryButton(
                text = stringResource(Res.string.onboarding_set_it_up),
                onClick = { onEvent(HowItWorksEvent.SetUp) },
                modifier = Modifier.testTag("how_it_works_set_up_button"),
            )
            TertiaryButton(
                text = stringResource(Res.string.onboarding_not_now),
                onClick = { onEvent(HowItWorksEvent.NotNow) },
                modifier = Modifier.fillMaxWidth().testTag("how_it_works_not_now_button"),
            )
        }
        // AC-F1-4: equal size and weight, neither pre-selected.
        HowItWorksVariant.LOCAL_ELIGIBLE -> {
            SecondaryButton(
                text = stringResource(Res.string.onboarding_download_helper),
                onClick = { onEvent(HowItWorksEvent.DownloadHelper) },
                minHeight = Sizes.primaryButtonHeight,
                modifier = Modifier.fillMaxWidth().testTag("how_it_works_download_button"),
            )
            SecondaryButton(
                text = stringResource(Res.string.onboarding_use_templates),
                onClick = { onEvent(HowItWorksEvent.UseTemplates) },
                minHeight = Sizes.primaryButtonHeight,
                modifier = Modifier.fillMaxWidth().testTag("how_it_works_templates_button"),
            )
        }
    }
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction
