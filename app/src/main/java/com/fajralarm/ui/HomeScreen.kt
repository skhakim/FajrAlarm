package com.fajralarm.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.fajralarm.alarm.AlarmScheduler
import com.fajralarm.alarm.Plan
import com.fajralarm.alarm.Ring
import com.fajralarm.alarm.RingService
import com.fajralarm.core.FajrPlan
import com.fajralarm.core.LocationHelper
import com.fajralarm.core.Method
import com.fajralarm.core.Place
import com.fajralarm.core.Settings
import com.fajralarm.core.Tracks
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlin.math.roundToInt

private fun fmtTime(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

private fun fmtIn(ms: Long): String {
    val m = (ms / 60_000.0).roundToInt().coerceAtLeast(0)
    return when {
        m <= 0 -> "any moment now"
        m < 60 -> "in ${m}m"
        else -> "in ${m / 60}h ${m % 60}m"
    }
}

private fun fmtCoord(v: Double, pos: String, neg: String) = "%.2f°%s".format(abs(v), if (v >= 0) pos else neg)

@Composable
fun HomeScreen(resumeTick: Int) {
    val ctx = LocalContext.current
    val s = remember { Settings(ctx) }
    var rev by remember { mutableIntStateOf(0) } // bump after any change so derived data is recomputed
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var locating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); now = System.currentTimeMillis() } }

    fun changed() { AlarmScheduler.reschedule(ctx); rev++ }

    fun refreshLocation() {
        locating = true
        LocationHelper.refresh(ctx) { p ->
            locating = false
            if (p != null) s.autoPlace = p
            changed()
        }
    }

    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) refreshLocation() else rev++
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { rev++ }

    LaunchedEffect(Unit) {
        if (s.autoLocation) {
            if (LocationHelper.hasPermission(ctx)) refreshLocation()
            else locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    val plan = remember(rev, now / 60_000, resumeTick) { AlarmScheduler.nextPlan(s, now) }
    val solvedToday = remember(rev, now / 3_600_000, resumeTick) { s.solvedDay >= LocalDate.now().toString() }
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val needNotif = remember(rev, resumeTick) {
        Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    }
    val needFullScreen = remember(rev, resumeTick) { Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent() }
    val needLocation = remember(rev, resumeTick) { s.autoLocation && !LocationHelper.hasPermission(ctx) }
    val needExact = remember(rev, resumeTick) { s.alarmsBlocked }

    val insets = WindowInsets.systemBars.asPaddingValues()
    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = insets.calculateTopPadding() + 16.dp, bottom = insets.calculateBottomPadding() + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text("Fajr", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text("Wake up for the dawn prayer", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Hero(plan, now, solvedToday, s.enabled, s.place != null) }

        if (needLocation || needNotif || needFullScreen || needExact) {
            item {
                SectionCard("Finish setup", warn = true) {
                    if (needLocation) SetupRow("Location, to compute Fajr for where you are", "Allow") {
                        locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                    if (needNotif) SetupRow("Notifications, so the alarm screen can appear", "Allow") {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (needExact) SetupRow("Alarms & reminders permission, so alarms can ring on time", "Open") {
                        ctx.startActivity(
                            Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")),
                        )
                    }
                    if (needFullScreen) SetupRow("Full-screen alarm over the lock screen", "Open") {
                        ctx.startActivity(
                            Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")),
                        )
                    }
                }
            }
        }

        item {
            var enabled by remember { mutableStateOf(s.enabled) }
            var count by remember { mutableIntStateOf(s.alarmCount) }
            var sentences by remember { mutableIntStateOf(s.sentencesToSolve) }
            SectionCard("Alarms") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Fajr alarms", style = MaterialTheme.typography.bodyLarge)
                        Text("Repeats every day", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = enabled, onCheckedChange = { enabled = it; s.enabled = it; changed() })
                }
                Stepper(
                    "Number of alarms", count, 1..FajrPlan.MAX_ALARMS,
                    "Evenly spaced from 5 min after Fajr to 5 min before sunrise",
                ) { count = it; s.alarmCount = it; changed() }
                Stepper(
                    "Sentences to sort", sentences, 1..5,
                    "Needed to stop an alarm. Solving it cancels the rest of that day's Fajr alarms",
                ) { sentences = it; s.sentencesToSolve = it; rev++ }
                if (plan != null) AlarmChips(plan, now)
            }
        }

        item {
            var method by remember { mutableStateOf(s.method) }
            var custom by remember { mutableFloatStateOf(s.customAngle) }
            var menu by remember { mutableStateOf(false) }
            SectionCard("Fajr angle") {
                Box {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(method.label, Modifier.weight(1f), textAlign = TextAlign.Start)
                        Icon(Icons.Filled.KeyboardArrowDown, null)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        Method.entries.forEach { m ->
                            DropdownMenuItem(text = { Text(m.label) }, onClick = {
                                method = m; s.method = m; menu = false; changed()
                            })
                        }
                    }
                }
                if (method == Method.CUSTOM) {
                    Text("%.1f° below the horizon".format(custom), style = MaterialTheme.typography.titleMedium)
                    Slider(
                        value = custom, valueRange = 10f..22f,
                        onValueChange = { custom = (it * 10).roundToInt() / 10f },
                        onValueChangeFinished = { s.customAngle = custom; changed() },
                    )
                }
                Text(
                    "A larger angle means an earlier Fajr. Pick the convention your local mosque follows.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            var auto by remember { mutableStateOf(s.autoLocation) }
            var latText by remember { mutableStateOf((s.manualPlace ?: s.autoPlace)?.lat?.toString() ?: "") }
            var lngText by remember { mutableStateOf((s.manualPlace ?: s.autoPlace)?.lng?.toString() ?: "") }
            fun commitManual() {
                val la = latText.toDoubleOrNull()
                val lo = lngText.toDoubleOrNull()
                if (la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0) {
                    s.manualPlace = Place(la, lo)
                    changed()
                }
            }
            SectionCard("Location") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Detect automatically", style = MaterialTheme.typography.bodyLarge)
                        val p = remember(rev) { s.place }
                        Text(
                            if (p == null) "No location yet"
                            else "${fmtCoord(p.lat, "N", "S")} · ${fmtCoord(p.lng, "E", "W")} · ${ZoneId.systemDefault().id}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = auto, onCheckedChange = {
                        auto = it; s.autoLocation = it
                        if (it) {
                            if (LocationHelper.hasPermission(ctx)) refreshLocation()
                            else locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        }
                        changed()
                    })
                }
                if (auto) {
                    FilledTonalButton(
                        onClick = {
                            if (LocationHelper.hasPermission(ctx)) refreshLocation()
                            else locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        },
                        enabled = !locating,
                    ) {
                        Icon(Icons.Filled.Refresh, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (locating) "Locating…" else "Update location")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = latText, onValueChange = { latText = it; commitManual() },
                            label = { Text("Latitude") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        OutlinedTextField(
                            value = lngText, onValueChange = { lngText = it; commitManual() },
                            label = { Text("Longitude") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                }
            }
        }

        item {
            var sound by remember { mutableStateOf(s.soundId) }
            var playing by remember { mutableStateOf<String?>(null) }
            val preview = remember { PreviewPlayer(ctx) }
            DisposableEffect(Unit) { onDispose { preview.stop() } }
            SectionCard("Alarm sound") {
                Tracks.all.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().clickable { sound = t.id; s.soundId = t.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = sound == t.id, onClick = { sound = t.id; s.soundId = t.id })
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.bodyLarge)
                            Text(t.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {
                            if (playing == t.id) { preview.stop(); playing = null }
                            else { playing = t.id; preview.play(t.res) { playing = null } }
                        }) {
                            Icon(if (playing == t.id) Icons.Filled.Close else Icons.Filled.PlayArrow, "Preview ${t.title}")
                        }
                    }
                }
                Text(
                    "Volume follows your phone's Alarm volume. All tracks are original, CC0 (public domain).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Button(
                onClick = {
                    val r = Ring("", 0, 1, test = true)
                    ContextCompat.startForegroundService(ctx, RingService.startIntent(ctx, r.planDate, r.index, r.total, r.test))
                    ctx.startActivity(RingService.ringActivityIntent(ctx, r))
                },
                modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(18.dp),
            ) { Text("Test an alarm now", fontSize = 16.sp) }
        }
    }
}

// ------------------------------------------------------------------ pieces

@Composable
private fun SectionCard(title: String, warn: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (warn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (warn) {
                    Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    title, style = MaterialTheme.typography.titleMedium,
                    color = if (warn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                )
            }
            content()
        }
    }
}

@Composable
private fun SetupRow(text: String, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimaryContainer)
        Button(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, sub: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalIconButton(onClick = { if (value > range.first) onChange(value - 1) }) {
            Text("−", fontSize = 22.sp)
        }
        Text("$value", Modifier.widthIn(min = 44.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        FilledTonalIconButton(onClick = { if (value < range.last) onChange(value + 1) }) {
            Icon(Icons.Filled.Add, "More")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmChips(plan: Plan, now: Long) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        plan.times.forEach { t ->
            val past = t <= now
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (past) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    fmtTime(t), Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelLarge,
                    textDecoration = if (past) TextDecoration.LineThrough else null,
                    color = if (past) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f)
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun Hero(plan: Plan?, now: Long, solvedToday: Boolean, enabled: Boolean, hasPlace: Boolean) {
    val white = Color.White
    Box(
        Modifier.fillMaxWidth().background(
            Brush.verticalGradient(listOf(Color(0xFF151A45), Color(0xFF3F2C63), Color(0xFF9C4F58), Color(0xFFD9824E))),
            RoundedCornerShape(28.dp),
        ).padding(22.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val next = plan?.times?.firstOrNull { it > now }
            val day = when {
                plan == null -> ""
                plan.date == LocalDate.now() -> "Today"
                plan.date == LocalDate.now().plusDays(1) -> "Tomorrow"
                else -> plan.date.toString()
            }
            Text(
                when {
                    !hasPlace -> "Set your location"
                    !enabled -> "Alarms are off"
                    next == null -> "No alarm scheduled"
                    else -> "Next alarm · $day"
                },
                color = white.copy(alpha = .75f), fontSize = 14.sp,
            )
            if (next != null && enabled) {
                Text(fmtTime(next), color = white, style = MaterialTheme.typography.displayLarge)
                Text(fmtIn(next - now), color = white.copy(alpha = .85f), fontSize = 16.sp)
            }
            if (solvedToday) {
                Surface(shape = RoundedCornerShape(50), color = white.copy(alpha = .18f)) {
                    Text(
                        "✓ Fajr done today. The rest of today's alarms are cancelled",
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = white, fontSize = 13.sp,
                    )
                }
            }
            if (plan != null) {
                Spacer(Modifier.height(10.dp))
                DawnTimeline(plan, now)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Fajr", color = white.copy(alpha = .7f), fontSize = 12.sp)
                        Text(fmtTime(plan.sun.fajr), color = white, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Sunrise", color = white.copy(alpha = .7f), fontSize = 12.sp)
                        Text(fmtTime(plan.sun.sunrise), color = white, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    }
                }
            }
        }
    }
}

/** Fajr → sunrise bar with a dot per alarm and a marker for "now". */
@Composable
private fun DawnTimeline(plan: Plan, now: Long) {
    Canvas(Modifier.fillMaxWidth().height(40.dp)) {
        val pad = 8.dp.toPx()
        val a = plan.sun.fajr.toDouble()
        val b = plan.sun.sunrise.toDouble()
        fun x(t: Long) = pad + (((t - a) / (b - a)).coerceIn(0.0, 1.0).toFloat()) * (size.width - 2 * pad)
        val y = size.height / 2
        drawLine(Color.White.copy(alpha = .22f), Offset(pad, y), Offset(size.width - pad, y), 8.dp.toPx(), cap = StrokeCap.Round)
        plan.times.forEach { t ->
            drawCircle(if (t <= now) Color.White.copy(alpha = .35f) else Color.White, 5.dp.toPx(), Offset(x(t), y))
        }
        if (now in plan.sun.fajr..plan.sun.sunrise) {
            drawLine(Color(0xFFFFC857), Offset(x(now), y - 15.dp.toPx()), Offset(x(now), y + 15.dp.toPx()), 3.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/** Plays a track once so you can audition it. */
private class PreviewPlayer(private val ctx: Context) {
    private var mp: MediaPlayer? = null

    fun play(res: Int, onEnd: () -> Unit) {
        stop()
        ctx.resources.openRawResourceFd(res).use { afd ->
            mp = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                setOnCompletionListener { this@PreviewPlayer.stop(); onEnd() }
                prepare()
                start()
            }
        }
    }

    fun stop() {
        mp?.run { runCatching { stop() }; release() }
        mp = null
    }
}
