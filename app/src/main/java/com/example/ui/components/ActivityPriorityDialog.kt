package com.example.ui.components

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChecklistItem
import com.example.data.model.PriorityExcludedItems
import com.example.data.model.PriorityItemKey
import com.example.data.model.PrioritySkipRule
import com.example.data.model.PrioritySkipRules
import com.example.ui.theme.chantingAccentColor
import com.example.ui.theme.dailyTodoAccentColor
import com.example.ui.theme.lectureAccentColor

@Composable
fun ActivityPriorityDialog(
    tiers: List<List<PriorityItemKey>>,
    checklistItems: List<ChecklistItem>,
    onMoveUp: (PriorityItemKey) -> Unit,
    onMoveDown: (PriorityItemKey) -> Unit,
    onToggleTieWithAbove: (PriorityItemKey) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit,
    skipRules: Map<PriorityItemKey, PrioritySkipRule> = PrioritySkipRules.defaultRules(),
    onUpdateSkipRule: (PriorityItemKey, PrioritySkipRule) -> Unit = { _, _ -> },
    excludedItems: Set<PriorityItemKey> = emptySet(),
    onUpdateItemSettings: ((PriorityItemKey, Boolean, PrioritySkipRule) -> Unit)? = null,
    onRestoreItem: (PriorityItemKey) -> Unit = {}
) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val checklistTitles = remember(checklistItems) { checklistItems.associate { it.id to it.title } }
    val orderedExcluded = remember(excludedItems, checklistItems) {
        PriorityExcludedItems.orderedList(excludedItems, checklistItems.map { it.id })
    }
    val chantingAccent = chantingAccentColor()
    val lectureAccent = lectureAccentColor()
    val todoAccent = dailyTodoAccentColor()

    var editingTarget by remember { mutableStateOf<Pair<PriorityItemKey, String>?>(null) }

    fun labelFor(key: PriorityItemKey): String = when (key) {
        PriorityItemKey.Chanting -> "Chanting"
        PriorityItemKey.Reading -> "Book Reading"
        PriorityItemKey.Lecture -> "Prabhupada Lectures"
        is PriorityItemKey.TodoItem -> checklistTitles[key.itemId] ?: "Daily Todo"
    }

    fun iconFor(key: PriorityItemKey) = when (key) {
        PriorityItemKey.Chanting -> Icons.Default.SelfImprovement
        PriorityItemKey.Reading -> Icons.AutoMirrored.Filled.MenuBook
        PriorityItemKey.Lecture -> Icons.Default.Headphones
        is PriorityItemKey.TodoItem -> Icons.Default.CheckCircle
    }

    fun accentFor(key: PriorityItemKey) = when (key) {
        PriorityItemKey.Chanting -> chantingAccent
        PriorityItemKey.Reading -> lectureAccent
        PriorityItemKey.Lecture -> lectureAccent
        is PriorityItemKey.TodoItem -> todoAccent
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("activity_priority_dialog"),
        title = {
            Text(
                text = "Priority Order",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Higher items open first. Tap any item name to set priority or Skip After time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (tiers.isEmpty()) {
                    Text(
                        text = "No active priority items. Tap + below to restore one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("priority_empty_active_hint")
                    )
                }

                tiers.forEachIndexed { tierIndex, tier ->
                    val isTied = tier.size > 1
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isTied) {
                                "Priority ${tierIndex + 1} (Tied)"
                            } else {
                                "Priority ${tierIndex + 1}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        tier.forEach { key ->
                            val storageTag = key.toStorageKey().lowercase()
                            val label = labelFor(key)
                            val skipRule = skipRules[key]
                            val isSkipEnabled = skipRule?.enabled == true
                            val skipTimeText = if (isSkipEnabled) {
                                "Skip after ${skipRule!!.formatCutoffTime(is24Hour)}"
                            } else {
                                null
                            }
                            val typeSubtitle = if (key is PriorityItemKey.TodoItem) "Daily Todo" else null
                            val icon = iconFor(key)
                            val accent = accentFor(key)

                            val canMoveUp = tierIndex > 0 || isTied
                            val canMoveDown = tierIndex < tiers.lastIndex || isTied
                            val canToggleTie = isTied || tierIndex > 0

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("priority_row_$storageTag"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (isTied) 1.dp else 0.75.dp,
                                    color = if (isTied) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(
                                                role = Role.Button,
                                                onClick = { editingTarget = key to label }
                                            )
                                            .semantics {
                                                contentDescription = if (isSkipEnabled) {
                                                    "Edit priority settings for $label, $skipTimeText"
                                                } else {
                                                    "Edit priority settings for $label"
                                                }
                                            }
                                            .testTag("priority_skip_$storageTag")
                                            .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(accent.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (typeSubtitle != null) {
                                                Text(
                                                    text = typeSubtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (skipTimeText != null) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                    modifier = Modifier.testTag("priority_skip_label_$storageTag")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Schedule,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = skipTimeText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = { onMoveUp(key) },
                                        enabled = canMoveUp,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("priority_up_$storageTag")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowUpward,
                                            contentDescription = "Move $label higher",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveDown(key) },
                                        enabled = canMoveDown,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("priority_down_$storageTag")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDownward,
                                            contentDescription = "Move $label lower",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onToggleTieWithAbove(key) },
                                        enabled = canToggleTie,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("priority_tie_$storageTag")
                                    ) {
                                        Icon(
                                            imageVector = if (isTied) Icons.Default.LinkOff else Icons.Default.Link,
                                            contentDescription = if (isTied) {
                                                "Split $label into its own priority"
                                            } else {
                                                "Tie $label with priority above"
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (orderedExcluded.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "No Priority",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("no_priority_section_header")
                        )
                        orderedExcluded.forEach { key ->
                            val storageTag = key.toStorageKey().lowercase()
                            val label = labelFor(key)
                            val icon = iconFor(key)
                            val accent = accentFor(key)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(0.76f)
                                    .testTag("no_priority_row_$storageTag"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                ),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(
                                                role = Role.Button,
                                                onClick = { editingTarget = key to label }
                                            )
                                            .semantics {
                                                contentDescription = "Edit priority settings for $label, excluded from red dot"
                                            }
                                            .testTag("priority_skip_$storageTag")
                                            .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(accent.copy(alpha = 0.1f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = accent.copy(alpha = 0.7f),
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Excluded from red dot",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onRestoreItem(key) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("priority_restore_$storageTag")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "Restore $label to priority order",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("priority_dialog_done_button")
            ) {
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onResetDefaults,
                modifier = Modifier.testTag("priority_dialog_reset_button")
            ) {
                Text("Reset")
            }
        }
    )

    editingTarget?.let { (itemKey, itemLabel) ->
        val existingRule = skipRules[itemKey] ?: PrioritySkipRule(
            enabled = false,
            cutoffMinutesOfDay = PrioritySkipRule.DEFAULT_CUTOFF_MINUTES_OF_DAY
        )
        val isIncluded = itemKey !in excludedItems
        PrioritySkipRuleDialog(
            itemLabel = itemLabel,
            initialRule = existingRule,
            is24Hour = is24Hour,
            initialIncludedInPriority = isIncluded,
            showIncludeToggle = onUpdateItemSettings != null,
            onSave = { updatedRule ->
                onUpdateSkipRule(itemKey, updatedRule)
                editingTarget = null
            },
            onSaveSettings = { included, updatedRule ->
                if (onUpdateItemSettings != null) {
                    onUpdateItemSettings(itemKey, included, updatedRule)
                } else {
                    onUpdateSkipRule(itemKey, updatedRule)
                }
                editingTarget = null
            },
            onDismiss = { editingTarget = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrioritySkipRuleDialog(
    itemLabel: String,
    initialRule: PrioritySkipRule,
    is24Hour: Boolean,
    onSave: (PrioritySkipRule) -> Unit,
    onDismiss: () -> Unit,
    initialIncludedInPriority: Boolean = true,
    showIncludeToggle: Boolean = false,
    onSaveSettings: ((Boolean, PrioritySkipRule) -> Unit)? = null
) {
    var includedInPriority by remember(initialIncludedInPriority) {
        mutableStateOf(initialIncludedInPriority)
    }
    var enabled by remember(initialRule) { mutableStateOf(initialRule.enabled) }
    val timePickerState = rememberTimePickerState(
        initialHour = initialRule.hourOfDay,
        initialMinute = initialRule.minuteOfHour,
        is24Hour = is24Hour
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("priority_skip_rule_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (showIncludeToggle) "Priority Settings" else "Skip After Time",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = itemLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showIncludeToggle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Include in priority",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Include this item when tapping the red dot",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = includedInPriority,
                            onCheckedChange = { includedInPriority = it },
                            modifier = Modifier.testTag("priority_include_switch")
                        )
                    }
                }

                if (includedInPriority) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable time skip",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Red dot skips this item once cutoff passes",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = enabled,
                            onCheckedChange = { enabled = it },
                            modifier = Modifier.testTag("skip_rule_enable_switch")
                        )
                    }

                    if (enabled) {
                        TimePicker(state = timePickerState)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val minutes = timePickerState.hour * 60 + timePickerState.minute
                    val rule = PrioritySkipRule(
                        enabled = enabled,
                        cutoffMinutesOfDay = minutes
                    )
                    if (onSaveSettings != null) {
                        onSaveSettings(includedInPriority, rule)
                    } else {
                        onSave(rule)
                    }
                },
                modifier = Modifier.testTag("skip_rule_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("skip_rule_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
