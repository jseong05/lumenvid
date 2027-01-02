package com.lumenvid.app.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lumenvid.app.R
import com.lumenvid.domain.study.StudyPhase
import com.lumenvid.domain.study.StudyTimer

/**
 * Phase 6 (UI-02): Home-tab study card — Pomodoro timer (25/5, 50/10, custom
 * minutes) + gentle per-profile daily watch limit. Everything below the fold of
 * normal browsing; nothing here force-stops playback.
 */
@Composable
fun StudySection(
    viewModel: StudyViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val timer = state.timer

    var focusInput by remember { mutableStateOf("25") }
    var breakInput by remember { mutableStateOf("5") }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.timer_section_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = if (timer.phase == StudyPhase.FOCUS) {
                    stringResource(R.string.timer_phase_focus)
                } else {
                    stringResource(R.string.timer_phase_break)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
            Text(
                text = StudyTimer.formatClock(timer.remainingSeconds),
                style = MaterialTheme.typography.displaySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::toggleTimer) {
                    Text(
                        stringResource(
                            if (timer.running) R.string.timer_pause else R.string.timer_start
                        )
                    )
                }
                OutlinedButton(onClick = viewModel::resetTimer) {
                    Text(stringResource(R.string.timer_reset))
                }
            }
            Text(
                text = stringResource(R.string.timer_completed, timer.completedFocusSessions),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                AssistChip(
                    onClick = {
                        viewModel.selectPreset(
                            StudyTimer.PRESET_FOCUS_25,
                            StudyTimer.PRESET_BREAK_5
                        )
                    },
                    label = { Text(stringResource(R.string.timer_preset_25_5)) }
                )
                AssistChip(
                    onClick = {
                        viewModel.selectPreset(
                            StudyTimer.PRESET_FOCUS_50,
                            StudyTimer.PRESET_BREAK_10
                        )
                    },
                    label = { Text(stringResource(R.string.timer_preset_50_10)) }
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                OutlinedTextField(
                    value = focusInput,
                    onValueChange = { focusInput = it },
                    label = { Text(stringResource(R.string.timer_focus_minutes)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = breakInput,
                    onValueChange = { breakInput = it },
                    label = { Text(stringResource(R.string.timer_break_minutes)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(onClick = {
                    viewModel.selectPreset(
                        focusInput.trim().toIntOrNull() ?: StudyTimer.PRESET_FOCUS_25,
                        breakInput.trim().toIntOrNull() ?: StudyTimer.PRESET_BREAK_5
                    )
                }) { Text(stringResource(R.string.timer_apply)) }
            }

            // ---- daily watch limit (per-profile DataStore) ----
            Column(modifier = Modifier.padding(top = 16.dp)) {
                Text(
                    text = stringResource(R.string.limit_section_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = if (state.dailyLimitMinutes > 0) {
                        stringResource(R.string.limit_today, state.watchedMinutesToday)
                    } else {
                        stringResource(R.string.limit_off)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
                if (state.limitStatus.limitReached) {
                    Text(
                        text = stringResource(R.string.limit_reached),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    OutlinedTextField(
                        value = state.limitInput,
                        onValueChange = viewModel::onLimitInputChange,
                        label = { Text(stringResource(R.string.limit_input_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = viewModel::saveDailyLimit) {
                        Text(stringResource(R.string.limit_set))
                    }
                }
                if (state.limitSavedMessage) {
                    Text(
                        text = stringResource(R.string.limit_saved),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
