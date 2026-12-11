package com.example.managers

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import kotlin.math.abs

class GestureController(
    context: Context,
    private val webView: WebView
) : GestureDetector.SimpleOnGestureListener(), View.OnTouchListener {

    private val gestureDetector = GestureDetector(context, this)

    private val swipeThreshold = 100
    private val swipeVelocityThreshold = 100
    private var isZoomed = false

    init {
        webView.setOnTouchListener(this)
    }

    override fun onTouch(v: View?, event: MotionEvent?): Boolean {
        if (event != null) {
            gestureDetector.onTouchEvent(event)
        }
        // Let the WebView itself handle user scroll/touch as well
        return false 
    }

    override fun onFling(
        e1: MotionEvent?,
        e2: MotionEvent,
        velocityX: Float,
        velocityY: Float
    ): Boolean {
        if (e1 == null) return false
        val diffX = e2.x - e1.x
        val diffY = e2.y - e1.y
        if (abs(diffX) > abs(diffY)) {
            if (abs(diffX) > swipeThreshold && abs(velocityX) > swipeVelocityThreshold) {
                if (diffX > 0 && e1.x < 100f) {
                    // Swipe Right from left edge: Go Back
                    if (webView.canGoBack()) {
                        webView.goBack()
                        return true
                    }
                } else if (diffX < 0 && e1.x > webView.width - 100f) {
                    // Swipe Left from right edge: Go Forward
                    if (webView.canGoForward()) {
                        webView.goForward()
                        return true
                    }
                }
            }
        }
        return false
    }

    override fun onDoubleTap(e: MotionEvent): Boolean {
        if (isZoomed) {
            webView.zoomOut()
            isZoomed = false
        } else {
            webView.zoomIn()
            isZoomed = true
        }
        return true
    }
}
