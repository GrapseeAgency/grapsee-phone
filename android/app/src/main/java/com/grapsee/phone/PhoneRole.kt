package com.grapsee.phone

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.telecom.PhoneAccountHandle

/** Telecom is the authority; this helper never requests a role, permission or call by itself. */
data class AvailableLine(val handle: PhoneAccountHandle, val label: String, val voicemail: String?)

object PhoneRole {
    internal const val CALL_CHANNEL_ID = "grapsee.phone.calls.v1"
    private fun telecom(context: Context) = context.getSystemService(TelecomManager::class.java)
    fun isDefault(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 29) context.getSystemService(RoleManager::class.java)
            ?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        else telecom(context)?.defaultDialerPackage == context.packageName
    }.getOrDefault(false)

    fun requestIntent(context: Context): Intent? = runCatching {
        if (isDefault(context)) null
        else if (Build.VERSION.SDK_INT >= 29) {
            val role = context.getSystemService(RoleManager::class.java)
            if (role?.isRoleAvailable(RoleManager.ROLE_DIALER) == true)
                role.createRequestRoleIntent(RoleManager.ROLE_DIALER) else null
        } else Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
            .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
    }.getOrNull()

    /** URI input only populates the reviewable draft; never places a call. */
    fun dialDraft(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_DIAL) return null
        val uri = intent.data ?: return ""
        if (uri.scheme != "tel") return ""
        val raw = uri.schemeSpecificPart ?: return ""
        return if (raw.length <= 80) raw else ""
    }

    fun canNotify(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CALL_CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun canShowFullScreen(context: Context): Boolean =
        Build.VERSION.SDK_INT < 34 ||
            context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true

    fun canPlaceCall(context: Context) = isDefault(context) &&
        context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

    /** Only real call-capable accounts supplied by Telecom. Unavailable/unsafe voicemail strings
     * are not converted into a different number. No voicemail retrieval or automatic dialing. */
    fun availableLines(context: Context): List<AvailableLine> = tryAvailableLines(context).orEmpty()

    /** Null means Android could not supply the account list, distinct from a genuine empty list. */
    fun tryAvailableLines(context: Context): List<AvailableLine>? {
        if (!canPlaceCall(context)) return null
        val manager = telecom(context) ?: return null
        val lines = runCatching {
            manager.callCapablePhoneAccounts.mapIndexed { index, handle ->
                if (!canPlaceCall(context)) return null
                val account = manager.getPhoneAccount(handle)
                val label = account?.label?.toString()?.trim()?.takeIf { it.isNotBlank() }
                    ?: "Calling account ${index+1} (label unavailable)"
                val voicemail = runCatching { manager.getVoiceMailNumber(handle) }.getOrNull()
                    ?.let(DialRules::normalize)
                AvailableLine(handle, label, voicemail)
            }
        }.getOrNull()
        return if (canPlaceCall(context)) lines else null
    }

    /** Leave OS account selection to Telecom unless user explicitly selected an available handle. */
    fun placeReviewedCall(context: Context, number: String, account: PhoneAccountHandle? = null): Boolean {
        if (!canPlaceCall(context) || DialRules.normalize(number) != number) return false
        val manager = telecom(context) ?: return false
        return runCatching {
            val extras = Bundle()
            if (account != null) {
                if (!manager.callCapablePhoneAccounts.contains(account)) return false
                extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
            }
            // Telecom chooses system emergency routing. No ACTION_CALL or direct emergency intent.
            if (!canPlaceCall(context)) return false
            manager.placeCall(Uri.fromParts("tel", number, null), extras)
            true
        }.getOrDefault(false)
    }
}
