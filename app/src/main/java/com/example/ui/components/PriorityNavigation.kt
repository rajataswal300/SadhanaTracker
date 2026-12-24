package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.screens.SadhanaSubFilter
import com.example.ui.viewmodel.PriorityChoiceOption
import com.example.ui.viewmodel.QuickPulsePriorityAction

const val MSG_ALL_PRIORITY_TASKS_COMPLETED = "All priority sadhana tasks completed for today"
const val MSG_ONLY_CURRENT_PRIORITY_REMAINING = "This is the only remaining priority task"

fun dispatchQuickPulsePriorityAction(
    context: Context,
    action: QuickPulsePriorityAction,
    onNavigateToSadhana: (SadhanaSubFilter) -> Unit,
    onNavigateToDailyTodo: () -> Unit,
    onShowReadingOrLectureDialog: (QuickPulsePriorityAction.ChooseReadingOrLecture) -> Unit,
    onShowMultiPriorityDialog: (QuickPulsePriorityAction.ChoosePriorityOptions) -> Unit = {}
) {
    when (action) {
        QuickPulsePriorityAction.OpenChanting ->
            onNavigateToSadhana(SadhanaSubFilter.CHANTING)
        QuickPulsePriorityAction.OpenReading ->
            onNavigateToSadhana(SadhanaSubFilter.READING)
        QuickPulsePriorityAction.OpenLecture ->
            onNavigateToSadhana(SadhanaSubFilter.LECTURES)
        is QuickPulsePriorityAction.ChooseReadingOrLecture ->
            onShowReadingOrLectureDialog(action)
        is QuickPulsePriorityAction.ChoosePriorityOptions ->
            onShowMultiPriorityDialog(action)
        QuickPulsePriorityAction.OpenDailyTodo ->
            onNavigateToDailyTodo()
        QuickPulsePriorityAction.OnlyCurrentRemaining ->
            Toast.makeText(
                context,
                MSG_ONLY_CURRENT_PRIORITY_REMAINING,
                Toast.LENGTH_SHORT
            ).show()
        QuickPulsePriorityAction.AllCompleted ->
            Toast.makeText(
                context,
                MSG_ALL_PRIORITY_TASKS_COMPLETED,
                Toast.LENGTH_SHORT
            ).show()
    }
}

@Composable
fun ReadingOrLecturePriorityDialog(
    todayReadingMinutes: Long,
    targetReadingMinutes: Long,
    onChooseReading: () -> Unit,
    onChooseLecture: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reading_or_lecture_priority_dialog"),
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onChooseReading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("priority_choice_reading_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Book Reading",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Today: ${TimerHelpers.formatMinutes(todayReadingMinutes)} / Target: ${TimerHelpers.formatMinutes(targetReadingMinutes)} avg",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onChooseLecture,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("priority_choice_lecture_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Headphones,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Prabhupada Lectures",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("priority_choice_dismiss_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun MultiPriorityChoiceDialog(
    options: List<PriorityChoiceOption>,
    onSelectOption: (PriorityChoiceOption) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("multi_priority_choice_dialog"),
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                options.forEach { option ->
                    val (icon, title, subtitle, tag) = when (option) {
                        PriorityChoiceOption.Chanting -> Quad(
                            Icons.Default.SelfImprovement,
                            "Chanting",
                            "Before 12:00 PM",
                            "priority_choice_chanting_button"
                        )
                        is PriorityChoiceOption.Reading -> Quad(
                            Icons.AutoMirrored.Filled.MenuBook,
                            "Book Reading",
                            "Today: ${TimerHelpers.formatMinutes(option.todayReadingMinutes)} / Target: ${TimerHelpers.formatMinutes(option.targetReadingMinutes)} avg",
                            "priority_choice_reading_button"
                        )
                        PriorityChoiceOption.Lecture -> Quad(
                            Icons.Default.Headphones,
                            "Prabhupada Lectures",
                            null,
                            "priority_choice_lecture_button"
                        )
                        is PriorityChoiceOption.TodoItem -> Quad(
                            Icons.Default.CheckCircle,
                            option.title,
                            "Daily Todo",
                            "priority_choice_todo_${option.itemId}_button"
                        )
                    }
                    FilledTonalButton(
                        onClick = { onSelectOption(option) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag(tag),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (subtitle != null) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("multi_priority_choice_dismiss_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
