package com.example.managers

import android.content.Context
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import com.example.model.BrowserTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

class TabManager(private val context: Context) {
    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId

    fun createNewTab(url: String = "https://www.google.com", isIncognito: Boolean = false, onPageFinished: (String, String) -> Unit): BrowserTab {
        // Instantiate the webView in Main context
        val webView = WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                
                if (isIncognito) {
                    cacheMode = WebSettings.LOAD_NO_CACHE
                } else {
                    cacheMode = WebSettings.LOAD_DEFAULT
                }
            }

            if (isIncognito) {
                // Set incognito private cookies
                val cookieManager = CookieManager.getInstance()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    cookieManager.setAcceptThirdPartyCookies(this, false)
                }
            }
        }

        val tab = BrowserTab(
            id = UUID.randomUUID().toString(),
            url = url,
            title = "New Tab",
            webView = webView,
            isIncognito = isIncognito
        )

        webView.loadUrl(url)

        val currentList = _tabs.value.toMutableList()
        currentList.add(tab)
        _tabs.value = currentList

        if (_activeTabId.value == null) {
            _activeTabId.value = tab.id
        }

        return tab
    }

    fun updateTab(tabId: String, title: String? = null, url: String? = null) {
        val currentList = _tabs.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == tabId }
        if (index != -1) {
            val tab = currentList[index]
            val updated = tab.copy(
                title = title ?: tab.title,
                url = url ?: tab.url
            )
            currentList[index] = updated
            _tabs.value = currentList
        }
    }

    fun restoreTab(id: String, url: String, title: String, isIncognito: Boolean, onPageFinished: (String, String) -> Unit): BrowserTab {
        // Similar to createNewTab but with predefined id, url, title
        val webView = WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                
                if (isIncognito) {
                    cacheMode = WebSettings.LOAD_NO_CACHE
                } else {
                    cacheMode = WebSettings.LOAD_DEFAULT
                }
            }

            if (isIncognito) {
                val cookieManager = CookieManager.getInstance()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    cookieManager.setAcceptThirdPartyCookies(this, false)
                }
            }
        }

        val tab = BrowserTab(
            id = id,
            url = url,
            title = title,
            webView = webView,
            isIncognito = isIncognito
        )

        webView.loadUrl(url)

        val currentList = _tabs.value.toMutableList()
        currentList.add(tab)
        _tabs.value = currentList

        if (_activeTabId.value == null) {
            _activeTabId.value = tab.id
        }

        return tab
    }

    fun removeTab(tabId: String) {
        val currentList = _tabs.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == tabId }
        if (index != -1) {
            val tab = currentList[index]
            tab.webView?.let { webView ->
                (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                webView.removeAllViews()
                webView.clearHistory()
                webView.destroy()
            }
            currentList.removeAt(index)
            _tabs.value = currentList
            if (_activeTabId.value == tabId) {
                _activeTabId.value = if (currentList.isNotEmpty()) {
                    val nextIndex = if (index >= currentList.size) currentList.size - 1 else index
                    currentList[nextIndex].id
                } else {
                    null
                }
            }
        }
    }

    fun setActiveTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
        }
    }

    fun getActiveTab(): BrowserTab? {
        val id = _activeTabId.value ?: return null
        return _tabs.value.find { it.id == id }
    }

    fun clearAll() {
        _tabs.value.forEach { tab ->
            tab.webView?.let { webView ->
                (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                webView.removeAllViews()
                webView.clearHistory()
                webView.destroy()
            }
        }
        _tabs.value = emptyList()
        _activeTabId.value = null
    }
}
