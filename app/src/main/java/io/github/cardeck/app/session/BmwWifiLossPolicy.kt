package io.github.cardeck.app.session

import io.github.cardeck.app.headunit.HeadUnitProfiles

internal object BmwWifiLossPolicy {
    fun tracksFeedback(profile: String?) =
        profile == HeadUnitProfiles.BMW_ID85.id || profile == HeadUnitProfiles.BMW_ID9.id

    // ID9 can lose the local-only request between native start and RECORD.
    // Never grant a grace period during discovery or before the engine starts.
    fun verify(profile: String?, streaming: Boolean, activating: Boolean, projecting: Boolean): Boolean =
        streaming && tracksFeedback(profile) && if (activating) {
            profile == HeadUnitProfiles.BMW_ID9.id
        } else projecting
}
