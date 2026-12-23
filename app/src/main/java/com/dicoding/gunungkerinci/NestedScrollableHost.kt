
package com.dicoding.gunungkerinci

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

class NestedScrollableHost @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val touchSlop =
        ViewConfiguration.get(context).scaledTouchSlop

    private var initialX = 0f
    private var initialY = 0f

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {

        when (event.actionMasked) {

            MotionEvent.ACTION_DOWN -> {
                initialX = event.x
                initialY = event.y

                parent.requestDisallowInterceptTouchEvent(false)
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = abs(event.x - initialX)
                val dy = abs(event.y - initialY)

                if (dx > touchSlop && dx > dy) {
                    // Gesture horizontal: prioritaskan ViewPager2
                    parent.requestDisallowInterceptTouchEvent(true)

                } else if (dy > touchSlop && dy > dx) {
                    // Gesture vertikal: izinkan parent menangani scroll
                    parent.requestDisallowInterceptTouchEvent(false)
                }
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                parent.requestDisallowInterceptTouchEvent(false)
            }
        }

        return super.dispatchTouchEvent(event)
    }
}
