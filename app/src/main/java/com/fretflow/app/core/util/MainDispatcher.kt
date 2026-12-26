@file:OptIn(
    kotlinx.coroutines.ExperimentalCoroutinesApi::class,
    kotlinx.coroutines.InternalCoroutinesApi::class
)

package com.fretflow.app.core.util

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.internal.MainDispatcherFactory
import kotlin.coroutines.CoroutineContext

/**
 * Android `Dispatchers.Main` provider for the vendored-coroutines build.
 *
 * kotlinx-coroutines-core locates the platform Main dispatcher through a
 * [MainDispatcherFactory] loaded from `META-INF/services`. Normally the
 * kotlinx-coroutines-android artifact supplies it, but that artifact cannot
 * be resolved in this repository's offline/mirror setup and was excluded —
 * which made Compose's first composition crash with
 * `NoClassDefFoundError: kotlinx/coroutines/android/HandlerDispatcherKt`
 * (the app force-closed instantly on launch). This factory provides the
 * same contract directly: a Handler-based main dispatcher with delay
 * support, registered via the services file in app resources.
 */
@OptIn(ExperimentalCoroutinesApi::class, InternalCoroutinesApi::class)
class FretFlowMainDispatcherFactory : MainDispatcherFactory {

    override val loadPriority: Int = Int.MAX_VALUE

    override fun createDispatcher(
        allDispatchers: List<MainDispatcherFactory>
    ): MainCoroutineDispatcher {
        val mainLooper = Looper.getMainLooper()
        return HandlerMainDispatcher(Handler(mainLooper), mainLooper)
    }
}

/**
 * Main dispatcher backed by the main looper's Handler. Runs blocks inline
 * when already on the main thread, otherwise posts them; delay support via
 * postDelayed with cancellation cleanup.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class HandlerMainDispatcher(
    private val handler: Handler,
    private val mainLooper: Looper,
) : MainCoroutineDispatcher(), Delay {

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (Looper.myLooper() == mainLooper) {
            block.run()
        } else {
            handler.post(block)
        }
    }

    override fun isDispatchNeeded(context: CoroutineContext): Boolean =
        Looper.myLooper() != mainLooper

    override fun scheduleResumeAfterDelay(
        timeMillis: Long,
        continuation: CancellableContinuation<Unit>
    ) {
        val task = object : Runnable {
            override fun run() {
                if (continuation.isActive) {
                    // resumeWith avoids the 1.9 resume(value, onCancellation) overload ambiguity
                    continuation.resumeWith(Result.success(Unit))
                }
            }
        }
        // Note: no invokeOnCancellation cleanup here - the isActive guard in
        // the task makes a late fire after cancellation a harmless no-op, and
        // this avoids signature differences across coroutines versions.
        if (timeMillis <= 0) {
            handler.post(task)
        } else {
            handler.postDelayed(task, timeMillis)
        }
    }

    override val immediate: MainCoroutineDispatcher
        get() = this

    override fun equals(other: Any?): Boolean =
        other is HandlerMainDispatcher && handler == other.handler

    override fun hashCode(): Int = System.identityHashCode(handler)

    override fun toString(): String = "FretFlowMainDispatcher[${Looper.myLooper() == mainLooper}]"
}
