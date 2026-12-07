package com.example.focustimer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val TOTAL_MS = 45L * 60_000L
private const val CHANNEL_ID = "focus_timer_done"
private const val NOTIFICATION_ID = 1

/** Holds the countdown so it survives rotation. Times are derived from the wall clock. */
class TimerViewModel : ViewModel() {

    enum class Phase { IDLE, RUNNING, PAUSED, DONE }

    private val _remainingMs = MutableStateFlow(TOTAL_MS)
    val remainingMs: StateFlow<Long> = _remainingMs.asStateFlow()

    private val _phase = MutableStateFlow(Phase.IDLE)
    val phase: StateFlow<Phase> = _phase.asStateFlow()

    private var endAt = 0L
    private var job: Job? = null

    fun startOrPause(onFinished: () -> Unit) {
        if (_phase.value == Phase.RUNNING) {
            job?.cancel()
            _remainingMs.value = (endAt - System.currentTimeMillis()).coerceAtLeast(0L)
            _phase.value = Phase.PAUSED
        } else {
            if (_phase.value == Phase.DONE) _remainingMs.value = TOTAL_MS
            endAt = System.currentTimeMillis() + _remainingMs.value
            _phase.value = Phase.RUNNING
            job?.cancel()
            job = viewModelScope.launch {
                while (true) {
                    val left = (endAt - System.currentTimeMillis()).coerceAtLeast(0L)
                    _remainingMs.value = left
                    if (left == 0L) {
                        _phase.value = Phase.DONE
                        onFinished()
                        break
                    }
                    delay(200L)
                }
            }
        }
    }

    fun reset() {
        job?.cancel()
        _remainingMs.value = TOTAL_MS
        _phase.value = Phase.IDLE
    }
}

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createNotificationChannel()

        setContent {
            val colors: ColorScheme =
                if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    TimerScreen(
                        onStart = ::requestNotificationPermissionIfNeeded,
                        onFinished = ::notifyTimeUp
                    )
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.app_name),
                NotificationManager.IMPORTANCE_HIGH
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun notifyTimeUp() {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Time is up")
            .setContentText("Your 45-minute focus session is complete.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        @Suppress("MissingPermission")
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
    }
}

@Composable
fun TimerScreen(
    vm: TimerViewModel = viewModel(),
    onStart: () -> Unit,
    onFinished: () -> Unit
) {
    val remaining by vm.remainingMs.collectAsState()
    val phase by vm.phase.collectAsState()

    val elapsed = (TOTAL_MS - remaining).toFloat() / TOTAL_MS.toFloat()

    val status = when (phase) {
        TimerViewModel.Phase.IDLE -> "Ready when you are"
        TimerViewModel.Phase.RUNNING -> "Focus time"
        TimerViewModel.Phase.PAUSED -> "Paused"
        TimerViewModel.Phase.DONE -> "Time is up. Well done."
    }

    val buttonLabel = when (phase) {
        TimerViewModel.Phase.RUNNING -> "Pause"
        TimerViewModel.Phase.PAUSED -> "Resume"
        TimerViewModel.Phase.DONE -> "Restart"
        TimerViewModel.Phase.IDLE -> "Start"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "45-minute focus",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(Modifier.height(32.dp))

        Text(
            text = formatMs(remaining),
            fontSize = 72.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = status,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))

        LinearProgressIndicator(
            progress = { elapsed },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    if (phase == TimerViewModel.Phase.IDLE || phase == TimerViewModel.Phase.PAUSED ||
                        phase == TimerViewModel.Phase.DONE
                    ) onStart()
                    vm.startOrPause(onFinished)
                },
                modifier = Modifier
                    .weight(1.4f)
                    .height(56.dp)
            ) {
                Text(buttonLabel)
            }

            OutlinedButton(
                onClick = { vm.reset() },
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
            ) {
                Text("Reset")
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms + 999L) / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%02d:%02d".format(m, s)
}
