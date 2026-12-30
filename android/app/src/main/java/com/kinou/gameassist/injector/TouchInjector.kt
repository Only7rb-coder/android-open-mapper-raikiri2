package com.kinou.gameassist.injector

/**
 * Backend-neutral touch injection contract used by the mapping engine.
 * Implementations must serialize pointer events and preserve Android multi-touch semantics,
 * including whole-gesture ACTION_CANCEL behavior.
 */
interface TouchInjector {
    var screenWidth: Int
    var screenHeight: Int

    fun acceptedCount(): Long
    fun rejectedCount(): Long
    fun connect(): Boolean
    fun isConnected(): Boolean
    fun setScreenResolution(w: Int, h: Int)
    fun touchDown(pointerId: Int, x: Float, y: Float, pressure: Float? = null)
    fun touchMove(pointerId: Int, x: Float, y: Float, pressure: Float? = null)
    fun cancelTouch(pointerId: Int, x: Float? = null, y: Float? = null)
    fun touchUp(pointerId: Int, x: Float? = null, y: Float? = null)
    fun releaseAll()
    fun handoff(
        downPointerId: Int, downX: Float, downY: Float,
        upPointerId: Int, upX: Float, upY: Float,
        downPressure: Float? = null
    )
    fun resetAllPointers()
}
