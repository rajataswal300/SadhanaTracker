package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.awareness.InterruptedSession
import com.example.data.model.ActivitySession
import com.example.data.model.SubScreenAlignment
import com.example.ui.theme.sectionCardBorder
import com.example.ui.theme.sectionCardColors
import com.example.ui.theme.sectionCardElevation
import com.example.ui.viewmodel.DailyTrackerViewModel
import com.example.ui.viewmodel.PeriodFilter
import com.example.ui.viewmodel.TrendSummary
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyContextHeader(
    displayDate: String,
    isToday: Boolean,
    isSignedIn: Boolean,
    userDisplayLabel: String?,
    activeSessions: List<ActivitySession>,
    tickerTimeFlow: StateFlow<Long>,
    onNavigateDate: (Int) -> Unit,
    onJumpToToday: () -> Unit,
    onStopSession: (Long) -> Unit,
    onOpenAccountSheet: (() -> Unit)? = null,
    onOpenReorder: (() -> Unit)? = null,
    interruptedReadingSession: InterruptedSession? = null,
    activeReadingSession: ActivitySession? = null,
    onContinueInterruptedReading: (() -> Unit)? = null,
    onDismissInterruptedReading: (() -> Unit)? = null,
    showDateSelector: Boolean = true,
    calmBorderless: Boolean = false,
    selectedDateKey: String? = null,
    onSelectDateKey: ((String) -> Unit)? = null
) {
    val showInterruptedBanner = isToday && interruptedReadingSession != null && activeReadingSession == null &&
        onContinueInterruptedReading != null && onDismissInterruptedReading != null
    val hasAnyContent = showDateSelector || !isSignedIn || activeSessions.isNotEmpty() || showInterruptedBanner
    if (!hasAnyContent) return

    var showCalendarPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (calmBorderless) 8.dp else 12.dp)
    ) {
        if (showDateSelector) {
            // Date Selector Header (shown in Past History mode, with arrows and calendar picker)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("date_selector_card"),
                shape = RoundedCornerShape(16.dp),
                border = if (calmBorderless) null else sectionCardBorder(),
                color = if (calmBorderless) {
                    Color.Transparent
                } else {
                    sectionCardColors().containerColor
                },
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = if (calmBorderless) 2.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { onNavigateDate(-1) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("prev_date_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Previous Day",
                            tint = if (calmBorderless) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (onSelectDateKey != null) {
                                    showCalendarPicker = true
                                } else {
                                    onJumpToToday()
                                }
                            }
                            .testTag("date_selector_calendar_button")
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "Choose date from calendar",
                            modifier = Modifier.size(16.dp),
                            tint = if (calmBorderless) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isToday) "Today ($displayDate)" else displayDate,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (calmBorderless) FontWeight.SemiBold else FontWeight.Bold,
                            color = when {
                                calmBorderless && isToday -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.80f)
                                isToday -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isToday && onOpenReorder != null) {
                            IconButton(
                                onClick = onOpenReorder,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("reorder_sections_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapVert,
                                    contentDescription = "Rearrange Sections",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        IconButton(
                            onClick = { onNavigateDate(1) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("next_date_button"),
                            enabled = !isToday
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Next Day",
                                tint = when {
                                    isToday -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                                    calmBorderless -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showCalendarPicker && onSelectDateKey != null) {
            val todayUtcEndMillis = remember {
                val localCal = Calendar.getInstance()
                Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    clear()
                    set(
                        localCal.get(Calendar.YEAR),
                        localCal.get(Calendar.MONTH),
                        localCal.get(Calendar.DAY_OF_MONTH),
                        23,
                        59,
                        59
                    )
                }.timeInMillis
            }
            val initialPickerMillis = remember(selectedDateKey) {
                selectedDateKey?.let { key ->
                    try {
                        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }.parse(key)?.time
                    } catch (_: Exception) {
                        null
                    }
                } ?: System.currentTimeMillis()
            }
            val pickerState = rememberDatePickerState(
                initialSelectedDateMillis = initialPickerMillis,
                selectableDates = object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                        return utcTimeMillis <= todayUtcEndMillis
                    }
                }
            )
            DatePickerDialog(
                onDismissRequest = { showCalendarPicker = false },
                modifier = Modifier.testTag("past_history_date_picker_dialog"),
                confirmButton = {
                    TextButton(
                        onClick = {
                            pickerState.selectedDateMillis?.let { utcMillis ->
                                val pickedKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                    timeZone = TimeZone.getTimeZone("UTC")
                                }.format(Date(utcMillis))
                                onSelectDateKey(pickedKey)
                            }
                            showCalendarPicker = false
                        }
                    ) {
                        Text("OK")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCalendarPicker = false }) {
                        Text("Cancel")
                    }
                }
            ) {
                DatePicker(state = pickerState)
            }
        }

        // Cloud Sync Status Pill / Banner
        if (!isSignedIn) {
            if (calmBorderless) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAccountSheet?.invoke() }
                        .testTag("cloud_sync_guest_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cloud sync paused",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Sign In",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAccountSheet?.invoke() }
                        .testTag("cloud_sync_guest_banner"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cloud Sync is Disconnected",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Sign in to sync your sadhana and books across devices in real-time.",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sign In",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }

        // Live Pulsing Active Timer Banner
        if (activeSessions.isNotEmpty()) {
            ActiveSessionBanner(
                activeSessions = activeSessions,
                tickerTimeFlow = tickerTimeFlow,
                onStopSession = onStopSession
            )
        }

        // Call-Interrupted Reading Continuation Banner (shown when applicable)
        if (isToday && interruptedReadingSession != null && activeReadingSession == null &&
            onContinueInterruptedReading != null && onDismissInterruptedReading != null
        ) {
            val stoppedAt = TimerHelpers.formatTime(interruptedReadingSession.pausedAtMillis)
            val elapsedMins = ((interruptedReadingSession.pausedAtMillis - interruptedReadingSession.startTimeMillis).coerceAtLeast(0L)) / 60000L
            val bookLabel = interruptedReadingSession.bookTitle?.takeIf { it.isNotBlank() } ?: "Book Reading"
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("top_call_interrupted_banner"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Book Reading Timer Stopped During Call",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissInterruptedReading,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("top_dismiss_interrupted_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss call pause notice",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "\"$bookLabel\" stopped at $stoppedAt ($elapsedMins min logged). Do you want to continue Book reading?",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onContinueInterruptedReading,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("top_continue_reading_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Continue Book Reading", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onDismissInterruptedReading,
                            modifier = Modifier.testTag("top_dismiss_reading_prompt_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Dismiss", fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DurationFilterStrip(
    viewModel: DailyTrackerViewModel,
    totalDaysCount: Int
) {
    val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    val customDateRange by viewModel.customDateRange.collectAsStateWithLifecycle()
    var showCustomDurationDialog by remember { mutableStateOf(false) }
    val chipScrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(chipScrollState)
            .testTag("period_filter_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PeriodFilter.entries.forEach { period ->
            val selected = period == selectedPeriod
            val chipText = if (period == PeriodFilter.CUSTOM && selected) {
                "Custom (${totalDaysCount}d)"
            } else {
                period.label
            }

            FilterChip(
                selected = selected,
                onClick = {
                    if (period == PeriodFilter.CUSTOM) {
                        showCustomDurationDialog = true
                    } else {
                        viewModel.setPeriod(period)
                    }
                },
                label = { Text(chipText) },
                leadingIcon = if (period == PeriodFilter.CUSTOM) {
                    {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier.testTag("filter_chip_${period.name.lowercase()}"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    }

    if (showCustomDurationDialog) {
        CustomDurationDialog(
            currentCustomRange = customDateRange,
            onApplyLastNDays = { days ->
                viewModel.setCustomLastNDays(days)
                showCustomDurationDialog = false
            },
            onApplyDateRange = { startKey, endKey ->
                viewModel.setCustomDateRange(startKey, endKey)
                showCustomDurationDialog = false
            },
            onDismiss = { showCustomDurationDialog = false }
        )
    }
}

@Composable
fun TopicKpiTile(
    value: String,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = accentColor.copy(alpha = 0.09f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlowingDotButton(
    dotColor: Color,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "glowDot_$testTag")
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloScale"
    )
    val haloAlpha by infiniteTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.36f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloAlpha"
    )

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = contentDesc
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val haloRadius = (size.minDimension / 2f) * haloScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        dotColor.copy(alpha = haloAlpha),
                        dotColor.copy(alpha = haloAlpha * 0.35f),
                        Color.Transparent
                    ),
                    radius = haloRadius
                ),
                radius = haloRadius
            )
            val coreRadius = 3.8.dp.toPx()
            drawCircle(
                color = dotColor,
                radius = coreRadius
            )
            drawCircle(
                color = Color(0xFFF7F1E8).copy(alpha = 0.50f),
                radius = coreRadius * 0.4f
            )
        }
    }
}

@Composable
fun AlignableSubScreenLayout(
    alignment: SubScreenAlignment,
    isTrendsExpanded: Boolean,
    onCycleAlignment: () -> Unit,
    screenTestTag: String,
    dotTestTag: String = "subscreen_alignment_glow_dot",
    priorityDotTestTag: String = "subscreen_priority_glow_dot",
    onTriggerPriorityAction: (() -> Unit)? = null,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit
) {
    var wasExpanded by remember { mutableStateOf(isTrendsExpanded) }
    LaunchedEffect(isTrendsExpanded) {
        if (wasExpanded && !isTrendsExpanded) {
            scrollState.scrollTo(0)
        }
        wasExpanded = isTrendsExpanded
    }

    val effectiveArrangement = when {
        isTrendsExpanded -> Arrangement.Top
        alignment == SubScreenAlignment.TOP -> Arrangement.Top
        alignment == SubScreenAlignment.CENTER -> Arrangement.Center
        else -> Arrangement.Bottom
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag(screenTestTag)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val viewportHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .heightIn(min = viewportHeight)
                        .padding(16.dp),
                    verticalArrangement = effectiveArrangement
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${screenTestTag}_content"),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        content = content
                    )
                }
            }
        }

        if (!isTrendsExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 10.dp)
                    .testTag("${screenTestTag}_alignment_footer"),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlowingDotButton(
                    dotColor = Color(0xFF2A8A80),
                    contentDesc = "Align content: ${alignment.label}",
                    testTag = dotTestTag,
                    onClick = onCycleAlignment
                )
                if (onTriggerPriorityAction != null) {
                    GlowingDotButton(
                        dotColor = Color(0xFFD9534F),
                        contentDesc = "Open next priority activity",
                        testTag = priorityDotTestTag,
                        onClick = onTriggerPriorityAction
                    )
                }
            }
        }
    }
}

@Composable
fun CollapsibleTrendsPanel(
    title: String,
    summaryText: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    initialExpanded: Boolean = false,
    trend: TrendSummary? = null,
    upIsPositive: Boolean = true,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(initialExpanded) }
    LaunchedEffect(expanded) {
        onExpandedChange?.invoke(expanded)
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "trends_panel_chevron"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(20.dp),
        border = sectionCardBorder(),
        colors = sectionCardColors(),
        elevation = sectionCardElevation()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("${testTag}_toggle")
                    .clickable(
                        onClickLabel = if (expanded) "Collapse $title" else "Expand $title"
                    ) {
                        expanded = !expanded
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(accentColor.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (trend != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TrendDirectionBadge(
                                trend = trend,
                                upIsPositive = upIsPositive,
                                modifier = Modifier.testTag("${testTag}_trend_badge")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(chevronRotation)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = tween(durationMillis = 240)) +
                    fadeIn(animationSpec = tween(durationMillis = 200)),
                exit = shrinkVertically(animationSpec = tween(durationMillis = 200)) +
                    fadeOut(animationSpec = tween(durationMillis = 150))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    content()
                }
            }
        }
    }
}
