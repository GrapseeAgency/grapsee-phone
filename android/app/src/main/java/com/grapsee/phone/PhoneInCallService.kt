package com.grapsee.phone

import android.app.Notification
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.TelecomManager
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Main-thread, transient Telecom state; no call data stored, transmitted or logged. */
private object CallSession {
    var calls by mutableStateOf<List<Call>>(emptyList())
    var revision by mutableIntStateOf(0)
    var service: PhoneInCallService? = null
    var audio by mutableStateOf<CallAudioState?>(null)
    fun changed() { revision++ }
}

class PhoneInCallService : InCallService() {
    private val callbacks = mutableMapOf<Call, Call.Callback>()
    private val notificationId = 8232
    private val channelId = PhoneRole.CALL_CHANNEL_ID
    private var lastIncoming = false
    private val nm get() = getSystemService(NotificationManager::class.java)

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallSession.service = this
        CallSession.audio = callAudioState
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) { update() }
            override fun onDetailsChanged(call: Call, details: Call.Details) { update() }
        }
        callbacks[call] = callback
        call.registerCallback(callback)
        update()
        if (call.state != Call.STATE_RINGING || !PhoneRole.canNotify(this)) openCallUi()
    }

    override fun onCallRemoved(call: Call) {
        callbacks.remove(call)?.let { call.unregisterCallback(it) }
        update()
        super.onCallRemoved(call)
    }

    override fun onBringToForeground(showDialpad: Boolean) { openCallUi() }

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        if (PhoneRole.isDefault(this)) CallSession.audio = audioState
    }

    @Suppress("DEPRECATION")
    internal fun toggleMute() {
        if (!PhoneRole.isDefault(this) || CallSession.calls.none { it.state == Call.STATE_ACTIVE }) return
        val audio = CallSession.audio ?: return
        setMuted(!audio.isMuted)
    }

    @Suppress("DEPRECATION")
    internal fun chooseAudioRoute(route: Int) {
        if (!PhoneRole.isDefault(this) || CallSession.calls.none { it.state == Call.STATE_ACTIVE }) return
        val audio = CallSession.audio ?: return
        if (audio.supportedRouteMask and route == route) setAudioRoute(route)
    }

    private fun openCallUi() {
        if (!PhoneRole.isDefault(this) || CallSession.calls.isEmpty()) return
        runCatching {
            startActivity(Intent(this, TelecomCallActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    private fun update() {
        val active = if (PhoneRole.isDefault(this)) callbacks.keys.filter { it.state != Call.STATE_DISCONNECTED } else emptyList()
        CallSession.calls = active
        CallSession.changed()
        if (active.isEmpty()) { lastIncoming = false; nm?.cancel(notificationId); return }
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
            .setOnlyAlertOnce(!incoming || lastIncoming)
        if (incoming && !lastIncoming && PhoneRole.canShowFullScreen(this)) builder.setFullScreenIntent(pending, true)
        lastIncoming = incoming
        runCatching { manager.notify(notificationId, builder.build()) }
    }

    override fun onDestroy() {
        callbacks.forEach { (call, callback) -> call.unregisterCallback(callback) }
        callbacks.clear()
        CallSession.calls = emptyList()
        CallSession.audio = null
        CallSession.service = null
        CallSession.changed()
        nm?.cancel(notificationId)
        super.onDestroy()
    }
}

/** Real call UI. No call action executes without a button press, and stale calls are rejected. */
class TelecomCallActivity : ComponentActivity() {
    private var callUiVisible by mutableStateOf(false)
    private var locked by mutableStateOf(true)
    override fun onResume() { super.onResume(); locked = isLocked(); callUiVisible = true }
    override fun onPause() { callUiVisible = false; locked = true; super.onPause() }
    private fun isLocked() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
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
                LaunchedEffect(callUiVisible) {
                    while (callUiVisible) {
                        locked = isLocked()
                        if (!PhoneRole.isDefault(this@TelecomCallActivity)) { finish(); break }
                        delay(300)
                    }
                }
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Grapsee Phone", style = MaterialTheme.typography.headlineMedium)
                        key(revision) { calls.forEach { CallControls(it, locked) } }
                        Button(onClick = { finish() }) { Text("Return to phone") }
                    }
                }
            }
        }
    }
}

private fun Call.stillPresent() = CallSession.calls.contains(this)

@Composable
private fun CallControls(call: Call, locked: Boolean) {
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val callerNumber = if (!locked && details.handlePresentation == TelecomManager.PRESENTATION_ALLOWED)
        details.handle?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.take(80).orEmpty() else ""
    val callerName = if (!locked && details.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED)
        details.callerDisplayName?.take(80).orEmpty() else ""
    var problem by remember { mutableStateOf(false) }
    fun takeAction(action: () -> Unit) {
        if (!PhoneRole.isDefault(context) || !call.stillPresent()) return
        problem = runCatching { action() }.isFailure
    }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, style = MaterialTheme.typography.titleLarge)
            if (callerName.isNotBlank()) Text(callerName)
            if (callerNumber.isNotBlank()) Text(callerNumber)
            if (callerName.isBlank() && callerNumber.isBlank()) Text(if (locked) "Caller details hidden while locked" else "Caller details unavailable")
            if (problem) Text("The phone service could not complete the requested action.")
            when (state) {
                Call.STATE_RINGING -> {
                    Button(onClick = { takeAction { if (call.state == Call.STATE_RINGING) call.answer(VideoProfile.STATE_AUDIO_ONLY) } }) { Text("Answer") }
                    OutlinedButton(onClick = { takeAction { if (call.state == Call.STATE_RINGING) call.reject(false, null) } }) { Text("Decline") }
                }
                Call.STATE_SELECT_PHONE_ACCOUNT -> {
                    val accounts = remember(call) { runCatching {
                        val manager = context.getSystemService(android.telecom.TelecomManager::class.java)
                        manager?.callCapablePhoneAccounts?.map { handle ->
                            handle to runCatching { manager?.getPhoneAccount(handle)?.label?.toString()?.takeIf { it.isNotBlank() } }.getOrNull()
                        }.orEmpty()
                    }.getOrDefault(emptyList()) }
                    if (accounts.isEmpty()) Text("No calling lines available or accessible.")
                    accounts.forEach { (handle, name) ->
                        if (name.isNullOrBlank()) Text("Calling line label unavailable")
                        else OutlinedButton(onClick = { takeAction {
                            if (call.state == Call.STATE_SELECT_PHONE_ACCOUNT) call.phoneAccountSelected(handle, false)
                        } }) { Text(name) }
                    }
                    OutlinedButton(onClick = { takeAction { call.disconnect() } }) { Text("Cancel call") }
                }
                Call.STATE_ACTIVE, Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_HOLDING -> {
                    if (state == Call.STATE_ACTIVE) {
                        DtmfControls(call)
                        val audio = CallSession.audio
                        val service = CallSession.service
                        if (audio != null && service != null) {
                            OutlinedButton(onClick = { takeAction { service.toggleMute() } }) {
                                Text(if (audio.isMuted) "Unmute" else "Mute")
                            }
                            listOf(
                                CallAudioState.ROUTE_EARPIECE to "Earpiece",
                                CallAudioState.ROUTE_SPEAKER to "Speaker",
                                CallAudioState.ROUTE_WIRED_HEADSET to "Wired headset",
                                CallAudioState.ROUTE_BLUETOOTH to "Bluetooth"
                            ).filter { (route, _) -> audio.supportedRouteMask and route == route }
                                .forEach { (route, name) ->
                                    OutlinedButton(onClick = { takeAction { service.chooseAudioRoute(route) } }, enabled = audio.route != route) {
                                        Text(if (audio.route == route) "$name (selected)" else name)
                                    }
                                }
                        }
                    }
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

/** Real touch-tone controls. A digit is sent only after a deliberate button tap during a live call. */
@Composable
private fun DtmfControls(call: Call) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    DisposableEffect(call) {
        onDispose { if (sending) runCatching { call.stopDtmfTone() } }
    }
    OutlinedButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide touch tones" else "Touch tones") }
    if (expanded) {
        if (failed) Text("Touch tone unavailable.")
        listOf("123", "456", "789", "*0#").forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { digit ->
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        enabled = !sending,
                        onClick = {
                            if (PhoneRole.isDefault(context) && call.stillPresent() && call.state == Call.STATE_ACTIVE && !sending) {
                                sending = true
                                failed = false
                                scope.launch {
                                    try {
                                        call.playDtmfTone(digit)
                                        delay(180)
                                    } catch (_: SecurityException) {
                                        failed = true
                                    } catch (_: IllegalStateException) {
                                        failed = true
                                    } finally {
                                        runCatching { call.stopDtmfTone() }
                                        sending = false
                                    }
                                }
                            }
                        }
                    ) { Text(digit.toString()) }
                }
            }
        }
    }
}
