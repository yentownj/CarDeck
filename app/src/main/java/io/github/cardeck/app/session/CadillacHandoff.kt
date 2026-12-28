package io.github.cardeck.app.session

import android.content.Context
import android.media.AudioManager
import io.github.cardeck.app.bluetooth.BtProfiles
import io.github.cardeck.app.headunit.HeadUnitProfiles
import io.github.cardeck.app.iap2.Iap2InCallService
import io.github.cardeck.app.net.PhoneIdentitySnapshot
import io.github.cardeck.app.settings.PhoneMacSource

/** #306. Never infer the target of disableBluetooth from a saved Wi-Fi network alone. */
internal object CadillacHandoff {
    fun eligible(profile: String, receiver: String?, activePeer: String?, identity: String?,
                 phone: PhoneIdentitySnapshot.Identity, controller: String?, idle: Boolean): Boolean {
        if (profile != HeadUnitProfiles.GM_CADILLAC_ID || !idle || receiver.isNullOrBlank() ||
            !receiver.equals(activePeer, true) || identity?.contains("Cadillac", true) != true) return false
        val device = PhoneIdentitySnapshot.normalize(phone.address) ?: return false
        if (phone.source == PhoneMacSource.GENERATED || device.equals(receiver, true)) return false
        return if (controller != null) device.equals(controller, true)
            else phone.source == PhoneMacSource.HARDWARE || phone.source == PhoneMacSource.EXPLICIT
    }

    fun idle(context: Context): Boolean = runCatching {
        context.getSystemService(AudioManager::class.java)?.mode == AudioManager.MODE_NORMAL &&
            Iap2InCallService.snapshot().isNullOrEmpty()
    }.getOrDefault(false)

    fun audioProfiles(context: Context, receiver: String): String {
        val state = runCatching { BtProfiles.classicAudioState(context, receiver) }.getOrNull()
        return "hfp=${state?.first ?: "unknown"} a2dp=${state?.second ?: "unknown"}"
    }
}
