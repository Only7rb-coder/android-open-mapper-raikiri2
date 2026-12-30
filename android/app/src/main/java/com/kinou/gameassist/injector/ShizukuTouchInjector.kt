package com.kinou.gameassist.injector

import android.os.DeadObjectException
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

open class ShizukuTouchInjector : TouchInjector {
    companion object {
        private const val TAG = "ShizukuTouchInjector"
    }

    private var helper: IInputManagerHelper? = null
    private val pointerPool = PointerPool()
    private val lock = ReentrantLock()

    override var screenWidth: Int = 2400
    override var screenHeight: Int = 1080

    private var downTime: Long = 0L

    /** Injection observability counters (reset on connect). Not on the hot path. */
    private var injectedAccepted = 0L
    private var injectedRejected = 0L

    /** Number of events accepted by InputManager since the last connect. */
    override fun acceptedCount(): Long = injectedAccepted

    /** Number of events rejected by InputManager since the last connect. */
    override fun rejectedCount(): Long = injectedRejected

    override fun connect(): Boolean {
        val binder = ShizukuManager.getInputBinder() ?: return false
        helper = IInputManagerHelper(binder)
        injectedAccepted = 0
        injectedRejected = 0
        resetAllPointers()
        return true
    }

    override fun isConnected(): Boolean = helper != null

    /**
     * Logs injection failures without leaking exception messages (which may contain binder
     * object addresses or other internals). Only the exception type is recorded.
     */
    private fun handleInjectionError(e: Throwable) {
        val type = e.javaClass.simpleName
        when {
            e is DeadObjectException || e is RemoteException -> {
                Log.e(TAG, "Shizuku input binder died or was lost ($type)")
                helper = null
                ShizukuManager.checkStatus()
            }
            e is SecurityException -> {
                Log.e(TAG, "SecurityException during input injection ($type)")
                helper = null
                ShizukuManager.checkStatus()
            }
            else -> Log.w(TAG, "Non-fatal error injecting input event ($type)")
        }
    }

    /**
     * Treats a rejected event as a broken gesture: attempts a best-effort whole-gesture
     * [ACTION_CANCEL] (Android-wide, applies to all pointers), clears local pointer state, and
     * only removes a pointer after an accepted UP. Returns whether the event was accepted.
     */
    private fun inject(h: IInputManagerHelper, event: MotionEvent): Boolean {
        val accepted = try {
            h.injectInputEvent(event, 0)
        } catch (e: Throwable) {
            handleInjectionError(e)
            false
        }
        if (accepted) {
            injectedAccepted++
            return true
        }
        injectedRejected++

        Log.w(TAG, "InputManager rejected a touch event; cancelling local gesture state")
        val count = pointerPool.getActiveCount()
        if (count > 0) {
            pointerPool.populatePointerBuffers(-1)
            val cancel = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, count,
                pointerPool.cachedProperties, pointerPool.cachedCoords, 0, 0,
                1.0f, 1.0f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
            )
            try {
                h.injectInputEvent(cancel, 0)
            } catch (e: Throwable) {
                handleInjectionError(e)
            } finally {
                cancel.recycle()
            }
        }
        pointerPool.clear()
        return false
    }

    private fun injectAndRecycle(h: IInputManagerHelper, event: MotionEvent): Boolean = try {
        inject(h, event)
    } finally {
        event.recycle()
    }

    override fun setScreenResolution(w: Int, h: Int) {
        lock.withLock {
            screenWidth = maxOf(w, h)
            screenHeight = minOf(w, h)
        }
    }

    override fun touchDown(pointerId: Int, x: Float, y: Float, pressure: Float?) {
        lock.withLock {
            val h = helper ?: return

            val clampedX = x.coerceIn(0f, screenWidth.toFloat())
            val clampedY = y.coerceIn(0f, screenHeight.toFloat())

            val isFirstPointer = pointerPool.getActiveCount() == 0
            if (isFirstPointer) {
                downTime = SystemClock.uptimeMillis()
            }
            val eventTime = SystemClock.uptimeMillis()

            pointerPool.addOrUpdate(pointerId, clampedX, clampedY, pressure)
            val targetIndex = pointerPool.populatePointerBuffers(pointerId)
            val count = pointerPool.getActiveCount()
            val action = if (isFirstPointer) {
                MotionEvent.ACTION_DOWN
            } else {
                MotionEvent.ACTION_POINTER_DOWN or (targetIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
            }

            val event = MotionEvent.obtain(
                downTime,
                eventTime,
                action,
                count,
                pointerPool.cachedProperties,
                pointerPool.cachedCoords,
                0,
                0,
                1.0f,
                1.0f,
                0,
                0,
                InputDevice.SOURCE_TOUCHSCREEN,
                0
            )

            // Injection sous le verrou pour sérialiser le flux DOWN/MOVE/UP entre
            // les producteurs concurrents (boucle engine, main thread, lecteur /dev/input).
            injectAndRecycle(h, event)
        }
    }

    override fun touchMove(pointerId: Int, x: Float, y: Float, pressure: Float?) {
        lock.withLock {
            val h = helper ?: return
            if (!pointerPool.contains(pointerId)) return

            val clampedX = x.coerceIn(0f, screenWidth.toFloat())
            val clampedY = y.coerceIn(0f, screenHeight.toFloat())
            val eventTime = SystemClock.uptimeMillis()

            pointerPool.addOrUpdate(pointerId, clampedX, clampedY, pressure)
            pointerPool.populatePointerBuffers(pointerId)
            val count = pointerPool.getActiveCount()

            val event = MotionEvent.obtain(
                downTime,
                eventTime,
                MotionEvent.ACTION_MOVE,
                count,
                pointerPool.cachedProperties,
                pointerPool.cachedCoords,
                0,
                0,
                1.0f,
                1.0f,
                0,
                0,
                InputDevice.SOURCE_TOUCHSCREEN,
                0
            )

            injectAndRecycle(h, event)
        }
    }

    /** Cancels the entire gesture; Android's ACTION_CANCEL is not scoped to one pointer. */
    override fun cancelTouch(pointerId: Int, x: Float?, y: Float?) {
        lock.withLock {
            val h = helper ?: return
            if (!pointerPool.contains(pointerId)) return

            val lastState = pointerPool.get(pointerId)
            if (x != null || y != null) {
                pointerPool.addOrUpdate(
                    pointerId,
                    (x ?: lastState?.x ?: 0f).coerceIn(0f, screenWidth.toFloat()),
                    (y ?: lastState?.y ?: 0f).coerceIn(0f, screenHeight.toFloat())
                )
            }
            val eventTime = SystemClock.uptimeMillis()
            pointerPool.populatePointerBuffers(-1)
            val count = pointerPool.getActiveCount()

            val event = MotionEvent.obtain(
                downTime,
                eventTime,
                MotionEvent.ACTION_CANCEL,
                count,
                pointerPool.cachedProperties,
                pointerPool.cachedCoords,
                0,
                0,
                1.0f,
                1.0f,
                0,
                0,
                InputDevice.SOURCE_TOUCHSCREEN,
                0
            )

            injectAndRecycle(h, event)
            pointerPool.clear()
        }
    }

    override fun touchUp(pointerId: Int, x: Float?, y: Float?) {
        lock.withLock {
            val h = helper ?: return
            if (!pointerPool.contains(pointerId)) return

            val lastState = pointerPool.get(pointerId)
            val finalX = (x ?: lastState?.x ?: 0f).coerceIn(0f, screenWidth.toFloat())
            val finalY = (y ?: lastState?.y ?: 0f).coerceIn(0f, screenHeight.toFloat())
            val eventTime = SystemClock.uptimeMillis()

            pointerPool.addOrUpdate(pointerId, finalX, finalY, 0.0f)

            val isLastPointer = pointerPool.getActiveCount() == 1
            val targetIndex = pointerPool.populatePointerBuffers(pointerId)
            val count = pointerPool.getActiveCount()

            val action = if (isLastPointer) {
                MotionEvent.ACTION_UP
            } else {
                MotionEvent.ACTION_POINTER_UP or (targetIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
            }

            val event = MotionEvent.obtain(
                downTime,
                eventTime,
                action,
                count,
                pointerPool.cachedProperties,
                pointerPool.cachedCoords,
                0,
                0,
                1.0f,
                1.0f,
                0,
                0,
                InputDevice.SOURCE_TOUCHSCREEN,
                0
            )

            if (injectAndRecycle(h, event)) pointerPool.remove(pointerId)
        }
    }

    override fun releaseAll() {
        lock.withLock {
            val h = helper ?: return
            if (pointerPool.getActiveCount() == 0) return

            val eventTime = SystemClock.uptimeMillis()
            pointerPool.populatePointerBuffers(-1)
            val count = pointerPool.getActiveCount()

            val event = MotionEvent.obtain(
                downTime,
                eventTime,
                MotionEvent.ACTION_CANCEL,
                count,
                pointerPool.cachedProperties,
                pointerPool.cachedCoords,
                0,
                0,
                1.0f,
                1.0f,
                0,
                0,
                InputDevice.SOURCE_TOUCHSCREEN,
                0
            )

            injectAndRecycle(h, event)
            pointerPool.clear()
        }
    }

    /**
     * Atomically executes a dual-pointer handoff (touchDown on nextPointer + touchUp on oldPointer)
     * within a single lock critical section, eliminating race conditions during continuous 360° camera rotation.
     */
    override fun handoff(
        downPointerId: Int, downX: Float, downY: Float,
        upPointerId: Int, upX: Float, upY: Float,
        downPressure: Float?
    ) {
        lock.withLock {
            val h = helper ?: return
            val eventTime = SystemClock.uptimeMillis()

            // 1. Touch DOWN new pointer at center
            val clampedDownX = downX.coerceIn(0f, screenWidth.toFloat())
            val clampedDownY = downY.coerceIn(0f, screenHeight.toFloat())

            val isFirstPointer = pointerPool.getActiveCount() == 0
            if (isFirstPointer) {
                downTime = eventTime
            }

            pointerPool.addOrUpdate(downPointerId, clampedDownX, clampedDownY, downPressure)
            val downTargetIndex = pointerPool.populatePointerBuffers(downPointerId)
            val downCount = pointerPool.getActiveCount()

            val downAction = if (isFirstPointer) {
                MotionEvent.ACTION_DOWN
            } else {
                MotionEvent.ACTION_POINTER_DOWN or (downTargetIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
            }

            val downEvent = MotionEvent.obtain(
                downTime,
                eventTime,
                downAction,
                downCount,
                pointerPool.cachedProperties,
                pointerPool.cachedCoords,
                0,
                0,
                1.0f,
                1.0f,
                0,
                0,
                InputDevice.SOURCE_TOUCHSCREEN,
                0
            )

            if (!injectAndRecycle(h, downEvent)) return@withLock

            // 2. Touch UP old pointer at current edge
            if (pointerPool.contains(upPointerId)) {
                val clampedUpX = upX.coerceIn(0f, screenWidth.toFloat())
                val clampedUpY = upY.coerceIn(0f, screenHeight.toFloat())

                pointerPool.addOrUpdate(upPointerId, clampedUpX, clampedUpY, 0.0f)

                val isLastPointer = pointerPool.getActiveCount() == 1
                val upTargetIndex = pointerPool.populatePointerBuffers(upPointerId)
                val upCount = pointerPool.getActiveCount()

                val upAction = if (isLastPointer) {
                    MotionEvent.ACTION_UP
                } else {
                    MotionEvent.ACTION_POINTER_UP or (upTargetIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
                }

                val upEvent = MotionEvent.obtain(
                    downTime,
                    eventTime,
                    upAction,
                    upCount,
                    pointerPool.cachedProperties,
                    pointerPool.cachedCoords,
                    0,
                    0,
                    1.0f,
                    1.0f,
                    0,
                    0,
                    InputDevice.SOURCE_TOUCHSCREEN,
                    0
                )

                if (injectAndRecycle(h, upEvent)) pointerPool.remove(upPointerId)
            }
        }
    }

    /**
     * Releases every tracked pointer with a single whole-gesture ACTION_CANCEL (using the
     * pre-allocated [PointerPool.cachedProperties] / [PointerPool.cachedCoords] buffers, so no
     * heap allocation occurs), then clears the local pool. Errors on these preventive cancels are
     * ignored so a bind that isn't ready yet isn't torn down.
     */
    override fun resetAllPointers() {
        lock.withLock {
            val h = helper ?: return
            val now = SystemClock.uptimeMillis()
            val count = pointerPool.getActiveCount()
            if (count > 0) {
                pointerPool.populatePointerBuffers(-1)
                var ev: MotionEvent? = null
                try {
                    ev = MotionEvent.obtain(
                        now - 100,
                        now,
                        MotionEvent.ACTION_CANCEL,
                        count,
                        pointerPool.cachedProperties,
                        pointerPool.cachedCoords,
                        0,
                        0,
                        1.0f,
                        1.0f,
                        0,
                        0,
                        InputDevice.SOURCE_TOUCHSCREEN,
                        0
                    )
                    ev?.let { inject(h, it) }
                } catch (_: Throwable) {
                    // Ignorer les erreurs sur les cancels préventifs pour ne pas tuer le helper au démarrage
                } finally {
                    try { ev?.recycle() } catch (_: Throwable) {}
                }
            }
            pointerPool.clear()
        }
    }
}
