package com.grapsee.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.telecom.Call
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Main-thread, transient Telecom state; no call data stored, transmitted or logged. */
private object CallSession {
    var calls by mutableStateOf<List<Call>>(emptyList())
    var revision by mutableIntStateOf(0)
    fun changed() { revision++ }
}

class PhoneInCallService : InCallService() {
    private val callbacks = mutableMapOf<Call, Call.Callback>()
    private val notificationId = 8232
    private val channelId = "grapsee.phone.calls.v1"
    private val nm get() = getSystemService(NotificationManager::class.java)

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) { update() }
            override fun onDetailsChanged(call: Call, details: Call.Details) { update() }
        }
        callbacks[call] = callback
        call.registerCallback(callback)
        update()
        if (call.state != Call.STATE_RINGING) openCallUi()
    }

    override fun onCallRemoved(call: Call) {
        callbacks.remove(call)?.let { call.unregisterCallback(it) }
        update()
        super.onCallRemoved(call)
    }

    override fun onBringToForeground(showDialpad: Boolean) { openCallUi() }

    private fun openCallUi() {
        if (CallSession.calls.isEmpty()) return
        runCatching {
            startActivity(Intent(this, TelecomCallActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    private fun update() {
        val active = callbacks.keys.filter { it.state != Call.STATE_DISCONNECTED }
        CallSession.calls = active
        CallSession.changed()
        if (active.isEmpty()) { nm?.cancel(notificationId); return }
        val manager = nm ?: return
        // Telecom retains responsibility for ringing. Notification does not play a duplicate ringtone.
        val channel = NotificationChannel(channelId, "Phone calls", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Incoming and ongoing cellular calls"
        channel.setSound(null, null)
        channel.enableVibration(false)
        channel.lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        manager.createNotificationChannel(channel)
        val incoming = active.any { it.state == Call.STATE_RINGING }
        val pending = PendingIntent.getActivity(this, 0,
            Intent(this, TelecomCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_phone)
            .setContentTitle(if (incoming) "Incoming call" else "Phone call")
            .setContentText("Open Grapsee Phone for call controls")
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(!incoming)
        if (incoming && PhoneRole.canShowFullScreen(this)) builder.setFullScreenIntent(pending, true)
        runCatching { manager.notify(notificationId, builder.build()) }
    }

    override fun onDestroy() {
        callbacks.forEach { (call, callback) -> call.unregisterCallback(callback) }
        callbacks.clear()
        CallSession.calls = emptyList()
        CallSession.changed()
        nm?.cancel(notificationId)
        super.onDestroy()
    }
}

/** Real call UI. No call action executes without a button press, and stale calls are rejected. */
class TelecomCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        setContent {
            PhoneTheme {
                val calls = CallSession.calls
                val revision = CallSession.revision
                LaunchedEffect(calls.isEmpty()) { if (calls.isEmpty()) finish() }
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Grapsee Phone", style = MaterialTheme.typography.headlineMedium)
                        key(revision) { calls.forEach { CallControls(it) } }
                        Button(onClick = { finish() }) { Text("Return to phone") }
                    }
                }
            }
        }
    }
}

private fun Call.stillPresent() = CallSession.calls.contains(this)

@Composable
private fun CallControls(call: Call) {
    val state = call.state
    val details = call.details
    // Respect restricted/unknown presentation. Hide caller number from locked screen until unlocked.
    val label = when (state) {
        Call.STATE_RINGING -> "Incoming call"
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling"
        Call.STATE_ACTIVE -> "On call"
        Call.STATE_HOLDING -> "On hold"
        Call.STATE_SELECT_PHONE_ACCOUNT -> "Choose calling SIM"
        Call.STATE_DISCONNECTING -> "Ending call"
        else -> "Phone call"
    }
    var problem by remember { mutableStateOf(false) }
    fun takeAction(action: () -> Unit) {
        if (!call.stillPresent()) return
        problem = runCatching { action() }.isFailure
    }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, style = MaterialTheme.typography.titleLarge)
            if (problem) Text("The phone service could not complete the requested action.")
            when (state) {
                Call.STATE_RINGING -> {
                    Button(onClick = { takeAction { if (call.state == Call.STATE_RINGING) call.answer(VideoProfile.STATE_AUDIO_ONLY) } }) { Text("Answer") }
                    OutlinedButton(onClick = { takeAction { if (call.state == Call.STATE_RINGING) call.reject(false, null) } }) { Text("Decline") }
                }
                Call.STATE_SELECT_PHONE_ACCOUNT -> {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val accounts = remember(call) { runCatching {
                        val manager = context.getSystemService(android.telecom.TelecomManager::class.java)
                        manager?.callCapablePhoneAccounts?.mapNotNull { handle ->
                            manager?.getPhoneAccount(handle)?.label?.toString()?.let { handle to it }
                        }.orEmpty()
                    }.getOrDefault(emptyList()) }
                    if (accounts.isEmpty()) Text("No calling lines available.")
                    accounts.forEachIndexed { index, (handle, name) ->
                        OutlinedButton(onClick = { takeAction {
                            if (call.state == Call.STATE_SELECT_PHONE_ACCOUNT) call.phoneAccountSelected(handle, false)
                        } }) { Text("Line ${index + 1}: $name") }
                    }
                    OutlinedButton(onClick = { takeAction { call.disconnect() } }) { Text("Cancel call") }
                }
                Call.STATE_ACTIVE, Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_HOLDING -> {
                    if (details.can(Call.Details.CAPABILITY_HOLD)) {
                        if (state == Call.STATE_ACTIVE) OutlinedButton(onClick = { takeAction { if (call.state == Call.STATE_ACTIVE) call.hold() } }) { Text("Hold") }
                        if (state == Call.STATE_HOLDING) OutlinedButton(onClick = { takeAction { if (call.state == Call.STATE_HOLDING) call.unhold() } }) { Text("Resume") }
                    }
                    Button(onClick = { takeAction { if (call.state != Call.STATE_RINGING && call.state != Call.STATE_DISCONNECTED) call.disconnect() } }) { Text("End call") }
                }
            }
        }
    }
}
