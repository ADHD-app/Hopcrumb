package app.hopcrumb.feature.home

import app.hopcrumb.feature.common.text
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.a11y.exposeTestTagsInWindow
import app.hopcrumb.core.designsystem.brand.BrandBackdrop
import app.hopcrumb.core.designsystem.brand.CrumbTrail
import app.hopcrumb.core.designsystem.brand.HopcrumbMark
import app.hopcrumb.core.designsystem.brand.Mascot
import app.hopcrumb.core.designsystem.brand.MascotForever
import app.hopcrumb.core.designsystem.brand.MascotState
import app.hopcrumb.core.designsystem.brand.MascotSwitcher
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.CircleIconButton
import app.hopcrumb.core.designsystem.component.HopcrumbCard
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.LabeledIconButton
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.NoticeCard
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SheetScaffold
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.component.TintedIcon
import app.hopcrumb.core.designsystem.component.UndoSnackbarHost
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.PillShape
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.designsystem.theme.motionTween
import app.hopcrumb.feature.done.doneSnackbarMessage
import org.jetbrains.compose.resources.stringResource

/**
 * H1 Home (F8): a hero header (greeting + "N done today" butter badge) on the brand backdrop, Now card, sections
 * Ready / To break down / Resting / Done as cards with a crumb-trail progress, a big Coral "Brain dump" pill in the
 * fixed bar, settings icon, one-off cards, empty (mascot) / all-clear (sleepy mascot) / loading (loader mascot) /
 * read-error states, undo snackbar.
 *
 * Row indexes `<i>` count every visible task row top to bottom across Ready, To break down, Resting (when expanded)
 * and Done (when expanded); the Now card is separate.
 * Test tags: `home_screen`, `home_title`, `home_settings_button`, `home_list`, `home_loading`, `home_error`,
 * `home_error_retry_button`, `home_error_export_button`, `home_empty_state`, `home_try_example_button`,
 * `home_all_clear`, `home_unfinished_dump_row`, `home_checkin_card`, `home_checkin_card_action`,
 * `home_checkin_card_secondary_action`, `home_plus_card`, `home_plus_open_button`, `home_plus_dismiss_button`,
 * `home_now_card`, `home_continue_button`, `home_section_ready`, `home_section_to_break_down`,
 * `home_resting_header`, `home_done_header`, `home_task_row_<i>`, `home_break_down_button_<i>`,
 * `home_bring_back_button_<i>`, `home_let_go_button_<i>`, `home_row_menu_<i>`, `home_row_done_<i>`,
 * `home_row_remind_<i>`, `home_row_let_go_<i>`, `home_dump_button`, `home_mic_button`, `home_snackbar`,
 * `home_snackbar_action`, and the helper download card's `home_download_*` (see [HomeDownloadCard]).
 */
@Composable
fun HomeScreen(state: HomeUiState, onEvent: (HomeEvent) -> Unit, modifier: Modifier = Modifier) {
    val ext = HopcrumbTheme.extendedColors
    ScreenScaffold(
        tag = "home_screen",
        modifier = modifier,
        backdrop = { BrandBackdrop(Modifier.fillMaxWidth().height(320.dp)) {} },
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.home_title),
                onBack = null,
                tagPrefix = "home",
                navigationIcon = { HopcrumbMark(Modifier.height(26.dp)) },
                titleStyle = MaterialTheme.typography.headlineSmall,
            ) {
                CircleIconButton(
                    icon = HopcrumbIcons.Schedule,
                    contentDescription = stringResource(Res.string.routines_open_cd),
                    onClick = { onEvent(HomeEvent.OpenRoutines) },
                    modifier = Modifier.testTag("home_routines_button"),
                )
                CircleIconButton(
                    icon = HopcrumbIcons.Settings,
                    contentDescription = stringResource(Res.string.action_settings),
                    onClick = { onEvent(HomeEvent.OpenSettings) },
                    modifier = Modifier.testTag("home_settings_button"),
                )
            }
        },
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                PrimaryButton(
                    text = stringResource(Res.string.action_brain_dump),
                    onClick = { onEvent(HomeEvent.BrainDump) },
                    icon = HopcrumbIcons.Add,
                    minHeight = 60.dp,
                    modifier = Modifier.weight(1f).testTag("home_dump_button"),
                )
                if (state.micAvailable) {
                    CircleIconButton(
                        icon = HopcrumbIcons.Mic,
                        contentDescription = stringResource(Res.string.home_mic_cd),
                        onClick = { onEvent(HomeEvent.BrainDumpByVoice) },
                        containerColor = ext.crumb,
                        contentColor = ext.onCrumb,
                        modifier = Modifier.testTag("home_mic_button"),
                    )
                }
            }
        },
        overlay = {
            val snackbar = state.snackbar
            val message = when (snackbar) {
                is HomeSnackbar.LetGo -> stringResource(Res.string.snackbar_let_go)
                is HomeSnackbar.TaskDone -> doneSnackbarMessage(snackbar.taskTitle, snackbar.lineIndex)
                null -> null
            }
            UndoSnackbarHost(
                message = message,
                messageKey = snackbar?.id,
                actionLabel = stringResource(Res.string.action_undo),
                onAction = { snackbar?.let { onEvent(HomeEvent.SnackbarUndo(it.id)) } },
                onDismissed = { snackbar?.let { onEvent(HomeEvent.SnackbarDismissed(it.id)) } },
                tag = "home_snackbar",
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            // Local-only, opt-in check-in. Hosted here so no navigation or shared file changes are needed.
            if (state.brainWeather.sheetOpen) {
                SheetScaffold(
                    tag = "brainweather_sheet",
                    title = stringResource(Res.string.brainweather_sheet_title),
                    onDismiss = { onEvent(HomeEvent.DismissBrainWeather) },
                ) {
                    BrainWeatherFields(state.brainWeather, onEvent)
                }
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("home_list"),
            contentPadding = PaddingValues(bottom = Spacing.xl),
        ) {
            homeContent(state, onEvent)
        }
    }
}

private fun LazyListScope.homeContent(state: HomeUiState, onEvent: (HomeEvent) -> Unit) {
    item(key = "hero") { HomeHero(doneToday = state.doneTodayCount) }
    // Above the empty / loading / error states: right after onboarding there are no tasks yet, but a download runs.
    state.helperDownload?.let { download ->
        item(key = "helper_download") { HomeDownloadCard(download, onEvent, Modifier.animateItem()) }
    }
    when {
        state.loadError -> {
            item(key = "error") { ReadError(onEvent) }
            return
        }
        state.showLoading -> {
            item(key = "loading") { Loading() }
            return
        }
        state.isEmpty -> {
            item(key = "empty") { Empty(onEvent) }
            return
        }
    }
    if (state.hasUnfinishedDump) {
        item(key = "unfinished") {
            HopcrumbCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter, vertical = Spacing.xs)
                    .enterStagger(0),
                contentPadding = PaddingValues(0.dp),
            ) {
                NavigationRow(
                    title = stringResource(Res.string.home_unfinished_dump),
                    subtitle = stringResource(Res.string.home_unfinished_dump_hint),
                    icon = HopcrumbIcons.Edit,
                    iconContainer = HopcrumbTheme.extendedColors.crumb,
                    onClick = { onEvent(HomeEvent.OpenUnfinishedDump) },
                    modifier = Modifier.testTag("home_unfinished_dump_row"),
                )
            }
        }
    }
    // Research-driven v2: a short local shortlist above the task walls, with a calm one-tap weather check-in.
    // Never shown on the empty / all-clear / loading / error states (those return above, or carry no candidates).
    if (!state.isAllClear) {
        state.whatNow?.let { recommendation ->
            if (!recommendation.isEmpty) {
                item(key = "whatnow") { WhatNowCard(recommendation, onEvent, Modifier.animateItem()) }
                item(key = "brainweather_button") { BrainWeatherButton(state.brainWeather, onEvent, Modifier.animateItem()) }
            }
        }
    }
    when (val card = state.card) {
        HomeCard.DailyCheckInOffer -> item(key = "card_checkin") {
            NoticeCard(
                text = stringResource(Res.string.home_checkin_offer),
                tag = "home_checkin_card",
                actionLabel = stringResource(Res.string.home_checkin_accept),
                onAction = { onEvent(HomeEvent.AcceptDailyCheckIn) },
                secondaryActionLabel = stringResource(Res.string.home_checkin_dismiss),
                onSecondaryAction = { onEvent(HomeEvent.DismissDailyCheckIn) },
                modifier = Modifier.padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
            )
        }
        is HomeCard.Plus -> item(key = "card_plus") { PlusCard(card.priceText, onEvent) }
        null -> Unit
    }
    if (state.isAllClear) {
        item(key = "all_clear") { AllClear() }
    }
    state.now?.let { now ->
        item(key = "now_header") { SectionHeader(text = stringResource(Res.string.home_section_now)) }
        item(key = "now_card") { NowCard(now, onEvent) }
    }

    var rowIndex = 0
    fun section(items: List<HomeTaskItem>, section: HomeSection) {
        val start = rowIndex
        itemsIndexed(items, key = { _, item -> "${section.name}_${item.id.value}" }) { i, item ->
            TaskRow(item = item, section = section, index = start + i, onEvent = onEvent)
        }
        rowIndex += items.size
    }

    // "Today's routines" (docs/plans/ROUTINES.md R7): above Ready, only on days a routine is due; one quiet line
    // once all of today's are done. Never a missed count.
    if (state.todaysRoutines.isNotEmpty() || state.routinesDoneToday > 0) {
        item(key = "routines_header") {
            SectionHeader(
                text = stringResource(Res.string.home_section_routines),
                modifier = Modifier.padding(top = Spacing.sm).testTag("home_section_routines"),
            )
        }
        if (state.todaysRoutines.isEmpty()) {
            item(key = "routines_done") {
                Paragraph(
                    stringResource(Res.string.home_routines_done),
                    muted = true,
                    modifier = Modifier.padding(horizontal = Spacing.screenGutter).testTag("home_routines_done"),
                )
            }
        } else {
            section(state.todaysRoutines, HomeSection.ROUTINES)
        }
    }
    if (state.ready.isNotEmpty()) {
        item(key = "ready_header") {
            SectionHeader(
                text = stringResource(Res.string.home_section_ready),
                modifier = Modifier.padding(top = Spacing.sm).testTag("home_section_ready"),
            )
        }
        section(state.ready, HomeSection.READY)
    }
    if (state.toBreakDown.isNotEmpty()) {
        item(key = "break_down_header") {
            SectionHeader(
                text = stringResource(Res.string.home_section_to_break_down),
                modifier = Modifier.padding(top = Spacing.sm).testTag("home_section_to_break_down"),
            )
        }
        section(state.toBreakDown, HomeSection.TO_BREAK_DOWN)
    }
    if (state.resting.isNotEmpty()) {
        item(key = "resting_header") {
            SectionHeader(
                text = stringResource(Res.string.home_section_resting),
                trailingText = state.resting.size.toString(),
                expanded = state.restingExpanded,
                onToggle = { onEvent(HomeEvent.ToggleResting) },
                expandedLabel = stringResource(Res.string.home_section_expanded),
                collapsedLabel = stringResource(Res.string.home_section_collapsed),
                modifier = Modifier.padding(top = Spacing.sm).testTag("home_resting_header"),
            )
        }
        if (state.restingExpanded) section(state.resting, HomeSection.RESTING)
    }
    if (state.done.isNotEmpty() || state.doneTodayCount > 0) {
        item(key = "done_header") {
            SectionHeader(
                text = stringResource(Res.string.home_section_done),
                trailingText = stringResource(Res.string.home_done_today, state.doneTodayCount.toString()),
                expanded = state.doneExpanded,
                onToggle = { onEvent(HomeEvent.ToggleDone) },
                expandedLabel = stringResource(Res.string.home_section_expanded),
                collapsedLabel = stringResource(Res.string.home_section_collapsed),
                modifier = Modifier.padding(top = Spacing.sm).testTag("home_done_header"),
            )
        }
        if (state.doneExpanded) section(state.done, HomeSection.DONE)
    }
}

/**
 * Hero: a Fredoka greeting, the tagline beside a crumb trail, and the "N done today" butter badge whose number slides
 * up when it changes. The badge pops in the first time it appears. Its spoken label differs from the Done header's
 * "N done today" text, so each says it once.
 */
@Composable
private fun HomeHero(doneToday: Int) {
    Column(
        modifier = Modifier.fillMaxWidth().enterStagger(0)
            .padding(start = Spacing.screenGutter, end = Spacing.screenGutter, top = Spacing.xs, bottom = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            stringResource(Res.string.home_greeting),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CrumbTrail(Modifier.size(width = 30.dp, height = 18.dp), showArcs = false)
            Text(
                stringResource(Res.string.home_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val visible = remember { MutableTransitionState(false) }
        visible.targetState = doneToday > 0
        val reduced = HopcrumbTheme.reducedMotion
        AnimatedVisibility(
            visibleState = visible,
            enter = if (reduced) EnterTransition.None else scaleIn(Motion.bouncy(), initialScale = 0.6f) + fadeIn(),
            exit = if (reduced) ExitTransition.None else fadeOut(),
        ) {
            DoneTodayBadge(doneToday, Modifier.padding(top = Spacing.sm))
        }
    }
}

@Composable
private fun DoneTodayBadge(count: Int, modifier: Modifier = Modifier) {
    val ext = HopcrumbTheme.extendedColors
    val number = count.toString()
    val full = stringResource(Res.string.home_done_today, number)
    val at = full.indexOf(number).coerceAtLeast(0)
    val prefix = full.substring(0, at)
    val suffix = full.substring((at + number.length).coerceAtMost(full.length))
    val cd = stringResource(Res.string.home_done_today_badge_cd, number)
    val reduced = HopcrumbTheme.reducedMotion
    val style = MaterialTheme.typography.titleMedium
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(ext.crumb)
            .clearAndSetSemantics { contentDescription = cd }
            .padding(start = Spacing.sm, end = Spacing.lg, top = Spacing.xs, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).background(ext.onCrumb, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(HopcrumbIcons.Check, contentDescription = null, tint = ext.crumb, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(Spacing.sm))
        if (prefix.isNotEmpty()) Text(prefix, style = style, color = ext.onCrumb)
        AnimatedContent(
            targetState = count,
            transitionSpec = {
                if (reduced) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (slideInVertically(Motion.bouncyOffset) { it } + fadeIn(tween(Motion.SHORT))) togetherWith
                        (slideOutVertically(tween(Motion.SHORT)) { -it } + fadeOut(tween(Motion.SHORT)))
                }
            },
            label = "doneToday",
        ) { n ->
            Text(n.toString(), style = MaterialTheme.typography.titleLarge, color = ext.onCrumb)
        }
        Text(suffix, style = style, color = ext.onCrumb)
    }
}

@Composable
private fun NowCard(now: HomeNowItem, onEvent: (HomeEvent) -> Unit) {
    val ext = HopcrumbTheme.extendedColors
    HopcrumbCard(
        onClick = { onEvent(HomeEvent.OpenTask(now.task.id)) },
        color = ext.heroWash,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.xs)
            .enterStagger(1)
            .testTag("home_now_card"),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MiniTrail(now.task)
            Text(now.task.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
        if (now.nextStepText != null) {
            Text(
                stringResource(Res.string.home_next_step, now.nextStepText),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Text(
            text = taskMeta(now.task, HomeSection.READY),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        now.finish?.let { finish ->
            Text(
                text = finish.text(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("home_now_finish_time"),
            )
        }
        TimeLeftBar(now.task.doneFraction)
        PrimaryButton(
            text = stringResource(Res.string.home_continue),
            onClick = { onEvent(HomeEvent.Continue(now.task.id)) },
            icon = HopcrumbIcons.Play,
            modifier = Modifier.padding(top = Spacing.xs).testTag("home_continue_button"),
        )
    }
}

/**
 * A thin bar of the task's time: the filled part is the time already done, by (learned) estimates
 * (docs/plans/TIME_BLINDNESS.md §4.3). Peach track, Coral fill, never red. Decorative: the row's text says the same.
 */
@Composable
private fun TimeLeftBar(fraction: Float?, modifier: Modifier = Modifier) {
    if (fraction == null) return
    val ext = HopcrumbTheme.extendedColors
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(PillShape)
            .background(ext.timerTrack)
            .clearAndSetSemantics {}
            .testTag("home_time_bar"),
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(PillShape).background(ext.timerRing))
    }
}

/** A tiny crumb trail of a task's progress (done / total steps, at most 5 crumbs). Decorative. */
@Composable
private fun MiniTrail(item: HomeTaskItem) {
    if (item.stepsTotal <= 0) return
    val n = item.stepsTotal.coerceAtMost(5)
    val filled = ((item.stepsDone * n + item.stepsTotal / 2) / item.stepsTotal).coerceIn(0, n)
    CrumbTrail(
        modifier = Modifier.size(width = (n * 11).dp, height = 18.dp),
        filled = filled,
        total = n,
        showArcs = false,
    )
}

@Composable
private fun TaskRow(item: HomeTaskItem, section: HomeSection, index: Int, onEvent: (HomeEvent) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val menuLabel = stringResource(Res.string.home_row_menu_cd, item.title)
    val isDone = section == HomeSection.DONE
    val ext = HopcrumbTheme.extendedColors
    HopcrumbCard(
        onClick = { onEvent(HomeEvent.OpenTask(item.id)) },
        onLongClick = if (isDone) null else ({ menuOpen = true }),
        onLongClickLabel = if (isDone) null else menuLabel,
        color = if (isDone) MaterialTheme.colorScheme.surfaceContainerLow else ext.card,
        elevated = !isDone,
        contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.xs, top = Spacing.md, bottom = Spacing.md),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = Spacing.screenGutter, vertical = 5.dp)
            .enterStagger(index + 1)
            .testTag("home_task_row_$index"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    if (isDone) {
                        Box(
                            Modifier.size(24.dp).background(ext.successContainer, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                HopcrumbIcons.Check,
                                contentDescription = stringResource(Res.string.step_cd_done),
                                tint = ext.doneMark,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (isDone) TextDecoration.LineThrough else null,
                        color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.hasReminder) {
                        Icon(
                            HopcrumbIcons.Bell,
                            contentDescription = stringResource(Res.string.home_reminder_set_cd),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                val meta = taskMeta(item, section)
                if (meta.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        MiniTrail(item)
                        Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (section == HomeSection.READY || section == HomeSection.ROUTINES) TimeLeftBar(item.doneFraction, Modifier.padding(end = Spacing.md))
                }
                when (section) {
                    HomeSection.TO_BREAK_DOWN -> SecondaryButton(
                        text = stringResource(Res.string.home_break_down),
                        onClick = { onEvent(HomeEvent.BreakDown(item.id)) },
                        icon = HopcrumbIcons.Sparkle,
                        modifier = Modifier.padding(top = Spacing.xs).testTag("home_break_down_button_$index"),
                    )
                    HomeSection.RESTING -> Row(
                        modifier = Modifier.padding(top = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        SecondaryButton(
                            text = stringResource(Res.string.home_bring_back),
                            onClick = { onEvent(HomeEvent.BringBack(item.id)) },
                            modifier = Modifier.testTag("home_bring_back_button_$index"),
                        )
                        TertiaryButton(
                            text = stringResource(Res.string.home_let_go),
                            onClick = { onEvent(HomeEvent.LetGo(item.id)) },
                            modifier = Modifier.testTag("home_let_go_button_$index"),
                        )
                    }
                    else -> Unit
                }
            }
            if (!isDone) {
                Box {
                    LabeledIconButton(
                        icon = HopcrumbIcons.MoreVert,
                        contentDescription = menuLabel,
                        onClick = { menuOpen = true },
                        modifier = Modifier.testTag("home_row_menu_$index"),
                    )
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        shape = MaterialTheme.shapes.large,
                        containerColor = ext.card,
                        modifier = Modifier.exposeTestTagsInWindow(),
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.home_mark_done)) },
                            leadingIcon = { Icon(HopcrumbIcons.Check, contentDescription = null, tint = ext.doneMark) },
                            onClick = {
                                menuOpen = false
                                onEvent(HomeEvent.MarkDone(item.id))
                            },
                            modifier = Modifier.testTag("home_row_done_$index"),
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.home_remind_me)) },
                            leadingIcon = { Icon(HopcrumbIcons.Bell, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onEvent(HomeEvent.RemindMe(item.id))
                            },
                            modifier = Modifier.testTag("home_row_remind_$index"),
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.home_let_go)) },
                            leadingIcon = { Icon(HopcrumbIcons.Close, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onEvent(HomeEvent.LetGo(item.id))
                            },
                            modifier = Modifier.testTag("home_row_let_go_$index"),
                        )
                    }
                }
            }
        }
    }
}

/** "2 of 6 · about 15 min left", "Paused at step 3 · …", "No steps yet". */
@Composable
private fun taskMeta(item: HomeTaskItem, section: HomeSection): String {
    if (section == HomeSection.DONE) return ""
    if (item.stepsTotal == 0) return stringResource(Res.string.home_no_steps_yet)
    val progress = if (item.pausedAtStep != null) stringResource(Res.string.home_paused_at_step, item.pausedAtStep.toString())
    else stringResource(Res.string.home_progress, item.stepsDone.toString(), item.stepsTotal.toString())
    val left = item.minutesLeft?.let { stringResource(Res.string.time_left_about, it.toString()) }
    return if (left != null) "$progress · $left" else progress
}

@Composable
private fun PlusCard(priceText: String, onEvent: (HomeEvent) -> Unit) {
    HopcrumbCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm).testTag("home_plus_card"),
        contentPadding = PaddingValues(start = Spacing.lg, top = Spacing.sm, bottom = Spacing.md, end = Spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            TintedIcon(HopcrumbIcons.Star, container = HopcrumbTheme.extendedColors.crumb, modifier = Modifier.padding(top = Spacing.sm))
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f).padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(Res.string.home_plus_card, priceText), style = MaterialTheme.typography.bodyMedium)
                SecondaryButton(
                    text = stringResource(Res.string.home_plus_card_open),
                    onClick = { onEvent(HomeEvent.OpenPlus) },
                    modifier = Modifier.testTag("home_plus_open_button"),
                )
            }
            LabeledIconButton(
                icon = HopcrumbIcons.Close,
                contentDescription = stringResource(Res.string.home_card_dismiss_cd),
                onClick = { onEvent(HomeEvent.DismissPlusCard) },
                modifier = Modifier.testTag("home_plus_dismiss_button"),
            )
        }
    }
}

/** Loading after 300 ms (the VM delays it): the crumb loader beside its line (README §3: loader never alone). */
@Composable
private fun Loading() {
    val loader = if (HopcrumbTheme.extendedColors.isDark) MascotState.Loader else MascotState.LoaderInk
    Row(
        modifier = Modifier.fillMaxWidth().padding(Spacing.xl).testTag("home_loading")
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Mascot(state = loader, iterations = MascotForever, modifier = Modifier.height(40.dp))
        Paragraph(stringResource(Res.string.home_loading))
    }
}

@Composable
private fun ReadError(onEvent: (HomeEvent) -> Unit) {
    HopcrumbCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter, vertical = Spacing.md).testTag("home_error"),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Paragraph(stringResource(Res.string.home_error))
        SecondaryButton(
            text = stringResource(Res.string.home_error_retry),
            onClick = { onEvent(HomeEvent.Retry) },
            modifier = Modifier.fillMaxWidth().testTag("home_error_retry_button"),
        )
        TertiaryButton(
            text = stringResource(Res.string.home_error_export),
            onClick = { onEvent(HomeEvent.ExportReadable) },
            modifier = Modifier.fillMaxWidth().testTag("home_error_export_button"),
        )
    }
}

/** `hello` plays once per app start (README §1), then `idle` for its 3 loops. Never tied to time away. */
private object HomeMascotSession {
    var helloPlayed = false
}

@Composable
private fun Empty(onEvent: (HomeEvent) -> Unit) {
    var mascot by remember { mutableStateOf(if (HomeMascotSession.helloPlayed) MascotState.Idle else MascotState.Hello) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.lg).testTag("home_empty_state"),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(Modifier.fillMaxWidth().enterStagger(1), contentAlignment = Alignment.Center) {
            MascotSwitcher(
                state = mascot,
                modifier = Modifier.size(width = 180.dp, height = 140.dp),
                onFinished = { finished ->
                    if (finished == MascotState.Hello) {
                        HomeMascotSession.helloPlayed = true
                        mascot = MascotState.Idle
                    }
                },
            )
        }
        Text(
            stringResource(Res.string.home_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.enterStagger(2).semantics { heading() },
        )
        Paragraph(stringResource(Res.string.home_empty_body), muted = true, modifier = Modifier.enterStagger(3))
        SecondaryButton(
            text = stringResource(Res.string.home_try_example),
            onClick = { onEvent(HomeEvent.TryExample) },
            icon = HopcrumbIcons.Sparkle,
            modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.minTouch).enterStagger(4).testTag("home_try_example_button"),
        )
        Row(
            modifier = Modifier.enterStagger(5),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Icon(
                HopcrumbIcons.Shield,
                contentDescription = null,
                tint = HopcrumbTheme.extendedColors.doneMark,
                modifier = Modifier.padding(top = 3.dp).size(18.dp),
            )
            Paragraph(stringResource(Res.string.privacy_short), muted = true)
        }
    }
}

/** Everything done: the sleepy bird (it may loop, it barely moves) above "All clear. Nothing waiting." */
@Composable
private fun AllClear() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter, vertical = Spacing.md).enterStagger(1),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Mascot(state = MascotState.Sleepy, iterations = MascotForever, modifier = Modifier.size(width = 141.dp, height = 110.dp))
        Paragraph(
            stringResource(Res.string.home_all_clear),
            modifier = Modifier.testTag("home_all_clear"),
        )
    }
}
