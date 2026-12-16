package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActivitySession
import com.example.ui.util.rememberSadhanaHaptics
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ActiveSessionBanner(
    activeSessions: List<ActivitySession>,
    tickerTimeFlow: StateFlow<Long>,
    onStopSession: (Long) -> Unit
) {
    val haptics = rememberSadhanaHaptics()
    AnimatedVisibility(
        visible = activeSessions.isNotEmpty(),
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            activeSessions.forEach { session ->
                val isSleep = session.activityType == "SLEEP"

                val bannerTitle = if (isSleep) {
                    if (session.subType == "NAP" || session.subType == "DAY_NAP") "Daytime Nap in Progress" else "Sleeping in Progress"
                } else {
                    if (!session.bookTitle.isNullOrBlank()) "Reading: ${session.bookTitle}" else "Book Reading in Progress"
                }

                val stopButtonLabel = if (isSleep) "Wake Up" else "Finish Reading"

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("active_session_${session.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSleep) Color(0xFF1A237E) else Color(0xFFE65100)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isSleep) Icons.Default.Bedtime else Icons.Default.MenuBook,
                                contentDescription = null,
                                tint = Color(0xFFF7F1E8),
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(Color(0xFFF7F1E8).copy(alpha = 0.2f), CircleShape)
                                    .padding(6.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = bannerTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFF7F1E8).copy(alpha = 0.88f),
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                LiveElapsedTimerText(
                                    startTimeMillis = session.startTimeMillis,
                                    tickerTimeFlow = tickerTimeFlow
                                )
                            }
                        }

                        Button(
                            onClick = {
                                haptics.timerAction()
                                onStopSession(session.id)
                            },
                            modifier = Modifier
                                .testTag("stop_session_button_${session.id}"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFF7F1E8),
                                contentColor = if (isSleep) Color(0xFF1A237E) else Color(0xFFB84A27)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stopButtonLabel, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveElapsedTimerText(
    startTimeMillis: Long,
    tickerTimeFlow: StateFlow<Long>
) {
    val currentTickerTime by tickerTimeFlow.collectAsStateWithLifecycle()
    val elapsedMs = (currentTickerTime - startTimeMillis).coerceAtLeast(0L)
    val elapsedStr = TimerHelpers.formatElapsed(elapsedMs)
    Text(
        text = elapsedStr,
        style = MaterialTheme.typography.titleLarge.copy(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp
        ),
        color = Color(0xFFF7F1E8)
    )
}

