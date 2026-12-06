package com.fajralarm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.fajralarm.alarm.AlarmScheduler
import com.fajralarm.alarm.RingService
import com.fajralarm.ui.FajrTheme
import com.fajralarm.ui.HomeScreen

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FajrTheme { HomeScreen(resumeTick) } }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
        // Make sure alarms exist after first launch / updates, and that today's times are fresh.
        AlarmScheduler.reschedule(this)
        // If an alarm is still ringing (e.g. its notification was swiped away), bring the puzzle back.
        RingService.ringing?.let { startActivity(RingService.ringActivityIntent(this, it)) }
    }
}
