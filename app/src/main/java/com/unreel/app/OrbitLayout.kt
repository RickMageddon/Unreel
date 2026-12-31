package com.unreel.app

import android.content.Context
import android.view.ViewGroup
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Puts the first child in the middle and the others in a circle around it. */
class OrbitLayout(context: Context) : ViewGroup(context) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = min(MeasureSpec.getSize(widthMeasureSpec), context.dp(380))
        val childSpec = MeasureSpec.makeMeasureSpec(size, MeasureSpec.AT_MOST)
        for (i in 0 until childCount) measureChild(getChildAt(i), childSpec, childSpec)
        setMeasuredDimension(size, size)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val center = width / 2
        val outer = 1 until childCount
        val radius = center - (outer.maxOfOrNull { maxOf(getChildAt(it).measuredWidth, getChildAt(it).measuredHeight) } ?: 0) / 2
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val angle = 2 * PI * (i - 1) / outer.count().coerceAtLeast(1) - PI / 2
            val distance = if (i == 0) 0 else radius
            val left = center + (distance * cos(angle)).toInt() - child.measuredWidth / 2
            val top = center + (distance * sin(angle)).toInt() - child.measuredHeight / 2
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
        }
    }
}
