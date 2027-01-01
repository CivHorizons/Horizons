package net.civhorizons.horizons.util

import com.hypixel.hytale.event.IEvent
import com.hypixel.hytale.event.IEventBus

/**
 * Fire [event] to everything listening for it. Listeners run before this returns, on the same thread, so don't call it
 * while holding a lock. One that fails is logged, and the rest still run.
 */
inline fun <reified E : IEvent<Void>> IEventBus.fireEvent(event: E) {
    dispatchFor<Void, E>(E::class.java).dispatch(event)
}
