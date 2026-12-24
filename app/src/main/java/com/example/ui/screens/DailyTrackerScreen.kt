package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ActivitySession
import com.example.data.model.ChecklistEntry
import com.example.data.model.DailyShareField
import com.example.data.model.DailySummary
import com.example.data.model.HomeClockSettings
import com.example.data.model.MoonPhaseCalculator
import com.example.data.model.QuickPulsePosition
import com.example.ui.components.DailyContextHeader
import com.example.ui.components.GlowingDotButton
import com.example.ui.components.HomeDigitalClock
import com.example.ui.components.MoonPhaseDetailsDialog
import com.example.ui.components.MoonPhaseDisc
import com.example.ui.components.PastDaySummaryView
import com.example.ui.components.ReadingOrLecturePriorityDialog
import com.example.ui.components.ShareFieldOption
import com.example.ui.components.ShareReportDialog
import com.example.ui.components.TimerHelpers
import com.example.ui.components.dispatchQuickPulsePriorityAction
import com.example.ui.theme.chantingAccentColor
import com.example.ui.theme.dailyTodoAccentColor
import com.example.ui.theme.lectureAccentColor
import com.example.ui.theme.mayaAlertAccentColor
import com.example.ui.theme.notesChipPalette
import com.example.ui.theme.sleepAccentColor
import com.example.ui.viewmodel.DailyTrackerViewModel
import com.example.ui.viewmodel.QuickPulsePriorityAction
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DailyTrackerScreen(
    viewModel: DailyTrackerViewModel,
    selectedDateKey: String,
    sessions: List<ActivitySession>,
    activeSessions: List<ActivitySession>,
    dailySummary: DailySummary?,
    checklistEntries: List<ChecklistEntry>,
    onNavigateToSleep: () -> Unit = {},
    onNavigateToSadhana: (SadhanaSubFilter) -> Unit = {},
    onNavigateToMaya: () -> Unit = {},
    onNavigateToDailyTodo: () -> Unit = {},
    onNavigateToNotes: () -> Unit = {},
    onOpenRetroactiveSleep: ((String) -> Unit)? = null,
    onOpenRetroactiveNap: ((String) -> Unit)? = null,
    onOpenAccountSheet: (() -> Unit)? = null,
    onTriggerPriorityAction: (() -> Unit)? = null
) {
    var showShareDialog by remember { mutableStateOf(false) }
    var showMoonPhaseDialog by remember { mutableStateOf(false) }
    var pendingReadingOrLectureChoice by remember {
        mutableStateOf<QuickPulsePriorityAction.ChooseReadingOrLecture?>(null)
    }

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val interruptedReadingSession by viewModel.interruptedReadingSession.collectAsStateWithLifecycle()
    val quickPulsePosition by viewModel.quickPulsePosition.collectAsStateWithLifecycle()
    val twoWeekReadingTargetMinutes by viewModel.twoWeekReadingTargetMinutes.collectAsStateWithLifecycle()
    val homeClockSettings by viewModel.homeClockSettings.collectAsStateWithLifecycle()
    val isHomeMoonPhaseEnabled by viewModel.isHomeMoonPhaseEnabled.collectAsStateWithLifecycle()
    val todayMoonPhaseInfo = remember(selectedDateKey, isHomeMoonPhaseEnabled) {
        MoonPhaseCalculator.calculate(System.currentTimeMillis())
    }

    val context = LocalContext.current
    val activeSleepSession = remember(activeSessions) { activeSessions.find { it.activityType == "SLEEP" } }
    val activeReadingSession = remember(activeSessions) { activeSessions.find { it.activityType == "READING" } }
    val isToday = remember(selectedDateKey) { viewModel.isToday(selectedDateKey) }
    val displayDate = remember(selectedDateKey) { viewModel.formatDisplayDate(selectedDateKey) }
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val scrollToTop: () -> Unit = remember(scrollState) {
        { coroutineScope.launch { scrollState.animateScrollTo(0) } }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("daily_tracker_screen")
    ) {
        val availableHeight = maxHeight
        val hasExpandedBanner = activeSessions.isNotEmpty() || interruptedReadingSession != null
        val isCompactHeight = isToday && (availableHeight < 680.dp || (availableHeight < 760.dp && hasExpandedBanner))
        val screenPadding = if (isCompactHeight) 8.dp else 16.dp
        val sectionGap = if (isCompactHeight) 8.dp else 16.dp
        val useBoundedTodayLayout = isToday && availableHeight >= if (hasExpandedBanner) 520.dp else 440.dp

        val screenContent: @Composable (Modifier) -> Unit = { containerModifier ->
            Column(
                modifier = containerModifier,
                verticalArrangement = Arrangement.spacedBy(sectionGap)
            ) {
                DailyContextHeader(
                    displayDate = displayDate,
                    isToday = isToday,
                    isSignedIn = currentUser != null,
                    userDisplayLabel = currentUser?.displayName ?: currentUser?.email,
                    activeSessions = activeSessions,
                    tickerTimeFlow = viewModel.currentTickerTimeMillis,
                    onNavigateDate = { viewModel.navigateDate(it) },
                    onJumpToToday = { viewModel.jumpToToday() },
                    onStopSession = { viewModel.stopSession(it) },
                    onOpenAccountSheet = onOpenAccountSheet,
                    interruptedReadingSession = interruptedReadingSession,
                    activeReadingSession = activeReadingSession,
                    onContinueInterruptedReading = {
                        viewModel.continueInterruptedReadingSession(context)
                        scrollToTop()
                    },
                    onDismissInterruptedReading = {
                        viewModel.dismissInterruptedReadingSession(context)
                    },
                    showDateSelector = !isToday,
                    calmBorderless = isToday,
                    selectedDateKey = selectedDateKey,
                    onSelectDateKey = { viewModel.selectDateKey(it) }
                )

                if (isToday) {
                    // Quick Pulse stretches vertically so quiet Share icon stays anchored at bottom
                    DailyPulseOverviewCard(
                        sessions = sessions,
                        activeSleepSession = activeSleepSession,
                        activeReadingSession = activeReadingSession,
                        dailySummary = dailySummary,
                        checklistEntries = checklistEntries,
                        position = quickPulsePosition,
                        clockTimeFlow = viewModel.homeClockTimeMillis,
                        homeClockSettings = homeClockSettings,
                        isMoonPhaseEnabled = isHomeMoonPhaseEnabled,
                        moonPhaseInfo = todayMoonPhaseInfo,
                        onOpenMoonPhaseDetails = { showMoonPhaseDialog = true },
                        isCompact = isCompactHeight,
                        expandVertically = useBoundedTodayLayout,
                        onCyclePosition = { viewModel.cycleQuickPulsePosition() },
                        onTriggerPriorityAction = {
                            if (onTriggerPriorityAction != null) {
                                onTriggerPriorityAction()
                            } else {
                                val _unusedTarget = twoWeekReadingTargetMinutes
                                dispatchQuickPulsePriorityAction(
                                    context = context,
                                    action = viewModel.resolveQuickPulsePriorityAction(),
                                    onNavigateToSadhana = onNavigateToSadhana,
                                    onNavigateToDailyTodo = onNavigateToDailyTodo,
                                    onShowReadingOrLectureDialog = { choice ->
                                        pendingReadingOrLectureChoice = choice
                                    }
                                )
                            }
                        },
                        onNavigateToSleep = onNavigateToSleep,
                        onNavigateToSadhana = onNavigateToSadhana,
                        onNavigateToMaya = onNavigateToMaya,
                        onNavigateToDailyTodo = onNavigateToDailyTodo,
                        onNavigateToNotes = onNavigateToNotes,
                        modifier = if (useBoundedTodayLayout) Modifier.weight(1f) else Modifier.fillMaxWidth()
                    )

                    QuietShareFooter(
                        onOpenShare = { showShareDialog = true }
                    )
                } else {
                    // Past Day Full Summary & Editing Dashboard
                    PastDaySummaryView(
                        dateKey = selectedDateKey,
                        displayDate = displayDate,
                        sessions = sessions,
                        dailySummary = dailySummary,
                        checklistEntries = checklistEntries,
                        onJumpToToday = { viewModel.jumpToToday() },
                        onShareDay = { showShareDialog = true },
                        onToggleLecture = { watched -> viewModel.toggleLectureWatched(watched) },
                        onToggleChanted16Rounds = { chanted -> viewModel.toggleChanted16Rounds(chanted) },
                        onToggleMayaAttack = { attacked -> viewModel.toggleMayaAttack(attacked) },
                        onUpdateTimes = { bed, wake -> viewModel.updateBedAndWakeTimes(bed, wake) },
                        onToggleChecklistItem = { itemId, isCompleted ->
                            viewModel.toggleChecklistItem(itemId, isCompleted)
                        },
                        onUpdateNotes = { notes -> viewModel.updateDailyNotes(notes, selectedDateKey) },
                        onOpenRetroactiveSleep = onOpenRetroactiveSleep?.let { cb -> { cb(selectedDateKey) } },
                        onOpenRetroactiveNap = onOpenRetroactiveNap?.let { cb -> { cb(selectedDateKey) } },
                        books = books,
                        onTagSessionBook = { sessionId, book -> viewModel.updateSessionBook(sessionId, book) },
                        onAddNewBookAndTag = { sessionId, title -> viewModel.addBookAndTagSession(sessionId, title) },
                        onUpdateReadingSessionTimes = { sessionId, startMs, endMs ->
                            viewModel.updateReadingSessionTimes(sessionId, startMs, endMs)
                        },
                        onDeleteSession = { sessionId -> viewModel.deleteSession(sessionId) }
                    )
                }
            }
        }

        if (useBoundedTodayLayout) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(screenPadding),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                screenContent(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(screenPadding),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                screenContent(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                )
            }
        }
    }

    if (showShareDialog) {
        val dailyShareFields by viewModel.dailyShareFields.collectAsStateWithLifecycle()
        val dailyShareHeader by viewModel.dailyShareHeader.collectAsStateWithLifecycle()
        val dailyShareFooter by viewModel.dailyShareFooter.collectAsStateWithLifecycle()
        val dailyIncludeAppFooter by viewModel.dailyIncludeAppFooter.collectAsStateWithLifecycle()
        val report = viewModel.generateDailyReportText(
            dateKey = selectedDateKey,
            includedFields = dailyShareFields,
            customHeader = dailyShareHeader,
            customFooter = dailyShareFooter,
            includeAppFooter = dailyIncludeAppFooter
        )
        val fieldOptions = DailyShareField.entries.map { field ->
            ShareFieldOption(
                key = field.name,
                label = field.label,
                selected = field in dailyShareFields
            )
        }
        ShareReportDialog(
            title = "Daily Activity Card",
            reportText = report,
            onDismiss = { showShareDialog = false },
            fieldOptions = fieldOptions,
            onToggleField = { key ->
                DailyShareField.fromKey(key)?.let { viewModel.toggleDailyShareField(it) }
            },
            customHeader = dailyShareHeader,
            onHeaderChange = { viewModel.updateDailyShareHeader(it) },
            customFooter = dailyShareFooter,
            onFooterChange = { viewModel.updateDailyShareFooter(it) },
            includeAppFooter = dailyIncludeAppFooter,
            onToggleAppFooter = { viewModel.setDailyIncludeAppFooter(it) }
        )
    }

    pendingReadingOrLectureChoice?.let { tieChoice ->
        ReadingOrLecturePriorityDialog(
            todayReadingMinutes = tieChoice.todayReadingMinutes,
            targetReadingMinutes = tieChoice.targetReadingMinutes,
            onChooseReading = {
                pendingReadingOrLectureChoice = null
                onNavigateToSadhana(SadhanaSubFilter.READING)
            },
            onChooseLecture = {
                pendingReadingOrLectureChoice = null
                onNavigateToSadhana(SadhanaSubFilter.LECTURES)
            },
            onDismiss = { pendingReadingOrLectureChoice = null }
        )
    }

    if (showMoonPhaseDialog) {
        val freshMoonPhaseInfo = remember(selectedDateKey, showMoonPhaseDialog) {
            MoonPhaseCalculator.calculate(System.currentTimeMillis())
        }
        MoonPhaseDetailsDialog(
            phaseInfo = freshMoonPhaseInfo,
            onDismiss = { showMoonPhaseDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyPulseOverviewCard(
    sessions: List<ActivitySession>,
    activeSleepSession: ActivitySession?,
    activeReadingSession: ActivitySession?,
    dailySummary: DailySummary?,
    checklistEntries: List<ChecklistEntry>,
    position: QuickPulsePosition,
    clockTimeFlow: StateFlow<Long>,
    homeClockSettings: HomeClockSettings,
    isMoonPhaseEnabled: Boolean,
    moonPhaseInfo: com.example.data.model.MoonPhaseInfo,
    onOpenMoonPhaseDetails: () -> Unit,
    isCompact: Boolean,
    expandVertically: Boolean,
    onCyclePosition: () -> Unit,
    onTriggerPriorityAction: () -> Unit,
    onNavigateToSleep: () -> Unit,
    onNavigateToSadhana: (SadhanaSubFilter) -> Unit,
    onNavigateToMaya: () -> Unit,
    onNavigateToDailyTodo: () -> Unit,
    onNavigateToNotes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sleepMinutes = remember(sessions) {
        sessions.filter { it.activityType == "SLEEP" }.sumOf { it.durationMinutes }
    }
    val readingMinutes = remember(sessions) {
        sessions.filter { it.activityType == "READING" }.sumOf { it.durationMinutes }
    }
    val chantedDone = dailySummary?.chanted16Rounds == true
    val lectureDone = dailySummary?.prabhupadaLectureWatched == true
    val mayaAttack = dailySummary?.strongMayaAttack == true
    val todoTotal = checklistEntries.size
    val todoDone = remember(checklistEntries) { checklistEntries.count { it.isCompleted } }

    val horizontalAlignment = when (position) {
        QuickPulsePosition.RIGHT_TOP,
        QuickPulsePosition.RIGHT_BOTTOM -> Alignment.End
        QuickPulsePosition.LEFT_BOTTOM,
        QuickPulsePosition.LEFT_TOP -> Alignment.Start
        QuickPulsePosition.CENTER -> Alignment.CenterHorizontally
    }

    val pillZoneAlignment = when (position) {
        QuickPulsePosition.RIGHT_TOP -> Alignment.TopEnd
        QuickPulsePosition.RIGHT_BOTTOM -> Alignment.BottomEnd
        QuickPulsePosition.LEFT_BOTTOM -> Alignment.BottomStart
        QuickPulsePosition.LEFT_TOP -> Alignment.TopStart
        QuickPulsePosition.CENTER -> Alignment.BottomCenter
    }
    val pillsAtTop = position == QuickPulsePosition.RIGHT_TOP || position == QuickPulsePosition.LEFT_TOP
    var pillsHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    val cardHorizontalPadding = if (isCompact) 10.dp else 14.dp
    val cardTopPadding = if (isCompact) 10.dp else 14.dp
    val innerGap = if (isCompact) 6.dp else 10.dp
    val pillGap = if (isCompact) 8.dp else 12.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_pulse_overview_card"),
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (expandVertically) Modifier.fillMaxHeight() else Modifier)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
                .padding(
                    start = cardHorizontalPadding,
                    end = cardHorizontalPadding,
                    top = cardTopPadding,
                    bottom = 4.dp
                ),
            verticalArrangement = Arrangement.spacedBy(innerGap)
        ) {
            if ((homeClockSettings.isEnabled || isMoonPhaseEnabled) && !expandVertically) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                ) {
                    val rowMaxWidth = maxWidth
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isMoonPhaseEnabled) {
                            MoonPhaseDisc(
                                phaseInfo = moonPhaseInfo,
                                size = if (homeClockSettings.isEnabled) 54.dp else 72.dp,
                                onClick = onOpenMoonPhaseDetails
                            )
                        }
                        if (homeClockSettings.isEnabled) {
                            val clockMaxWidth = if (isMoonPhaseEnabled) {
                                (rowMaxWidth - 78.dp).coerceAtLeast(120.dp)
                            } else {
                                rowMaxWidth
                            }
                            HomeDigitalClock(
                                clockTimeFlow = clockTimeFlow,
                                maxWidth = clockMaxWidth,
                                maxHeight = 64.dp,
                                showSeconds = homeClockSettings.showSeconds,
                                customColorArgb = homeClockSettings.customColorArgb,
                                fontScale = homeClockSettings.fontScale,
                                modifier = if (isMoonPhaseEnabled) Modifier.weight(1f, fill = false) else Modifier
                            )
                        }
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (expandVertically) {
                            Modifier.weight(1f)
                        } else {
                            Modifier.heightIn(min = 240.dp)
                        }
                    )
                    .testTag("quick_pulse_canvas_box"),
                contentAlignment = pillZoneAlignment
            ) {
                val canvasMaxWidth = maxWidth
                val pillsHeightDp = with(density) { pillsHeightPx.toDp() }
                val openGapDp = if (pillsHeightPx > 0) {
                    (maxHeight - pillsHeightDp - 12.dp).coerceAtLeast(0.dp)
                } else {
                    maxHeight * 0.45f
                }

                if (expandVertically && (homeClockSettings.isEnabled || isMoonPhaseEnabled) && openGapDp >= 48.dp) {
                    Box(
                        modifier = Modifier
                            .align(if (pillsAtTop) Alignment.BottomCenter else Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(openGapDp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isMoonPhaseEnabled && homeClockSettings.isEnabled -> {
                                if (openGapDp >= 156.dp) {
                                    val moonSize = minOf(canvasMaxWidth * 0.28f, openGapDp * 0.42f)
                                        .coerceIn(56.dp, 118.dp)
                                    val clockHeight = (openGapDp - moonSize * 1.18f - 10.dp)
                                        .coerceAtLeast(44.dp)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
                                    ) {
                                        MoonPhaseDisc(
                                            phaseInfo = moonPhaseInfo,
                                            size = moonSize,
                                            onClick = onOpenMoonPhaseDetails
                                        )
                                        HomeDigitalClock(
                                            clockTimeFlow = clockTimeFlow,
                                            maxWidth = canvasMaxWidth,
                                            maxHeight = clockHeight,
                                            showSeconds = homeClockSettings.showSeconds,
                                            customColorArgb = homeClockSettings.customColorArgb,
                                            fontScale = homeClockSettings.fontScale
                                        )
                                    }
                                } else {
                                    val moonSize = minOf(openGapDp * 0.66f, 64.dp).coerceAtLeast(48.dp)
                                    val clockMaxWidth = (canvasMaxWidth - moonSize * 1.18f - 16.dp)
                                        .coerceAtLeast(120.dp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        MoonPhaseDisc(
                                            phaseInfo = moonPhaseInfo,
                                            size = moonSize,
                                            onClick = onOpenMoonPhaseDetails
                                        )
                                        HomeDigitalClock(
                                            clockTimeFlow = clockTimeFlow,
                                            maxWidth = clockMaxWidth,
                                            maxHeight = openGapDp,
                                            showSeconds = homeClockSettings.showSeconds,
                                            customColorArgb = homeClockSettings.customColorArgb,
                                            fontScale = homeClockSettings.fontScale,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                }
                            }
                            isMoonPhaseEnabled -> {
                                val moonSize = minOf(canvasMaxWidth * 0.42f, openGapDp * 0.68f)
                                    .coerceIn(56.dp, 168.dp)
                                MoonPhaseDisc(
                                    phaseInfo = moonPhaseInfo,
                                    size = moonSize,
                                    onClick = onOpenMoonPhaseDetails
                                )
                            }
                            else -> {
                                HomeDigitalClock(
                                    clockTimeFlow = clockTimeFlow,
                                    maxWidth = canvasMaxWidth,
                                    maxHeight = openGapDp,
                                    showSeconds = homeClockSettings.showSeconds,
                                    customColorArgb = homeClockSettings.customColorArgb,
                                    fontScale = homeClockSettings.fontScale
                                )
                            }
                        }
                    }
                }

                val notesPalette = notesChipPalette()
                val sleepAccent = sleepAccentColor()
                val chantingAccent = chantingAccentColor()
                val lectureAccent = lectureAccentColor()
                val todoAccent = dailyTodoAccentColor()
                val mayaAlertAccent = mayaAlertAccentColor()
                FlowRow(
                    modifier = Modifier
                        .align(pillZoneAlignment)
                        .fillMaxWidth()
                        .onSizeChanged { pillsHeightPx = it.height }
                        .testTag("quick_pulse_pills_flow"),
                    horizontalArrangement = Arrangement.spacedBy(pillGap, horizontalAlignment),
                    verticalArrangement = Arrangement.spacedBy(pillGap)
                ) {
                    PulseNavChip(
                        icon = Icons.Default.Bedtime,
                        label = when {
                            activeSleepSession != null -> "Sleep: Active"
                            sleepMinutes > 0L -> "Sleep: ${TimerHelpers.formatMinutes(sleepMinutes)}"
                            else -> "Sleep: Log"
                        },
                        accent = sleepAccent,
                        isHighlighted = sleepMinutes > 0L || activeSleepSession != null,
                        isCompact = isCompact,
                        testTag = "pulse_chip_sleep",
                        onClick = onNavigateToSleep
                    )
                    PulseNavChip(
                        iconPainter = painterResource(id = R.drawable.ic_japamala),
                        label = if (chantedDone) "Chanting ✓" else "Chanting: No",
                        accent = chantingAccent,
                        isHighlighted = chantedDone,
                        isCompact = isCompact,
                        testTag = "pulse_chip_chanting",
                        onClick = { onNavigateToSadhana(SadhanaSubFilter.CHANTING) }
                    )
                    PulseNavChip(
                        icon = Icons.Default.MenuBook,
                        label = when {
                            activeReadingSession != null -> "Reading: Active"
                            readingMinutes > 0L -> "Read: ${TimerHelpers.formatMinutes(readingMinutes)}"
                            else -> "Reading: Start"
                        },
                        accent = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        isHighlighted = readingMinutes > 0L || activeReadingSession != null,
                        isCompact = isCompact,
                        testTag = "pulse_chip_reading",
                        onClick = { onNavigateToSadhana(SadhanaSubFilter.READING) }
                    )
                    PulseNavChip(
                        icon = Icons.Default.Headphones,
                        label = if (lectureDone) "Lecture ✓" else "Lecture: No",
                        accent = lectureAccent,
                        isHighlighted = lectureDone,
                        isCompact = isCompact,
                        testTag = "pulse_chip_lecture",
                        onClick = { onNavigateToSadhana(SadhanaSubFilter.LECTURES) }
                    )
                    PulseNavChip(
                        icon = Icons.Default.FactCheck,
                        label = when {
                            todoTotal == 0 -> "Daily Todo: Add"
                            todoDone == todoTotal -> "Daily Todo ✓"
                            else -> "Daily Todo: $todoDone/$todoTotal"
                        },
                        accent = todoAccent,
                        isHighlighted = todoTotal > 0 && todoDone == todoTotal,
                        isCompact = isCompact,
                        testTag = "pulse_chip_daily_todo",
                        onClick = onNavigateToDailyTodo
                    )
                    PulseNavChip(
                        icon = Icons.Default.Shield,
                        label = if (mayaAttack) "Maya Attack ⚠" else "Maya: Protected",
                        accent = if (mayaAttack) mayaAlertAccent else lectureAccent,
                        isHighlighted = true,
                        isCompact = isCompact,
                        testTag = "pulse_chip_maya",
                        onClick = onNavigateToMaya
                    )
                    PulseNavChip(
                        icon = Icons.Default.EditNote,
                        label = "Notes & Learnings",
                        accent = notesPalette.content,
                        isHighlighted = true,
                        isCompact = isCompact,
                        fixedBackgroundColor = notesPalette.background,
                        fixedBorderColor = notesPalette.border,
                        fixedContentColor = notesPalette.content,
                        testTag = "pulse_chip_notes",
                        onClick = onNavigateToNotes
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlowingDotButton(
                    dotColor = Color(0xFF2A8A80),
                    contentDesc = "Cycle Quick Pulse position: ${position.label}",
                    testTag = "pulse_position_glow_dot",
                    onClick = onCyclePosition
                )
                GlowingDotButton(
                    dotColor = Color(0xFFD9534F),
                    contentDesc = "Open next priority activity",
                    testTag = "pulse_priority_glow_dot",
                    onClick = onTriggerPriorityAction
                )
            }
        }
    }
}

@Composable
private fun PulseNavChip(
    icon: ImageVector? = null,
    iconPainter: Painter? = null,
    label: String,
    accent: Color,
    isHighlighted: Boolean,
    isCompact: Boolean = false,
    fixedBackgroundColor: Color? = null,
    fixedBorderColor: Color? = null,
    fixedContentColor: Color? = null,
    testTag: String,
    onClick: () -> Unit
) {
    val backgroundColor = fixedBackgroundColor ?: if (isHighlighted) {
        accent.copy(alpha = 0.09f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
    }
    val borderColor = fixedBorderColor ?: if (isHighlighted) {
        accent.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)
    }
    val contentColor = fixedContentColor ?: if (isHighlighted) {
        accent.copy(alpha = 0.90f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.86f)
    }

    Surface(
        modifier = Modifier
            .heightIn(min = if (isCompact) 48.dp else 56.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .semantics { selected = isHighlighted }
            .testTag(testTag),
        shape = RoundedCornerShape(50),
        color = backgroundColor,
        border = BorderStroke(
            width = 0.75.dp,
            color = borderColor
        )
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (isCompact) 16.dp else 20.dp,
                vertical = if (isCompact) 10.dp else 14.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (iconPainter != null) {
                Icon(
                    painter = iconPainter,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

@Composable
private fun QuietShareFooter(
    onOpenShare: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("share_daily_card"),
        contentAlignment = Alignment.Center
    ) {
        IconButton(
            onClick = onOpenShare,
            modifier = Modifier
                .size(48.dp)
                .testTag("open_share_dialog_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = "Share Today's Sadhana Card",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
