package com.fajralarm.alarm

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fajralarm.core.Sentences
import com.fajralarm.core.Settings
import com.fajralarm.ui.FajrTheme
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.random.Random

/**
 * Full-screen alarm UI. The alarm cannot be stopped until the required number of
 * scrambled sentences have been rebuilt, word by word, in the right order.
 */
class RingActivity : ComponentActivity() {
    private var planDate by mutableStateOf("")
    private var index by mutableIntStateOf(0)
    private var total by mutableIntStateOf(1)
    private var test by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readExtras()
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        val needed = Settings(this).sentencesToSolve
        setContent {
            FajrTheme(darkTheme = true) {
                BackHandler(enabled = true) { /* the back button must not dismiss the alarm */ }
                RingScreen(
                    sentenceCount = needed,
                    alarmIndex = index, alarmTotal = total, test = test,
                    onAllSolved = ::onSolved,
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras()
    }

    private fun readExtras() {
        planDate = intent.getStringExtra(AlarmScheduler.EXTRA_PLAN_DATE).orEmpty()
        index = intent.getIntExtra(AlarmScheduler.EXTRA_INDEX, 0)
        total = intent.getIntExtra(AlarmScheduler.EXTRA_TOTAL, 1)
        test = intent.getBooleanExtra(AlarmScheduler.EXTRA_TEST, false)
    }

    private fun onSolved() {
        if (!test && planDate.isNotEmpty()) {
            val s = Settings(this)
            if (planDate > s.solvedDay) s.solvedDay = planDate // no more alarms for this day's Fajr
        }
        RingService.ringing = null // clear now: MainActivity.onResume must not relaunch this screen
        RingService.stop(this)
        AlarmScheduler.reschedule(this)
        finish()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RingScreen(sentenceCount: Int, alarmIndex: Int, alarmTotal: Int, test: Boolean, onAllSolved: () -> Unit) {
    // Everything below survives rotation / activity recreation.
    val picked by rememberSaveable { mutableStateOf(Sentences.pick(sentenceCount).joinToString("|")) }
    val seed by rememberSaveable { mutableStateOf(Random.nextLong()) }
    val sentences = picked.split("|")
    var current by rememberSaveable { mutableIntStateOf(0) }

    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); delay(1000) } }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF0B0D1E), Color(0xFF1B1F4B), Color(0xFF6A3B5C), Color(0xFFE8935A))),
        ),
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                now.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                fontSize = 64.sp, fontWeight = FontWeight.Light, color = Color.White,
            )
            Text(
                if (test) "Test alarm" else "Fajr alarm ${alarmIndex + 1} of $alarmTotal",
                color = Color.White.copy(alpha = .75f), fontSize = 16.sp,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                "Rebuild the sentence to stop the alarm",
                color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
            )
            Text(
                "Sentence ${current + 1} of ${sentences.size}",
                color = Color.White.copy(alpha = .65f), fontSize = 14.sp,
            )
            Spacer(Modifier.height(18.dp))

            val sentence = sentences[current]
            key(sentence) {
                SortPuzzle(sentence = sentence, seed = seed + current) {
                    if (current + 1 >= sentences.size) onAllSolved() else current += 1
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SortPuzzle(sentence: String, seed: Long, onSolved: () -> Unit) {
    val words = remember(sentence, seed) { Sentences.scramble(sentence, Random(seed)) }
    // Chosen chip positions in order, e.g. "3,0,2" (string so it saves/restores trivially).
    var chosenRaw by rememberSaveable(sentence) { mutableStateOf("") }
    val chosen = if (chosenRaw.isEmpty()) emptyList() else chosenRaw.split(",").map { it.toInt() }
    var wrong by remember { mutableStateOf(false) }
    var solved by remember { mutableStateOf(false) }

    LaunchedEffect(chosenRaw) {
        if (chosen.size == words.size) {
            if (chosen.joinToString(" ") { words[it] } == sentence) {
                solved = true
                delay(550)
                onSolved()
            } else {
                wrong = true
                delay(750)
                chosenRaw = ""
                wrong = false
            }
        }
    }

    val answerColor by animateColorAsState(
        when { solved -> Color(0x3346D39A); wrong -> Color(0x33FF6B6B); else -> Color(0x22FFFFFF) },
        label = "answer",
    )

    // Answer area
    Surface(
        color = answerColor, shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
    ) {
        FlowRow(
            Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (chosen.isEmpty()) {
                Text("Tap the words in order…", color = Color.White.copy(alpha = .5f), fontSize = 16.sp)
            }
            chosen.forEach { i ->
                WordChip(words[i], filled = true, enabled = !solved && !wrong) {
                    chosenRaw = chosen.filter { it != i }.joinToString(",")
                }
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    // Word pool
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        words.forEachIndexed { i, w ->
            val used = i in chosen
            WordChip(w, filled = false, used = used, enabled = !used && !solved && !wrong) {
                chosenRaw = (chosen + i).joinToString(",")
            }
        }
    }
}

@Composable
private fun WordChip(text: String, filled: Boolean, used: Boolean = false, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(16.dp),
        color = when {
            used -> Color.White.copy(alpha = .06f)
            filled -> MaterialTheme.colorScheme.primary
            else -> Color.White.copy(alpha = .16f)
        },
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            fontSize = 19.sp, fontWeight = FontWeight.Medium,
            color = when {
                used -> Color.White.copy(alpha = .15f)
                filled -> MaterialTheme.colorScheme.onPrimary
                else -> Color.White
            },
        )
    }
}
