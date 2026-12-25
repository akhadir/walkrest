package com.akhadir.walkrest.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akhadir.walkrest.MainViewModel
import com.akhadir.walkrest.RunUi
import com.akhadir.walkrest.core.TimerLogic
import com.akhadir.walkrest.data.ActiveTimer
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalkRestAppUI(vm: MainViewModel) {
    val prefs by vm.timerPrefs.collectAsState()
    val active by vm.activeTimer.collectAsState()
    val runs by vm.runs.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Timer", "Run logs")

    val todayKey = TimerLogic.dateKey(System.currentTimeMillis())
    val todayCount = runs.count {
        val phase = it.phase ?: "walk"
        phase.equals("walk", ignoreCase = true) && it.dateKey == todayKey
    }

    MaterialTheme(colorScheme = lightScheme()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Walk & Rest", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFFF4F8FF),
                        titleContentColor = Color(0xFF1A2B4A)
                    )
                )
            },
            containerColor = Color(0xFFF4F8FF)
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
            ) {
                TabRow(selectedTabIndex = selectedTab, containerColor = Color(0xFFF4F8FF)) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title) }
                        )
                    }
                }

                when (selectedTab) {
                    0 -> TimerTab(
                        vm = vm,
                        prefsDuration = prefs.durationMinutes,
                        active = active,
                        todayCount = todayCount,
                        hourlyEnabled = prefs.hourlyReminderEnabled,
                        hourlyEnabledAt = prefs.hourlyReminderEnabledAt
                    )

                    1 -> LogsTab(
                        runs = runs,
                        todayCount = todayCount,
                        onDelete = { vm.deleteRun(it) },
                        onClear = { vm.clearAllRuns() }
                    )
                }
            }
        }
    }
}

@Composable
private fun TimerTab(
    vm: MainViewModel,
    prefsDuration: Int,
    active: ActiveTimer,
    todayCount: Int,
    hourlyEnabled: Boolean,
    hourlyEnabledAt: Long
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active.phaseState, active.targetEnd) {
        while (active.isRunning()) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
        now = System.currentTimeMillis()
    }
    // also tick while in done state so "finished X ago" updates
    LaunchedEffect(active.phaseState) {
        while (active.isDone()) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
    }

    var durationText by rememberSaveable(prefsDuration) { mutableStateOf(prefsDuration.toString()) }

    val isIdle = active.phaseState == "IDLE"
    val isWalkRunning = active.phaseState == "WALK_RUNNING"
    val isRestRunning = active.phaseState == "REST_RUNNING"
    val isWalkDone = active.phaseState == "WALK_DONE"
    val isRestDone = active.phaseState == "REST_DONE"
    val isRunning = isWalkRunning || isRestRunning
    val isDone = isWalkDone || isRestDone

    val remainingMs = if (active.targetEnd > 0L) active.targetEnd - now else prefsDuration * 60_000L
    val isOvertime = isRunning && remainingMs <= 0L
    val displayMs = if (isIdle) prefsDuration * 60_000L else abs(remainingMs)

    val phaseLabel = when {
        active.phase == "walk" || isWalkRunning || isWalkDone -> "Walk"
        active.phase == "rest" || isRestRunning || isRestDone -> "Rest"
        else -> "Walk"
    }
    val statusText = when {
        isWalkRunning && !isOvertime -> "Walking... time left"
        isWalkRunning && isOvertime -> "Walk time is up (overtime)"
        isWalkDone -> "Walk complete - start rest or end cycle"
        isRestRunning && !isOvertime -> "Resting... time left"
        isRestRunning && isOvertime -> "Rest time is up (overtime)"
        isRestDone -> "Rest complete - start next walk or end cycle"
        else -> "Ready to start a walk"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "Today walks",
                    value = todayCount.toString(),
                    sub = if (todayCount == 1) "walk completed" else "walks completed"
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "Duration",
                    value = "$prefsDuration min",
                    sub = "walk & rest"
                )
            }
        }

        item {
            HourlyReminderCard(
                enabled = hourlyEnabled,
                enabledAt = hourlyEnabledAt,
                onToggle = { vm.toggleHourlyReminder(it) }
            )
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PhasePill(phaseLabel = phaseLabel, isOvertime = isOvertime && isRunning)

                    Spacer(Modifier.height(12.dp))

                    val mm = (displayMs / 60_000L).toInt()
                    val ss = ((displayMs % 60_000L) / 1000L).toInt()
                    val sign = if (isOvertime) "-" else ""
                    Text(
                        text = "%s%02d:%02d".format(sign, mm, ss),
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isOvertime -> Color(0xFFB3261E)
                            isWalkRunning -> Color(0xFF1B7F4A)
                            isRestRunning -> Color(0xFF1A5FB4)
                            else -> Color(0xFF1A2B4A)
                        }
                    )

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF5A6B7C),
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(18.dp))

                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { v ->
                            durationText = v.filter { it.isDigit() }.take(3)
                        },
                        label = { Text("Duration (minutes)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(14.dp))

                    if (isIdle) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val mins = TimerLogic.normalizeDurationMinutes(durationText.toDoubleOrNull() ?: prefsDuration.toDouble())
                                    durationText = mins.toString()
                                    vm.startWalk(mins)
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B7F4A))
                            ) { Text("Start walk") }

                            OutlinedButton(
                                onClick = {
                                    val mins = TimerLogic.normalizeDurationMinutes(durationText.toDoubleOrNull() ?: prefsDuration.toDouble())
                                    durationText = mins.toString()
                                    vm.setDurationMinutes(mins)
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Save duration") }
                        }
                    }

                    if (isWalkRunning) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { vm.resetWalk() }, modifier = Modifier.weight(1f)) { Text("Reset walk") }
                            Button(
                                onClick = { vm.endCycle() },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E))
                            ) { Text("End cycle") }
                        }
                    }

                    if (isWalkDone) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val mins = TimerLogic.normalizeDurationMinutes(durationText.toDoubleOrNull() ?: prefsDuration.toDouble())
                                    durationText = mins.toString()
                                    vm.startRest(mins)
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A5FB4))
                            ) { Text("Start rest") }
                            OutlinedButton(onClick = { vm.endCycle() }, modifier = Modifier.weight(1f)) { Text("End cycle") }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { vm.resetWalk() }, modifier = Modifier.fillMaxWidth()) { Text("Restart walk") }
                    }

                    if (isRestRunning) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { vm.skipRest() }, modifier = Modifier.weight(1f)) { Text("Skip rest") }
                            Button(
                                onClick = { vm.endCycle() },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E))
                            ) { Text("End cycle") }
                        }
                    }

                    if (isRestDone) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val mins = TimerLogic.normalizeDurationMinutes(durationText.toDoubleOrNull() ?: prefsDuration.toDouble())
                                    durationText = mins.toString()
                                    vm.startWalk(mins)
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B7F4A))
                            ) { Text("Start walk") }
                            OutlinedButton(onClick = { vm.endCycle() }, modifier = Modifier.weight(1f)) { Text("End cycle") }
                        }
                    }

                    if (isDone) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { vm.stopAlarm() }, modifier = Modifier.fillMaxWidth()) {
                            Text("Stop alarm sound")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "The ticking notification stays active while a timer runs. When time is up, an alarm sound and notification will alert you until you stop it.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF5A6B7C),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun StatCard(modifier: Modifier = Modifier, label: String, value: String, sub: String) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label.uppercase(Locale.ROOT), style = MaterialTheme.typography.labelSmall, color = Color(0xFF6B7C8F), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16283F))
            Spacer(Modifier.height(2.dp))
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Color(0xFF6B7C8F))
        }
    }
}

@Composable
private fun HourlyReminderCard(enabled: Boolean, enabledAt: Long, onToggle: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (enabled) Color(0xFFEDF7F1) else Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Hourly walk reminder", fontWeight = FontWeight.SemiBold, color = Color(0xFF16283F))
                Spacer(Modifier.height(4.dp))
                val sub = if (enabled && enabledAt > 0L) {
                    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                    "Every 1 hour from ${fmt.format(Date(enabledAt))}. Alarm + notification."
                } else {
                    "Get an alarm and notification every 1 hour from when you turn this on."
                }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6B7C))
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun PhasePill(phaseLabel: String, isOvertime: Boolean) {
    val (bg, fg, text) = when {
        isOvertime -> Triple(Color(0xFFFDECEC), Color(0xFFB3261E), "$phaseLabel · overtime")
        phaseLabel == "Rest" -> Triple(Color(0xFFEAF2FF), Color(0xFF1A5FB4), phaseLabel)
        else -> Triple(Color(0xFFEDF7F1), Color(0xFF1B7F4A), phaseLabel)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(text = text, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

@Composable
private fun LogsTab(
    runs: List<RunUi>,
    todayCount: Int,
    onDelete: (Long) -> Unit,
    onClear: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    val todayKey = TimerLogic.dateKey(System.currentTimeMillis())
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy, HH:mm:ss", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Run logs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("$todayCount walk(s) today · ${runs.size} total", style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6B7C))
            }
            if (runs.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) { Text("Clear all") }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (runs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No runs yet. Start a walk to create a log.", color = Color(0xFF6B7C8F))
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                itemsIndexed(runs.reversed(), key = { _, item -> item.id }) { index, run ->
                    val phase = (run.phase ?: "walk")
                    val isWalk = phase.equals("walk", ignoreCase = true)
                    val phaseName = if (isWalk) "Walk" else "Rest"
                    val isToday = run.dateKey == todayKey
                    val mins = (run.durationMs / 60_000L).toInt()
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(phaseName, fontWeight = FontWeight.SemiBold, color = if (isWalk) Color(0xFF1B7F4A) else Color(0xFF1A5FB4))
                                    Spacer(Modifier.width(8.dp))
                                    if (isToday) Tag("Today", walk = null)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${dateFmt.format(Date(run.startedAt))} · ${mins} min",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF5A6B7C)
                                )
                            }
                            TextButton(onClick = { onDelete(run.id) }) { Text("Delete") }
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all run logs?") },
            text = { Text("This will remove all saved run logs from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun Tag(text: String, walk: Boolean?) {
    val (bg, fg) = when (walk) {
        true -> Color(0xFFEDF7F1) to Color(0xFF1B7F4A)
        false -> Color(0xFFF8FAFC) to Color(0xFF384A5C)
        null -> Color(0xFFF1F3F5) to Color(0xFF5A6B7C)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text = text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun lightScheme() = lightColorScheme(
    primary = Color(0xFF1A5FB4),
    secondary = Color(0xFF1B7F4A),
    background = Color(0xFFF4F8FF),
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color(0xFF16283F),
    onSurface = Color(0xFF16283F)
)
