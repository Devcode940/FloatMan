package com.example.managers

import android.webkit.WebView

class MediaSessionHelper {

    fun play(webView: WebView?) {
        val js = """
            (function() {
                var media = document.querySelector('video, audio');
                if (media) media.play();
            })();
        """.trimIndent()
        webView?.evaluateJavascript(js, null)
    }

    fun pause(webView: WebView?) {
        val js = """
            (function() {
                var media = document.querySelector('video, audio');
                if (media) media.pause();
            })();
        """.trimIndent()
        webView?.evaluateJavascript(js, null)
    }

    fun skipForward(webView: WebView?) {
        val js = """
            (function() {
                var media = document.querySelector('video, audio');
                if (media) media.currentTime += 10;
            })();
        """.trimIndent()
        webView?.evaluateJavascript(js, null)
    }

    fun skipBackward(webView: WebView?) {
        val js = """
            (function() {
                var media = document.querySelector('video, audio');
                if (media) media.currentTime -= 10;
            })();
        """.trimIndent()
        webView?.evaluateJavascript(js, null)
    }
}
