package com.example.ui.screens

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun BrowserScreen(
    url: String,
    onMove: (Float, Float) -> Unit,
    onResize: (Float) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            webViewClient = WebViewClient()
            loadUrl(url)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.DarkGray)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (zoom != 1f) {
                        onResize(zoom)
                    }
                }
            }
    ) {
        // Top bar for dragging and swiping to close
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(Color.Gray)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = {
                            // Empty drag end
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        onMove(dragAmount.x, dragAmount.y)
                        if (dragAmount.y > 50f || dragAmount.x > 50f) {
                            onClose()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text("Drag to move, Swipe to close, Pinch to resize", color = Color.White)
        }

        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize()
        )
    }
}

