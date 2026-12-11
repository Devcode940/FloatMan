package com.example.model

import android.webkit.WebView
import kotlinx.coroutines.flow.MutableStateFlow

data class BrowserTab(
    val id: String = java.util.UUID.randomUUID().toString(),
    val url: String = "https://www.google.com",
    val title: String = "New Tab",
    val webView: WebView? = null,
    val isIncognito: Boolean = false,
    val progress: MutableStateFlow<Int> = MutableStateFlow(0)
)
