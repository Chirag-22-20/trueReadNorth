package com.sujanix.truereadlink.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
//import com.sujanix.truereadlink.OCRModelExecutor

//class BoundingBoxView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
//    private var paint: Paint = Paint().apply {
//        color = Color.YELLOW
//        style = Paint.Style.STROKE
//        strokeWidth = 5f
//    }
//    private var box: RectF? = null
//    private var initialWidth = 300f
//    private var initialHeight = 130f
//
//    private val touchPadding = 30f
//    private var dragging = false
//    private var resizingCorner: Corner? = null
//    private var startX = 0f
//    private var startY = 0f
//
//    enum class Corner {
//        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, NONE
//    }
//
//    init {
//        isFocusable = true
//        isFocusableInTouchMode = true
//    }
//
//    override fun onDraw(canvas: Canvas) {
//        super.onDraw(canvas)
//        box?.let {
//            canvas.drawRect(it, paint)
//        }
//    }
//
//    override fun onTouchEvent(event: MotionEvent): Boolean {
//        when (event.action) {
//            MotionEvent.ACTION_DOWN -> {
//                startX = event.x
//                startY = event.y
//                if (box == null) {
//                    box = RectF(startX, startY, startX + initialWidth, startY + initialHeight)
//                } else {
//                    resizingCorner = getTouchedCorner(startX, startY, box!!)
//                    dragging = resizingCorner == Corner.NONE && box!!.contains(startX, startY)
//                }
//                invalidate()
//                return true
//            }
//            MotionEvent.ACTION_MOVE -> {
//                box?.let {
//                    if (dragging) {
//                        val dx = event.x - startX
//                        val dy = event.y - startY
//                        it.offset(dx, dy)
//                        startX = event.x
//                        startY = event.y
//                    } else if (resizingCorner != Corner.NONE) {
//                        resizeBox(event.x, event.y)
//                    }
//                    invalidate()
//                }
//                return true
//            }
//            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
//                dragging = false
//                resizingCorner = Corner.NONE
//                performClick()
//                return true
//            }
//        }
//        return super.onTouchEvent(event)
//    }
//
//    private fun getTouchedCorner(x: Float, y: Float, box: RectF): Corner {
//        return when {
//            isWithinBounds(x, y, box.left, box.top) -> Corner.TOP_LEFT
//            isWithinBounds(x, y, box.right, box.top) -> Corner.TOP_RIGHT
//            isWithinBounds(x, y, box.left, box.bottom) -> Corner.BOTTOM_LEFT
//            isWithinBounds(x, y, box.right, box.bottom) -> Corner.BOTTOM_RIGHT
//            else -> Corner.NONE
//        }
//    }
//
//    private fun isWithinBounds(x: Float, y: Float, boundX: Float, boundY: Float): Boolean {
//        return Math.abs(x - boundX) <= touchPadding && Math.abs(y - boundY) <= touchPadding
//    }
//
//    private fun resizeBox(x: Float, y: Float) {
//        box?.let {
//            when (resizingCorner) {
//                Corner.TOP_LEFT -> {
//                    it.left = x
//                    it.top = y
//                }
//                Corner.TOP_RIGHT -> {
//                    it.right = x
//                    it.top = y
//                }
//                Corner.BOTTOM_LEFT -> {
//                    it.left = x
//                    it.bottom = y
//                }
//                Corner.BOTTOM_RIGHT -> {
//                    it.right = x
//                    it.bottom = y
//                }
//                else -> {}
//            }
//        }
//    }
//
//    override fun performClick(): Boolean {
//        super.performClick()
//        return true
//    }
//
//    fun getBoundingBox(): OCRModelExecutor.BoundingBox {
//        return OCRModelExecutor.BoundingBox().apply {
//            x_min = box?.left ?: 0f
//            y_min = box?.top ?: 0f
//            x_max = box?.right ?: 0f
//            y_max = box?.bottom ?: 0f
//        }
//    }
//}