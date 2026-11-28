package com.novaplayer.pro.ui

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import kotlin.math.abs

class PlayerGestureHelper(
    context: Context,
    private val callback: GestureCallback
) {
    interface GestureCallback {
        fun onSingleTap()
        fun onDoubleTapLeft()
        fun onDoubleTapRight()
        fun onBrightnessSlide(deltaFraction: Float)
        fun onVolumeSlide(deltaFraction: Float)
        fun onHorizontalSeek(deltaMs: Long, isFinal: Boolean)
        fun onPinchZoom(scaleFactor: Float)
        fun onGestureEnd()
    }

    private enum class Mode { NONE, BRIGHTNESS, VOLUME, SEEK }

    private var mode = Mode.NONE
    private var viewWidth = 1
    private var viewHeight = 1
    private var accumulatedSeekMs = 0L

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                callback.onPinchZoom(detector.scaleFactor)
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                callback.onSingleTap()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (e.x < viewWidth / 2f) callback.onDoubleTapLeft() else callback.onDoubleTapRight()
                return true
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                if (e1 == null || scaleDetector.isInProgress) return false
                if (mode == Mode.NONE) {
                    mode = if (abs(distanceX) > abs(distanceY)) {
                        accumulatedSeekMs = 0L
                        Mode.SEEK
                    } else if (e1.x < viewWidth / 2f) {
                        Mode.BRIGHTNESS
                    } else {
                        Mode.VOLUME
                    }
                }
                when (mode) {
                    Mode.BRIGHTNESS -> callback.onBrightnessSlide(distanceY / (viewHeight * 0.7f))
                    Mode.VOLUME -> callback.onVolumeSlide(distanceY / (viewHeight * 0.7f))
                    Mode.SEEK -> {
                        accumulatedSeekMs += (-distanceX / viewWidth * 90_000L).toLong()
                        callback.onHorizontalSeek(accumulatedSeekMs, isFinal = false)
                    }
                    Mode.NONE -> Unit
                }
                return true
            }
        }
    )

    fun onTouchEvent(event: MotionEvent, width: Int, height: Int): Boolean {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        if (event.action == MotionEvent.ACTION_UP || event.action == MotionEvent.ACTION_CANCEL) {
            if (mode == Mode.SEEK) callback.onHorizontalSeek(accumulatedSeekMs, isFinal = true)
            if (mode != Mode.NONE) callback.onGestureEnd()
            mode = Mode.NONE
            accumulatedSeekMs = 0L
        }
        return true
    }
}
