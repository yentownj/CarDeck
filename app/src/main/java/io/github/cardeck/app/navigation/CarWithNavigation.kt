package io.github.cardeck.app.navigation

import android.os.SystemClock
import io.github.cardeck.app.core.CarWithInstrumentMap
import io.github.cardeck.app.core.StatusStrings
import io.github.cardeck.app.session.CarDeckRepo
import org.json.JSONObject

/** Each nativeStart gets a fresh token, including retries within one Android connection attempt. */
internal object CarWithNavigation {
    private val state = CarWithNavigationState()
    private var nextLogAt = 0L

    fun prepareConfig(json: String): String {
        val token = HudSourceWrites.publish {
            CarWithInstrumentMap.invalidate()
            state.begin()
        }
        return JSONObject(json).put("carwith_navigation_token", token)
            .put("carwith_navigation_enabled", CarDeckRepo.carWithHudNavigationAllowed).toString()
    }

    fun clear() = HudSourceWrites.publish {
        CarWithInstrumentMap.invalidate()
        state.clear()
    }

    fun receive(sourceToken: Long, json: String) {
        if (!state.accepts(sourceToken)) return
        if (json == "{\"reset\":true}") {
            if (HudSourceWrites.publish { state.reset(sourceToken, CarWithInstrumentMap::invalidate) }) CarDeckRepo.log("HUD: CarWith route=source_reset")
            return
        }
        val update = if (CarDeckRepo.carWithHudNavigationAllowed && json != "null") runCatching {
            require(json.length <= 2048)
            val n = JSONObject(json)
            val action = n.getInt("action")
            val cue = CarWithCueMapper.map(action,
                if (n.isNull("turn")) null else n.getInt("turn"),
                if (n.isNull("distance")) null else n.getLong("distance"), n.getString("road"))
            Triple(action, cue, n.optLong("replaySampledAt").takeIf { n.has("replaySampledAt") })
        }.getOrNull() else null
        var transition: CarWithNavigationState.Transition? = null
        val loggedCue = HudSourceWrites.publish {
            if (!CarDeckRepo.carWithHudNavigationAllowed) {
                state.reset(sourceToken)
                return@publish null
            }
            val cue = update?.second
            val now = SystemClock.elapsedRealtime()
            if (!state.update(sourceToken, cue, now, startsRoute = update?.first == 1,
                    replaySampledAt = update?.third) { transition = it } ||
                cue == null) return@publish null
            // A transport reset retires discovery. Only a current, live navigation event
            // may re-arm it. The observer keeps its own cadence and verifies access off-thread.
            if (cue.state == 1 && update.third == null && CarDeckRepo.xiaomiInstrumentMapSelected)
                CarWithInstrumentMap.refresh()
            if (now < nextLogAt) return@publish null
            nextLogAt = now + 10_000
            cue
        }
        transition?.let { CarDeckRepo.log("HUD: CarWith route=${it.name.lowercase()}") }
        loggedCue?.let { cue ->
            CarDeckRepo.log("HUD: CarWith结构化导航 state=${cue.state} maneuver=${cue.maneuver} distance=${cue.distanceMeters}m（不记录道路文本）")
        }
    }

    fun snapshot(forHud: Boolean = false): NavigationCue? = if (CarDeckRepo.carWithHudNavigationAllowed) {
        val now = SystemClock.elapsedRealtime()
        val useLinkTrip = CarDeckRepo.carLifeLinkTripAllowed
        val continuity = CarDeckRepo.carWithBmwHudTripContinuityAllowed
        val cue = if (forHud && CarDeckRepo.systemCarLifeBmwHudTripAllowed) {
            state.systemHudSnapshot(now, AmapLinkNavigation.systemHudTrip(now)) { CarDeckRepo.log(it) }
        } else if (CarDeckRepo.carPlusLinkTripAllowed) {
            state.carPlusSnapshot(now, AmapLinkNavigation.carPlusTrip(now, forHud), continuity)
        } else {
            state.snapshot(now, if (useLinkTrip) AmapLinkNavigation.clusterRoute(now, forHud) else null, continuity)
        }
        // The gateway owns the turn and route lifetime. Only its matcher may add Link fields.
        cue?.copy(usesMatchedTrip = useLinkTrip)
    } else null

    fun ownedRouteGeneration(): Long? = state.ownedRouteGeneration(SystemClock.elapsedRealtime())
}

internal object CarWithCueMapper {
    // CarLife TurnKind and CP maneuver types are DIFFERENT enums. Unknowns have no arrow.
    private val turns = mapOf(
        1 to NavigationTurn.STRAIGHT, 2 to NavigationTurn.SLIGHT_RIGHT, 3 to NavigationTurn.RIGHT,
        4 to NavigationTurn.SHARP_RIGHT, 5 to NavigationTurn.UTURN, 6 to NavigationTurn.SHARP_LEFT,
        7 to NavigationTurn.LEFT, 8 to NavigationTurn.SLIGHT_LEFT,
        9 to NavigationTurn.ROUNDABOUT_ENTER, 10 to NavigationTurn.ROUNDABOUT_EXIT,
        11 to NavigationTurn.KEEP_LEFT, 12 to NavigationTurn.KEEP_RIGHT,
        23 to NavigationTurn.START, 24 to NavigationTurn.DESTINATION,
    )

    fun map(action: Int, turn: Int?, distance: Long?, road: String): NavigationCue? {
        if (action !in 1..3 || turn != null && turn !in 0..255 ||
            distance != null && distance !in 0..Int.MAX_VALUE.toLong() || road.encodeToByteArray().size > 512) return null
        // Action 3 means stop/hide, which may be cancellation rather than arrival.
        if (action == 3) return NavigationCue("", null, null, state = 0, sourceName = "CarWith")
        if (turn == null) return null
        val mapped = turns[turn]
        val nextRoad = road.replace('\u0000', ' ').trim().take(100)
        val instruction = listOfNotNull(mapped?.canonical, nextRoad.takeIf(String::isNotEmpty)).joinToString(" ")
        return NavigationCue(instruction, mapped?.wireType, distance,
            nextRoad = nextRoad, sourceName = "CarWith", generatedTurnLabel = mapped?.label)
    }
}

internal object NavigationSources {
    // A debug test drive never owns the projected map or a live route.
    internal val preview = java.util.concurrent.atomic.AtomicReference<((Long) -> NavigationCue?)?>()

    fun snapshot(): NavigationCue? {
        // Local map guidance must survive when a receiver has no HUD subscription/support.
        if (!CarDeckRepo.hudNavigationAllowed) return null
        val simulation = if (io.github.cardeck.app.BuildConfig.DEBUG) preview.get() else null
        val live = when {
            CarDeckRepo.carWithHudNavigationAllowed -> CarWithNavigation.snapshot(forHud = true)
            CarDeckRepo.googleHudNavigationAllowed -> GoogleNavigation.snapshot()
            CarDeckRepo.baiduHudNavigationAllowed -> BaiduNavigation.snapshot()
            CarDeckRepo.autoMapNavigationAllowed -> AmapAutoNavigation.snapshot(forHud = true)
            CarDeckRepo.mapNavigationAllowed -> {
                val now = SystemClock.elapsedRealtime()
                AmapLinkNavigation.hudSnapshot(now, AmapNavigation.clusterRoute(now))
            }
            else -> null
        }
        val cue = if (simulation == null) live else {
            val simulated = if (live == null && ownedRouteGeneration() == null)
                simulation(SystemClock.elapsedRealtime()) else null
            if (simulated == null) preview.compareAndSet(simulation, null)
            live ?: simulated
        } ?: return null
        val resources = CarDeckRepo.applicationResources ?: return cue
        return cue.withDisplayInstruction(StatusStrings(resources::getString))
    }

    fun ownedRouteGeneration(): Long? {
        if (!CarDeckRepo.hudNavigationAllowed) return null
        if (CarDeckRepo.googleHudNavigationAllowed) return null
        val now = SystemClock.elapsedRealtime()
        if (CarDeckRepo.carWithHudNavigationAllowed) return CarWithNavigation.ownedRouteGeneration()
        if (CarDeckRepo.baiduHudNavigationAllowed) return BaiduNavigation.ownedRouteGeneration(now)
        if (CarDeckRepo.autoMapNavigationAllowed) return AmapAutoNavigation.snapshot(now)?.routeGeneration
        if (!CarDeckRepo.mapNavigationAllowed) return null
        return AmapLinkNavigation.ownedRouteGeneration(now, AmapNavigation.clusterRoute(now))
    }

    fun clear() {
        if (io.github.cardeck.app.BuildConfig.DEBUG) HudSourceWrites.publish { preview.set(null) }
        AmapAutoNavigation.stop()
        UcarMapAppearance.stop()
        AmapNavigation.clear()
        GoogleNavigation.clear()
        BaiduNavigation.clear()
        AmapLinkNavigation.clear()
        CarWithNavigation.clear()
        AmapLinkProbe.stop()
    }
}
