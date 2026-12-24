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
internal object CallSession {
    var calls by mutableStateOf<List<Call>>(emptyList())
    var revision by mutableIntStateOf(0)
    var service: PhoneInCallService? = null
    var audio by mutableStateOf<CallAudioState?>(null)
    var addAllowed by mutableStateOf(false)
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
        CallSession.addAllowed = canAddCall()
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) { update() }
            override fun onDetailsChanged(call: Call, details: Call.Details) { update() }
            override fun onChildrenChanged(call: Call, children: MutableList<Call>) { update() }
            override fun onParentChanged(call: Call, parent: Call?) { update() }
            override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>) { update() }
            override fun onCannedTextResponsesLoaded(call: Call, cannedTextResponses: MutableList<String>) { update() }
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

    override fun onCanAddCallChanged(canAddCall: Boolean) {
        super.onCanAddCallChanged(canAddCall)
        CallSession.addAllowed = PhoneRole.isDefault(this) && canAddCall
    }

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
        CallSession.addAllowed = active.isNotEmpty() && canAddCall()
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
        CallSession.addAllowed = false
        CallSession.changed()
        nm?.cancel(notificationId)
        super.onDestroy()
    }
}

/** Real call UI. No call action executes without a button press, and stale calls are rejected. */
class TelecomCallActivity : ComponentActivity() {
    companion object {
        fun hasCalls(context: android.content.Context): Boolean =
            PhoneRole.isDefault(context) && CallSession.calls.any { it.state != Call.STATE_DISCONNECTED }

        fun openCurrent(context: android.content.Context): Boolean {
            if (!hasCalls(context)) return false
            return runCatching {
                context.startActivity(Intent(context, TelecomCallActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                true
            }.getOrDefault(false)
        }
    }

    private var callUiVisible by mutableStateOf(false)
    private var locked by mutableStateOf(true)
    override fun onResume() { super.onResume(); locked = isLocked(); callUiVisible = true }
    override fun onPause() { callUiVisible = false; locked = true; super.onPause() }
    private fun isLocked() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false

    private fun addCaller() {
        if (isLocked() || !PhoneRole.isDefault(this) || CallSession.service?.canAddCall() != true) return
        startActivity(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_DIAL)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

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
                LaunchedEffect(calls.isEmpty()) { if (calls.isEmpty()) finish() }
                LaunchedEffect(callUiVisible) {
                    while (callUiVisible) {
                        locked = isLocked()
                        if (!PhoneRole.isDefault(this@TelecomCallActivity)) { finish(); break }
                        delay(300)
                    }
                }
                RealPhoneCallScreen(calls, locked, onAddCaller=::addCaller,onReturn={finish()})
            }
        }
    }
}
