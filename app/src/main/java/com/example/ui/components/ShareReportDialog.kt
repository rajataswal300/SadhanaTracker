package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ShareFieldOption(
    val key: String,
    val label: String,
    val selected: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareReportDialog(
    title: String,
    reportText: String,
    onDismiss: () -> Unit,
    fieldOptions: List<ShareFieldOption> = emptyList(),
    onToggleField: ((String) -> Unit)? = null,
    customHeader: String = "",
    onHeaderChange: ((String) -> Unit)? = null,
    customFooter: String = "",
    onFooterChange: ((String) -> Unit)? = null,
    includeAppFooter: Boolean = true,
    onToggleAppFooter: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    var isCustomizeExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Share this report with your friends to stay mutually inspired:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val hasFieldCustomization = fieldOptions.isNotEmpty() && onToggleField != null
                val hasHeaderFooterCustomization =
                    onHeaderChange != null || onFooterChange != null || onToggleAppFooter != null
                if (hasFieldCustomization || hasHeaderFooterCustomization) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val selectedCount = fieldOptions.count { it.selected }
                    val headerLabel = if (hasFieldCustomization) {
                        "Customize fields ($selectedCount/${fieldOptions.size})"
                    } else {
                        "Customize header & footer"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { isCustomizeExpanded = !isCustomizeExpanded }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("share_customize_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = headerLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Icon(
                                    imageVector = if (isCustomizeExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (isCustomizeExpanded) "Collapse customize options" else "Expand customize options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AnimatedVisibility(visible = isCustomizeExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Saved automatically for future shares:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (hasFieldCustomization) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            fieldOptions.forEach { option ->
                                                FilterChip(
                                                    selected = option.selected,
                                                    onClick = { onToggleField?.invoke(option.key) },
                                                    label = {
                                                        Text(
                                                            text = option.label,
                                                            fontSize = 11.sp
                                                        )
                                                    },
                                                    leadingIcon = if (option.selected) {
                                                        {
                                                            Icon(
                                                                imageVector = Icons.Default.Check,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                        }
                                                    } else {
                                                        null
                                                    },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                    ),
                                                    modifier = Modifier.testTag("share_field_chip_${option.key.lowercase()}")
                                                )
                                            }
                                        }
                                        if (selectedCount == 0) {
                                            Text(
                                                text = "No activity fields selected — sharing title, header & footer only.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }

                                    if (hasFieldCustomization && hasHeaderFooterCustomization) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        )
                                    }

                                    if (hasHeaderFooterCustomization) {
                                        Text(
                                            text = "Header & Footer",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )

                                        if (onHeaderChange != null) {
                                            OutlinedTextField(
                                                value = customHeader,
                                                onValueChange = onHeaderChange,
                                                label = { Text("Custom Header (optional)") },
                                                placeholder = { Text("e.g., Haribol Prabhujis!") },
                                                maxLines = 3,
                                                shape = RoundedCornerShape(10.dp),
                                                textStyle = MaterialTheme.typography.bodySmall,
                                                trailingIcon = if (customHeader.isNotEmpty()) {
                                                    {
                                                        IconButton(
                                                            onClick = { onHeaderChange("") },
                                                            modifier = Modifier.testTag("share_clear_header_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Clear,
                                                                contentDescription = "Clear custom header",
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    null
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("share_header_input")
                                            )
                                        }

                                        if (onFooterChange != null) {
                                            OutlinedTextField(
                                                value = customFooter,
                                                onValueChange = onFooterChange,
                                                label = { Text("Custom Footer (optional)") },
                                                placeholder = { Text("e.g., Hare Krishna, stay steady") },
                                                maxLines = 3,
                                                shape = RoundedCornerShape(10.dp),
                                                textStyle = MaterialTheme.typography.bodySmall,
                                                trailingIcon = if (customFooter.isNotEmpty()) {
                                                    {
                                                        IconButton(
                                                            onClick = { onFooterChange("") },
                                                            modifier = Modifier.testTag("share_clear_footer_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Clear,
                                                                contentDescription = "Clear custom footer",
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    null
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("share_footer_input")
                                            )
                                        }

                                        if (onToggleAppFooter != null) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .minimumInteractiveComponentSize()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onToggleAppFooter(!includeAppFooter) }
                                                    .padding(vertical = 4.dp)
                                                    .testTag("share_app_footer_toggle"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Include \"Logged with Daily Sadhana Tracker\"",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 8.dp)
                                                )
                                                Switch(
                                                    checked = includeAppFooter,
                                                    onCheckedChange = onToggleAppFooter,
                                                    modifier = Modifier.testTag("share_app_footer_switch")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(14.dp)
                ) {
                    Text(
                        text = reportText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("share_report_preview_text")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sendIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        putExtra(Intent.EXTRA_TEXT, reportText)
                        type = "text/plain"
                    }
                    val shareIntent = Intent.createChooser(sendIntent, "Share Daily Report")
                    context.startActivity(shareIntent)
                    onDismiss()
                },
                modifier = Modifier.testTag("share_apps_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share")
            }
        },
        dismissButton = {
            Row {
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Daily Sadhana Report", reportText)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Report copied to clipboard!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("copy_clipboard_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy")
                }
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_share_dialog_button")
                ) {
                    Text("Close")
                }
            }
        }
    )
}
