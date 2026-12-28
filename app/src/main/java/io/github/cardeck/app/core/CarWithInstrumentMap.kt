package io.github.cardeck.app.core

import android.graphics.Bitmap
import android.os.IBinder
import android.os.SystemClock
import io.github.cardeck.app.session.CarDeckRepo
import io.github.cardeck.app.session.CarWithSourceProvider
import io.github.cardeck.app.spike.InstrumentMapCapture
import io.github.cardeck.app.spike.SpikeShell
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** Samples CarWith, Car+ or system CarLife+ native map displays without launching navigation. */
internal object CarWithInstrumentMap {
    class Binding internal constructor(internal val ticket: CarWithMapBindingState.Binding<IBinder>) {
        val generation get() = ticket.generation
    }
    private val state = CarWithMapBindingState<IBinder>()
    private val foreground = CarWithForegroundEntry()
    @Volatile private var foregroundAccess: Any? = null
    val foregroundEntry: Long get() {
        val access = CarDeckRepo.instrumentMapAccess ?: return 0
        return if (foregroundAccess === access) foreground.current else 0
    }
    private val lifecycle = Any()
    private val revisions = AtomicLong()
    private val probes = CarWithMapProbes()
    private val clock = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "carwith-map-observer-clock").apply { isDaemon = true }
    }
    private val worker = Executors.newFixedThreadPool(2) { task ->
        Thread(task, "carwith-map-observer").apply { isDaemon = true }
    }
    @Volatile private var active = false
    @Volatile private var published: Binding? = null
    @Volatile private var nextProbe = 0L
    private var nextMapDiagnostic = 0L
    private var missingSince: Long? = null

    init { clock.scheduleWithFixedDelay({ runCatching { probe() } }, 0, 100, TimeUnit.MILLISECONDS) }

    /** Safe on UI threads: schedules discovery and reads immutable state only. */
    fun current(): Binding? {
        refresh()
        return published?.takeIf(::isCurrent)
    }

    fun forEncoder(expected: Binding): Binding? = synchronized(lifecycle) {
        if (!isCurrent(expected)) return null
        val ticket = state.forEncoder(expected.ticket) ?: return null
        probes.retire()
        revisions.incrementAndGet()
        nextProbe = 0L
        Binding(ticket).also { published = it }
    }

    fun refresh() {
        if (CarDeckRepo.carWithInstrumentMapAllowed) active = true
    }

    fun serviceReady(access: Any) {
        synchronized(lifecycle) {
            if (active && access === CarDeckRepo.instrumentMapAccess && published == null) nextProbe = 0L
        }
    }

    fun invalidate() {
        synchronized(lifecycle) {
            active = false
            probes.retire()
            revisions.incrementAndGet()
            published = null
            foregroundAccess = null
            // A source reset can occur without the projected page actually changing.
            foreground.observe(null, null)
            state.clear()
            nextProbe = 0L
            nextMapDiagnostic = 0L
            missingSince = null
        }
    }

    fun isCurrent(binding: Binding): Boolean = active && published === binding &&
        state.isCurrent(binding.ticket) && SpikeShell.mapServiceBinder === binding.ticket.service &&
        binding.ticket.access === CarDeckRepo.instrumentMapAccess

    fun verifyWrite(binding: Binding): Boolean {
        val ticket = binding.ticket
        if (!isCurrent(binding) || CarDeckRepo.verifyInstrumentMapAccess() !== ticket.access || !isCurrent(binding)) return false
        // Native timeouts cannot cancel a Binder call. A late verifier may veto
        // its frame, but must never retire a binding that discovery has renewed.
        if (!state.verifyWindow(ticket) { SpikeShell.matchesCarWithMapWindow(ticket.service, it) }) return false
        if (ticket.source.boundXiaomiWindow && CarDeckRepo.verifyInstrumentMapAccess() !== ticket.access) return false
        return isCurrent(binding)
    }

    private fun retireIfCurrent(binding: Binding, captureRevision: Long) = synchronized(lifecycle) {
        if (published === binding && state.clearAfterCapture(binding.ticket, captureRevision, revisions.get())) {
            if (binding.ticket.source.boundXiaomiWindow) probes.retire()
            revisions.incrementAndGet()
            published = null
            foreground.observe(null, null)
            nextProbe = 0L
        }
    }

    // Called under the native main-screen locks. Only check local generations here.
    fun acquireWrite(binding: Binding): Long {
        if (!isCurrent(binding)) return 0L
        val stamp = state.acquireWrite(binding.ticket)
        if (stamp == 0L || isCurrent(binding)) return stamp
        state.releaseWrite(stamp)
        return 0L
    }
    fun releaseWrite(stamp: Long) = state.releaseWrite(stamp)

    fun snapshot(binding: Binding, plan: InstrumentMapCapture): Bitmap? {
        val ticket = binding.ticket
        if (!isCurrent(binding) || CarDeckRepo.verifyInstrumentMapAccess() !== ticket.access) return null
        val captureRevision = revisions.get()
        val frame = SpikeShell.captureCarWithMap(ticket.service, ticket.source, plan) {
            retireIfCurrent(binding, captureRevision)
        } ?: return null
        if (isCurrent(binding) && CarDeckRepo.verifyInstrumentMapAccess() === ticket.access && isCurrent(binding)) return frame
        frame.recycle()
        return null
    }

    private fun probe() {
        val revision = revisions.get()
        val now = SystemClock.elapsedRealtime()
        if (!active || now < nextProbe || !probes.available()) return
        val access = CarDeckRepo.verifyInstrumentMapAccess()
        val binder = SpikeShell.mapServiceBinder
        if (access == null || binder == null) {
            if (access != null && binder == null) CarDeckRepo.restoreMapService(access)
            synchronized(lifecycle) {
                if (revision != revisions.get() || !active) return
                // A slower check may have been superseded by a successful reauthorization.
                if (CarDeckRepo.instrumentMapAccess != null && SpikeShell.mapServiceBinder != null) return
                invalidate()
                // Keep observing the pinned source through temporary grant or UserService loss.
                // The next probe must obtain a fresh live grant before any Binder work.
                active = CarDeckRepo.carWithInstrumentMapAllowed
                nextProbe = now + 1000L
            }
            return
        }
        CarDeckRepo.mapShellReady(access)
        val request = synchronized(lifecycle) {
            if (revision != revisions.get() || !active || !probes.start(revision + 1)) return
            nextProbe = now + 1000L
            revisions.incrementAndGet()
        }
        val owner = access.owner
        // A stalled Binder query consumes one worker only. Its late result cannot resurrect a source.
        clock.schedule({
            synchronized(lifecycle) {
                probes.retire(request)
                if (revisions.compareAndSet(request, request + 1)) {
                    if (owner == CarWithSourceProvider.Xiaomi.packageName && now >= nextMapDiagnostic) {
                        CarDeckRepo.log("CARWITH-MAP: CarWith waiting reason=observer_timeout")
                        nextMapDiagnostic = now + 30_000
                    }
                    published = null
                    foreground.observe(null, null)
                    state.clear()
                }
            }
        }, 2500, TimeUnit.MILLISECONDS)
        worker.execute {
            try {
                val fields = SpikeShell.observeCarWithMap(binder, owner)
                val label = when (owner) {
                    CarWithSourceProvider.Xiaomi.packageName -> "CarWith"
                    CarWithSourceProvider.Oppo.packageName -> "Car+"
                    else -> "CarLife+"
                }
                val observation = CarWithMapObservation.parse(fields, owner)
                val source = observation.source?.takeUnless { it.xiaomiAmap && it.amapWindowToken == null }
                if (revisions.get() != request || CarDeckRepo.verifyInstrumentMapAccess() !== access) return@execute
                synchronized(lifecycle) {
                    if (revisions.get() != request || !active || SpikeShell.mapServiceBinder !== binder ||
                        CarDeckRepo.instrumentMapAccess !== access) return@synchronized
                    // Complete the request so its timeout does not retire a successful observation.
                    revisions.incrementAndGet()
                    foreground.observe(observation.focused, observation.parentId)
                    foregroundAccess = access
                    if (source == null) {
                        if (missingSince == null) missingSince = now
                        if (now >= nextMapDiagnostic || published != null) {
                            val reason = when {
                                fields?.size == 2 && fields[0] == "away" -> fields[1]
                                observation.focused == true -> "parent_focused_without_map"
                                fields == null -> "observation_failed"
                                else -> "no_verified_map"
                            }
                            CarDeckRepo.log("CARWITH-MAP: $label waiting reason=$reason previousDisplay=${published?.ticket?.source?.id} focused=${observation.focused}")
                            nextMapDiagnostic = now + 30_000
                        }
                        if (published != null) CarDeckRepo.log("CARWITH-MAP: native map display no longer available")
                        published = null
                        state.clear()
                    } else {
                        val waitMs = missingSince?.let { now - it } ?: 0L
                        missingSince = null
                        val ticket = state.update(source, binder, access)
                        if (published?.ticket !== ticket) {
                            published = Binding(ticket)
                            CarDeckRepo.log("CARWITH-MAP: native map display=${source.id} provider=$label size=${source.width}x${source.height} windowBound=${source.windowToken != null || source.boundXiaomiWindow} focused=${observation.focused} waitMs=$waitMs map=${source.mapProvider.name}")
                        }
                    }
                }
            } finally { probes.finish(request) }
        }
    }
}
