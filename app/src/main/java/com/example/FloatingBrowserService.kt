package com.example

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.view.*
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationCompat
import android.app.Service
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.database.AppDatabase
import com.example.database.BookmarkEntity
import com.example.database.HistoryEntity
import com.example.managers.*
import com.example.model.BrowserTab
import com.example.ui.theme.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FloatingBrowserService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val store = ViewModelStore()
    override val viewModelStore: ViewModelStore get() = store

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private lateinit var windowManager: WindowManager
    private var floatingRootView: FrameLayout? = null
    private lateinit var layoutParams: WindowManager.LayoutParams

    // Managers & Handlers
    private lateinit var db: AppDatabase
    private lateinit var tabManager: TabManager
    private lateinit var adBlocker: AdBlocker
    private lateinit var downloadHandler: DownloadHandler
    private lateinit var smartSearch: SmartSearch
    private lateinit var aiSummarizer: AiSummarizer
    private lateinit var mediaSessionHelper: MediaSessionHelper
    private lateinit var passwordManager: PasswordManager
    private lateinit var suggestionManager: SuggestionManager
    private var shakeDetector: ShakeDetector? = null

    private lateinit var windowManagerHelper: WindowManagerHelper
    private lateinit var miniAppManager: MiniAppManager

    private val serviceScope = CoroutineScope(Dispatchers.Main)

    // Window coordinate states
    private var currentWidth = 900
    private var currentHeight = 1100
    private var currentX = 50
    private var currentY = 150
    private var isMinimized = false

    override fun onCreate() {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        // Initialize DB & Helper tools
        db = AppDatabase.getDatabase(this)
        tabManager = TabManager(this)
        adBlocker = AdBlocker()
        downloadHandler = DownloadHandler(this)
        smartSearch = SmartSearch()
        aiSummarizer = AiSummarizer()
        mediaSessionHelper = MediaSessionHelper()
        passwordManager = PasswordManager(db.passwordDao(), serviceScope)
        suggestionManager = SuggestionManager(db.historyDao())

        windowManagerHelper = WindowManagerHelper(this)
        miniAppManager = MiniAppManager(this, windowManagerHelper, db.noteDao())

        // Restore Tabs
        serviceScope.launch(Dispatchers.IO) {
            val savedTabs = db.tabDao().getAllTabs()
            withContext(Dispatchers.Main) {
                if (savedTabs.isEmpty()) {
                    // Create default tab if empty
                    createNewTab("https://www.google.com")
                } else {
                    savedTabs.forEach { tabEntity ->
                        val restoredTab = tabManager.restoreTab(
                            id = tabEntity.id,
                            url = tabEntity.url,
                            title = tabEntity.title,
                            isIncognito = tabEntity.isIncognito
                        ) { webUrl, title ->
                            if (!tabEntity.isIncognito) {
                                serviceScope.launch(Dispatchers.IO) {
                                    db.historyDao().insert(HistoryEntity(url = webUrl, title = title))
                                }
                            }
                        }
                        setupWebView(restoredTab, tabEntity.isIncognito)
                    }
                }
            }
        }

        // Setup notification channel and start foreground service
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildForegroundNotification())

        // Start Floating overlay UI
        showFloatingWindow()

        // Setup Sensor-Based Shake Detector
        shakeDetector = ShakeDetector(this) {
            tabManager.getActiveTab()?.webView?.let { webView ->
                webView.reload()
                Toast.makeText(this, "Shake detected: Refreshing!", Toast.LENGTH_SHORT).show()
            }
        }.apply { start() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val miniAppName = intent?.getStringExtra(EXTRA_LAUNCH_MINI_APP)
        if (!miniAppName.isNullOrBlank()) {
            val type = runCatching { com.example.model.WindowType.valueOf(miniAppName) }.getOrNull()
            if (type != null) {
                miniAppManager.launchApp(type)
            }
        }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Floating Browser Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the Floating Browser Pro running in the background."
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundNotification(): Notification {
        val clickIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, clickIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Floating Browser Pro")
            .setContentText("Floating overlay is active. Tap to open dashboard.")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun showFloatingWindow() {
        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        layoutParams = WindowManager.LayoutParams(
            currentWidth,
            currentHeight,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = currentX
            y = currentY
        }

        floatingRootView = FrameLayout(this)
        val composeView = ComposeView(this).apply {
            setContent {
                MyApplicationTheme {
                    FloatingBrowserContent()
                }
            }
        }

        // Extremely important: Set owners so lifecycle events and Compose works correctly in a Service
        composeView.setViewTreeLifecycleOwner(this)
        composeView.setViewTreeViewModelStoreOwner(this)
        composeView.setViewTreeSavedStateRegistryOwner(this)

        floatingRootView?.addView(composeView)
        windowManager.addView(floatingRootView, layoutParams)
    }

    @Composable
    fun FloatingBrowserContent() {
        val activeTabId by tabManager.activeTabId.collectAsState()
        val tabList by tabManager.tabs.collectAsState()

        var currentOpacity by remember { mutableStateOf(0.95f) }
        var isOverlayMinimized by remember { mutableStateOf(false) }

        // Smart UI controls
        var searchInput by remember { mutableStateOf("") }
        var isBookmarked by remember { mutableStateOf(false) }
        var isIncognitoMode by remember { mutableStateOf(false) }

        // Find in Page states
        var showFindInPage by remember { mutableStateOf(false) }
        var findQuery by remember { mutableStateOf("") }
        var currentMatchIndex by remember { mutableStateOf(0) }
        var totalMatchCount by remember { mutableStateOf(0) }

        // Password capture dialog
        var showPasswordSaveDialog by remember { mutableStateOf(false) }
        var capturedUsername by remember { mutableStateOf("") }
        var capturedPassword by remember { mutableStateOf("") }
        var capturedUrl by remember { mutableStateOf("") }

        // Suggestions
        var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }

        // AI Summary drawer state
        var isAiPaneOpen by remember { mutableStateOf(false) }
        var aiSummaryText by remember { mutableStateOf("Ready to summarize...") }
        var isAiLoading by remember { mutableStateOf(false) }

        // Media tracker state
        var showMediaController by remember { mutableStateOf(false) }
        var showAppsTray by remember { mutableStateOf(false) }

        val activeTab = tabList.find { it.id == activeTabId }

        // Observe URL to update inputs, bookmark state, autofills, etc.
        LaunchedEffect(activeTab?.url) {
            activeTab?.url?.let { currentUrl ->
                searchInput = currentUrl
                // Check bookmark in DB
                db.bookmarkDao().isBookmarked(currentUrl).collect { bookmarked ->
                    isBookmarked = bookmarked
                }
            }
        }

        // Smart suggestion loading
        LaunchedEffect(searchInput) {
            if (searchInput.trim().length >= 2 && !searchInput.startsWith("http")) {
                suggestions = suggestionManager.getSuggestions(searchInput)
            } else {
                suggestions = emptyList()
            }
        }

        Card(
            modifier = Modifier
                .fillMaxSize()
                .alpha(currentOpacity)
                .clip(RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = SophisticatedFloatingBg),
            border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(SophisticatedBorder))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {

                // 1. Interactive Custom Title Bar
                TitleBar(
                    title = activeTab?.title ?: "FloatMaster",
                    opacity = currentOpacity,
                    onOpacityChange = {
                        currentOpacity = it
                        updateWindowAlpha(it)
                    },
                    isMinimized = isOverlayMinimized,
                    onMinimizeToggle = {
                        isOverlayMinimized = !isOverlayMinimized
                        toggleMinimize(isOverlayMinimized)
                    },
                    onClose = { stopSelf() }
                )

                if (!isOverlayMinimized) {
                    Divider(color = SophisticatedBorder, thickness = 1.dp)

                    // 2. Tab switcher bar
                    TabSwitcherBar(
                        tabs = tabList,
                        activeTabId = activeTabId,
                        onTabSelect = { id -> tabManager.setActiveTab(id) },
                        onTabClose = { id -> 
                            tabManager.removeTab(id)
                            serviceScope.launch(Dispatchers.IO) {
                                db.tabDao().deleteById(id)
                            }
                        },
                        onAddTab = { createNewTab() }
                    )

                    Divider(color = SophisticatedBorder, thickness = 1.dp)

                    // 3. Navigation browser chrome
                    BrowserNavBar(
                        url = searchInput,
                        onUrlChange = { searchInput = it },
                        onGo = {
                            val resolvedUrl = smartSearch.resolveUrl(searchInput)
                            activeTab?.webView?.loadUrl(resolvedUrl)
                        },
                        canGoBack = activeTab?.webView?.canGoBack() == true,
                        canGoForward = activeTab?.webView?.canGoForward() == true,
                        onBack = { activeTab?.webView?.goBack() },
                        onForward = { activeTab?.webView?.goForward() },
                        onRefresh = { activeTab?.webView?.reload() },
                        onHome = { activeTab?.webView?.loadUrl("https://www.google.com") },
                        isBookmarked = isBookmarked,
                        onBookmarkToggle = {
                            activeTab?.let { tab ->
                                serviceScope.launch {
                                    if (isBookmarked) {
                                        db.bookmarkDao().deleteByUrl(tab.url)
                                        Toast.makeText(this@FloatingBrowserService, "Bookmark removed", Toast.LENGTH_SHORT).show()
                                    } else {
                                        db.bookmarkDao().insert(BookmarkEntity(url = tab.url, title = tab.title))
                                        Toast.makeText(this@FloatingBrowserService, "Bookmark saved", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        isIncognito = isIncognitoMode,
                        onIncognitoToggle = {
                            isIncognitoMode = !isIncognitoMode
                            createNewTab(activeTab?.url ?: "https://www.google.com", isIncognitoMode)
                            // Remove previous non-incognito tab if desired
                            activeTab?.id?.let { 
                                tabManager.removeTab(it) 
                                serviceScope.launch(Dispatchers.IO) {
                                    db.tabDao().deleteById(it)
                                }
                            }
                            Toast.makeText(this@FloatingBrowserService, if (isIncognitoMode) "Incognito mode active" else "Incognito mode inactive", Toast.LENGTH_SHORT).show()
                        },
                        onAiSumClick = {
                            isAiPaneOpen = !isAiPaneOpen
                            if (isAiPaneOpen) {
                                triggerAiSummary(activeTab) { summary ->
                                    aiSummaryText = summary
                                    isAiLoading = false
                                }
                                isAiLoading = true
                            }
                        },
                        onFindInPageClick = { showFindInPage = !showFindInPage },
                        onMediaClick = { showMediaController = !showMediaController },
                        onAppsClick = { showAppsTray = !showAppsTray }
                    )

                    val progressFlow = activeTab?.progress ?: kotlinx.coroutines.flow.MutableStateFlow(0)
                    val progress by progressFlow.collectAsState()
                    if (progress in 1..99) {
                        LinearProgressIndicator(
                            progress = progress / 100f,
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = SophisticatedPrimary,
                            trackColor = Color.Transparent
                        )
                    }

                    // Suggestions dropdown popup inside layout
                    if (suggestions.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SophisticatedToolbarBg)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Column {
                                suggestions.forEach { suggestion ->
                                    Text(
                                        text = suggestion,
                                        color = SophisticatedTextPrimary,
                                        fontSize = 13.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                searchInput = suggestion
                                                val resolvedUrl = smartSearch.resolveUrl(suggestion)
                                                activeTab?.webView?.loadUrl(resolvedUrl)
                                                suggestions = emptyList()
                                            }
                                            .padding(vertical = 8.dp, horizontal = 12.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Floating Mini Apps Tray
                    AnimatedVisibility(visible = showAppsTray) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SophisticatedToolbarBg)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                Button(onClick = { 
                                    showAppsTray = false
                                    miniAppManager.launchApp(com.example.model.WindowType.CALCULATOR) 
                                }, colors = ButtonDefaults.buttonColors(containerColor = SophisticatedPrimaryDark)) {
                                    Text("🧮 Calculator", fontSize = 12.sp)
                                }
                            }
                            item {
                                Button(onClick = { 
                                    showAppsTray = false
                                    miniAppManager.launchApp(com.example.model.WindowType.NOTES) 
                                }, colors = ButtonDefaults.buttonColors(containerColor = SophisticatedPrimaryDark)) {
                                    Text("📝 Notes", fontSize = 12.sp)
                                }
                            }
                            item {
                                Button(onClick = { 
                                    showAppsTray = false
                                    miniAppManager.launchApp(com.example.model.WindowType.TRANSLATOR) 
                                }, colors = ButtonDefaults.buttonColors(containerColor = SophisticatedPrimaryDark)) {
                                    Text("🌐 Translator", fontSize = 12.sp)
                                }
                            }
                            item {
                                Button(onClick = { 
                                    showAppsTray = false
                                    miniAppManager.launchApp(com.example.model.WindowType.STOPWATCH) 
                                }, colors = ButtonDefaults.buttonColors(containerColor = SophisticatedPrimaryDark)) {
                                    Text("⏱️ Stopwatch", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // Find In Page Toolbar
                    AnimatedVisibility(visible = showFindInPage) {
                        FindInPageControls(
                            query = findQuery,
                            onQueryChange = { q ->
                                findQuery = q
                                activeTab?.webView?.findAllAsync(q)
                            },
                            currentMatch = currentMatchIndex,
                            totalMatches = totalMatchCount,
                            onNext = {
                                activeTab?.webView?.findNext(true)
                            },
                            onPrev = {
                                activeTab?.webView?.findNext(false)
                            },
                            onClose = {
                                showFindInPage = false
                                activeTab?.webView?.clearMatches()
                            }
                        )
                    }

                    // Media Player Session Controls overlay
                    AnimatedVisibility(visible = showMediaController) {
                        MediaControllerPane(
                            onPlay = { mediaSessionHelper.play(activeTab?.webView) },
                            onPause = { mediaSessionHelper.pause(activeTab?.webView) },
                            onSkipForward = { mediaSessionHelper.skipForward(activeTab?.webView) },
                            onSkipBackward = { mediaSessionHelper.skipBackward(activeTab?.webView) }
                        )
                    }

                    // MAIN Content area holding the active WebView and the parallel side Gemini pane
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            // Left pane: WebView renderer
                            Box(modifier = Modifier.weight(1f)) {
                                if (activeTab?.webView != null) {
                                    AndroidView(
                                        factory = { context ->
                                            FrameLayout(context).apply {
                                                layoutParams = ViewGroup.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT
                                                )
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                        update = { container ->
                                            val webView = activeTab.webView
                                            container.removeAllViews()
                                            if (webView != null) {
                                                (webView.parent as? ViewGroup)?.removeView(webView)
                                                container.addView(webView)
                                                
                                                // Handle find listener setup
                                                webView.setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
                                                    if (isDoneCounting) {
                                                        currentMatchIndex = activeMatchOrdinal + 1
                                                        totalMatchCount = numberOfMatches
                                                    }
                                                }
                                            }
                                        }
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(SophisticatedBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = SophisticatedPrimary)
                                    }
                                }
                            }

                            // Right pane: AI summarizer panel (takes 40% width on Expanded screens)
                            AnimatedVisibility(visible = isAiPaneOpen) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(280.dp)
                                        .background(SophisticatedToolbarBg)
                                        .padding(12.dp)
                                ) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Gemini AI Summary",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = SophisticatedPrimary
                                            )
                                            IconButton(
                                                onClick = { isAiPaneOpen = false },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(android.R.drawable.ic_menu_close_clear_cancel),
                                                    contentDescription = "Close Summary",
                                                    tint = SophisticatedAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        if (isAiLoading) {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    CircularProgressIndicator(color = SophisticatedPrimary)
                                                    Spacer(modifier = Modifier.height(12.dp))
                                                    Text("Analyzing webpage contents...", fontSize = 11.sp, color = SophisticatedTextSecondary)
                                                }
                                            }
                                        } else {
                                            Box(modifier = Modifier.fillMaxSize()) {
                                                Text(
                                                    text = aiSummaryText,
                                                    color = SophisticatedTextPrimary,
                                                    fontSize = 12.sp,
                                                    lineHeight = 18.sp,
                                                    fontFamily = FontFamily.SansSerif
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Resize Corner Handle (Bottom-Right Interaction)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(24.dp)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        resizeWindow(dragAmount.x.toInt(), dragAmount.y.toInt())
                                    }
                                }
                                .background(
                                    color = SophisticatedPrimary.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(topStart = 24.dp)
                                ),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            Text(
                                "◪",
                                color = SophisticatedTextPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(bottom = 2.dp, end = 2.dp)
                            )
                        }
                    }
                } else {
                    // Minimized state placeholder text indicating active background page
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .background(SophisticatedToolbarBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Browser Pro: Minimized Workspace",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = SophisticatedPrimary
                        )
                    }
                }
            }
        }

        // 4. Password Saver Autofill Prompt Dialog
        if (showPasswordSaveDialog) {
            AlertDialog(
                onDismissRequest = { showPasswordSaveDialog = false },
                title = { Text("Save Credentials?", color = SophisticatedTextPrimary, fontSize = 16.sp) },
                text = {
                    Column {
                        Text("Save username/password for ${passwordManager.extractDomain(capturedUrl)}?", color = SophisticatedTextSecondary, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Username: $capturedUsername", color = SophisticatedTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = SophisticatedPrimary),
                        onClick = {
                            val domain = passwordManager.extractDomain(capturedUrl)
                            passwordManager.saveCredential(domain, capturedUsername, capturedPassword) {
                                showPasswordSaveDialog = false
                                Toast.makeText(this@FloatingBrowserService, "Credentials saved!", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPasswordSaveDialog = false }) {
                        Text("Never", color = SophisticatedTextSecondary)
                    }
                },
                containerColor = SophisticatedToolbarBg
            )
        }
    }

    @Composable
    fun TitleBar(
        title: String,
        opacity: Float,
        onOpacityChange: (Float) -> Unit,
        isMinimized: Boolean,
        onMinimizeToggle: () -> Unit,
        onClose: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(SophisticatedToolbarBg)
                .pointerInput(Unit) {
                    var lastX = 0f
                    var lastY = 0f
                    detectDragGestures(
                        onDragStart = { offset ->
                            lastX = offset.x
                            lastY = offset.y
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragWindow(dragAmount.x.toInt(), dragAmount.y.toInt())
                        }
                    )
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Drag icon representing raw coordinates movement
            Icon(
                painter = painterResource(android.R.drawable.ic_menu_sort_by_size),
                contentDescription = "Drag Window",
                tint = SophisticatedPrimary,
                modifier = Modifier
                    .size(20.dp)
                    .alpha(0.8f)
            )

            Spacer(modifier = Modifier.width(8.dp))

            // Webpage active tab title
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = SophisticatedTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // Opacity control slider
            Text(
                text = "💧${(opacity * 100).toInt()}%",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = SophisticatedTextSecondary
            )
            Slider(
                value = opacity,
                onValueChange = onOpacityChange,
                valueRange = 0.25f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = SophisticatedPrimary,
                    activeTrackColor = SophisticatedPrimary,
                    inactiveTrackColor = SophisticatedBorder
                ),
                modifier = Modifier
                    .width(86.dp)
                    .height(24.dp)
                    .testTag("browser_opacity_slider")
            )

            Spacer(modifier = Modifier.width(8.dp))

            // Minimize toggle trigger
            IconButton(
                onClick = onMinimizeToggle,
                modifier = Modifier.size(28.dp)
            ) {
                Text(
                    text = if (isMinimized) "▭" else "−",
                    color = SophisticatedPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Absolute close overlay execution
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(28.dp)
            ) {
                Text(
                    text = "✕",
                    color = SophisticatedAccent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    @Composable
    fun TabSwitcherBar(
        tabs: List<BrowserTab>,
        activeTabId: String?,
        onTabSelect: (String) -> Unit,
        onTabClose: (String) -> Unit,
        onAddTab: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(SophisticatedBg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(tabs) { tab ->
                    val isActive = tab.id == activeTabId
                    Button(
                        onClick = { onTabSelect(tab.id) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isActive) SophisticatedToolbarBg else SophisticatedBg
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 140.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (tab.isIncognito) "🕶 ${tab.title}" else tab.title,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isActive) SophisticatedPrimary else SophisticatedTextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            // Close individual tab
                            Text(
                                "✕",
                                fontSize = 10.sp,
                                color = SophisticatedAccent,
                                modifier = Modifier
                                    .clickable { onTabClose(tab.id) }
                                    .padding(2.dp)
                            )
                        }
                    }
                }
            }

            // "Add Tab" plus visual trigger
            IconButton(
                onClick = onAddTab,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(28.dp)
                    .background(SophisticatedPrimaryDark, shape = CircleShape)
            ) {
                Text("+", color = SophisticatedTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    @Composable
    fun BrowserNavBar(
        url: String,
        onUrlChange: (String) -> Unit,
        onGo: () -> Unit,
        canGoBack: Boolean,
        canGoForward: Boolean,
        onBack: () -> Unit,
        onForward: () -> Unit,
        onRefresh: () -> Unit,
        onHome: () -> Unit,
        isBookmarked: Boolean,
        onBookmarkToggle: () -> Unit,
        isIncognito: Boolean,
        onIncognitoToggle: () -> Unit,
        onAiSumClick: () -> Unit,
        onFindInPageClick: () -> Unit,
        onMediaClick: () -> Unit,
        onAppsClick: () -> Unit
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SophisticatedToolbarBg)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Interactive Navigation
                IconButton(onClick = onBack, enabled = canGoBack, modifier = Modifier.size(28.dp)) {
                    Text("←", color = if (canGoBack) SophisticatedPrimary else SophisticatedTextSecondary, fontSize = 16.sp)
                }
                IconButton(onClick = onForward, enabled = canGoForward, modifier = Modifier.size(28.dp)) {
                    Text("→", color = if (canGoForward) SophisticatedPrimary else SophisticatedTextSecondary, fontSize = 16.sp)
                }
                IconButton(onClick = onRefresh, modifier = Modifier.size(28.dp)) {
                    Text("↻", color = SophisticatedPrimary, fontSize = 16.sp)
                }
                IconButton(onClick = onHome, modifier = Modifier.size(28.dp)) {
                    Text("⌂", color = SophisticatedPrimary, fontSize = 16.sp)
                }

                // URL Input Field matching the mockup
                TextField(
                    value = url,
                    onValueChange = onUrlChange,
                    singleLine = true,
                    placeholder = { Text("Search or type URL", fontSize = 11.sp, color = SophisticatedTextHint) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = SophisticatedUrlBg,
                        unfocusedContainerColor = SophisticatedUrlBg,
                        focusedTextColor = SophisticatedTextPrimary,
                        unfocusedTextColor = SophisticatedTextPrimary,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                )

                // Go Action
                IconButton(
                    onClick = onGo,
                    modifier = Modifier
                        .size(32.dp)
                        .background(SophisticatedPrimary, shape = RoundedCornerShape(8.dp))
                ) {
                    Text("Go", color = SophisticatedTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Sub control tray for specific utility integrations (Bookmark, Incognito, AI, Playback)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Star toggles gold filled bookmark
                    Text(
                        text = if (isBookmarked) "★ Bookmarked" else "☆ Bookmark",
                        color = if (isBookmarked) BookmarkGold else SophisticatedTextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clickable { onBookmarkToggle() }
                            .padding(4.dp)
                    )

                    // Incognito text tracker
                    Text(
                        text = if (isIncognito) "🕶 Incognito On" else "🕶 Incognito Off",
                        color = if (isIncognito) SuccessGreen else SophisticatedTextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clickable { onIncognitoToggle() }
                            .padding(4.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Apps button
                    Text(
                        text = "📱 Apps",
                        color = SophisticatedPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { onAppsClick() }
                            .padding(4.dp)
                    )

                    // Media button
                    Text(
                        text = "🎵 Media",
                        color = SophisticatedPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { onMediaClick() }
                            .padding(4.dp)
                    )

                    // Find in page activator
                    Text(
                        text = "🔍 Find",
                        color = SophisticatedPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { onFindInPageClick() }
                            .padding(4.dp)
                    )

                    // AI Summarize triggers content reading
                    Text(
                        text = "⚡ Gemini AI Summary",
                        color = SuccessGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { onAiSumClick() }
                            .padding(4.dp)
                    )
                }
            }
        }
    }

    @Composable
    fun FindInPageControls(
        query: String,
        onQueryChange: (String) -> Unit,
        currentMatch: Int,
        totalMatches: Int,
        onNext: () -> Unit,
        onPrev: () -> Unit,
        onClose: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SophisticatedUrlBg)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text("Find in page...", fontSize = 11.sp, color = SophisticatedTextHint) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = SophisticatedBg,
                    unfocusedContainerColor = SophisticatedBg,
                    focusedTextColor = SophisticatedTextPrimary,
                    unfocusedTextColor = SophisticatedTextPrimary,
                ),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            )

            Text(
                text = if (totalMatches > 0) "$currentMatch / $totalMatches" else "0 / 0",
                fontSize = 11.sp,
                color = SophisticatedTextPrimary
            )

            IconButton(onClick = onPrev, modifier = Modifier.size(28.dp)) {
                Text("▲", color = SophisticatedPrimary, fontSize = 11.sp)
            }

            IconButton(onClick = onNext, modifier = Modifier.size(28.dp)) {
                Text("▼", color = SophisticatedPrimary, fontSize = 11.sp)
            }

            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Text("✕", color = SophisticatedAccent, fontSize = 11.sp)
            }
        }
    }

    @Composable
    fun MediaControllerPane(
        onPlay: () -> Unit,
        onPause: () -> Unit,
        onSkipForward: () -> Unit,
        onSkipBackward: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SophisticatedBg)
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onSkipBackward) {
                Text("⏪ -10s", color = SophisticatedPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onPlay) {
                Text("▶ PLAY", color = SuccessGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onPause) {
                Text("⏸ PAUSE", color = WarningGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onSkipForward) {
                Text("⏩ +10s", color = SophisticatedPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    private fun setupWebView(tab: BrowserTab, isIncognito: Boolean) {
        tab.webView?.apply {
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    // Inject AdBlocker
                    val adBlocked = adBlocker.shouldIntercept(request)
                    if (adBlocked != null) return adBlocked
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    url?.let { currentUrl ->
                        val domain = passwordManager.extractDomain(currentUrl)
                        // Trigger credential injection
                        passwordManager.autofill(view, currentUrl)

                        // Sync tab properties inside managers list
                        serviceScope.launch {
                            val title = view?.title ?: "Web Content"
                            tabManager.updateTab(tab.id, title = title, url = currentUrl)
                            
                            // Save inside database history & update tabs DB
                            if (!isIncognito) {
                                db.historyDao().insert(HistoryEntity(url = currentUrl, title = title))
                                db.tabDao().insert(
                                    com.example.database.TabEntity(
                                        id = tab.id,
                                        url = currentUrl,
                                        title = title,
                                        isIncognito = isIncognito
                                    )
                                )
                            }
                        }
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(view: WebView?, title: String?) {
                    super.onReceivedTitle(view, title)
                    title?.let {
                        tabManager.updateTab(tab.id, title = it, url = view?.url)
                    }
                }
                
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    tab.progress.value = newProgress
                }
            }

            // Set Download Listener to use DownloadHandler
            setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                downloadHandler.handleDownload(url, userAgent, contentDisposition, mimetype)
            }

            // Attach Gesture Controller for swipe and double tap
            GestureController(this@FloatingBrowserService, this)
        }
    }

    // Create a new browser tab with registered gesture listeners, download intercepts, and cookies
    private fun createNewTab(url: String = "https://www.google.com", isIncognito: Boolean = false) {
        val tab = tabManager.createNewTab(url, isIncognito) { webUrl, title ->
            // Save query into background history for completion support
            if (!isIncognito) {
                serviceScope.launch(Dispatchers.IO) {
                    db.historyDao().insert(HistoryEntity(url = webUrl, title = title))
                }
            }
        }

        setupWebView(tab, isIncognito)
        
        if (!isIncognito) {
            serviceScope.launch(Dispatchers.IO) {
                db.tabDao().insert(
                    com.example.database.TabEntity(
                        id = tab.id,
                        url = url,
                        title = "New Tab",
                        isIncognito = isIncognito
                    )
                )
            }
        }
    }

    // Trigger extracting page text using Javascript and sending to Gemini
    private fun triggerAiSummary(tab: BrowserTab?, onDone: (String) -> Unit) {
        if (tab?.webView == null) {
            onDone("Error: Active website not loaded yet.")
            return
        }

        val extractTextJs = """
            (function() {
                return document.body.innerText || document.body.textContent;
            })();
        """.trimIndent()

        tab.webView.evaluateJavascript(extractTextJs) { plainTextResult ->
            serviceScope.launch {
                val cleanedText = plainTextResult?.trim('"', '\'') ?: ""
                if (cleanedText.isEmpty() || cleanedText == "null") {
                    onDone("No text content found on this webpage to summarize.")
                } else {
                    val summary = aiSummarizer.summarize(cleanedText)
                    onDone(summary)
                }
            }
        }
    }

    // Real-time Raw coordinate translation for title bar drags
    private fun dragWindow(deltaX: Int, deltaY: Int) {
        currentX += deltaX
        currentY += deltaY
        layoutParams.x = currentX
        layoutParams.y = currentY
        floatingRootView?.let { rootView ->
            windowManager.updateViewLayout(rootView, layoutParams)
        }
    }

    // Dynamic resize handler from corner drag
    private fun resizeWindow(deltaX: Int, deltaY: Int) {
        currentWidth += deltaX
        currentHeight += deltaY

        // Min/Max window constraints adhering to Android display bounds
        if (currentWidth < 400) currentWidth = 400
        if (currentHeight < 500) currentHeight = 500
        if (currentWidth > 1600) currentWidth = 1600
        if (currentHeight > 2200) currentHeight = 2200

        layoutParams.width = currentWidth
        layoutParams.height = currentHeight

        floatingRootView?.let { rootView ->
            windowManager.updateViewLayout(rootView, layoutParams)
        }
    }

    private fun toggleMinimize(minimize: Boolean) {
        if (minimize) {
            // Smaller size when minimized representing only title/toolbar space
            layoutParams.width = 500
            layoutParams.height = 130
        } else {
            layoutParams.width = currentWidth
            layoutParams.height = currentHeight
        }
        floatingRootView?.let { rootView ->
            windowManager.updateViewLayout(rootView, layoutParams)
        }
    }

    private fun updateWindowAlpha(alpha: Float) {
        layoutParams.alpha = alpha.coerceIn(0.2f, 1.0f)
        floatingRootView?.let { rootView ->
            windowManager.updateViewLayout(rootView, layoutParams)
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        shakeDetector?.stop()
        tabManager.clearAll()
        floatingRootView?.let { view ->
            windowManager.removeView(view)
        }
        windowManagerHelper.destroy()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "FloatingBrowserServiceChannel"
        private const val NOTIFICATION_ID = 1001
        const val EXTRA_LAUNCH_MINI_APP = "extra_launch_mini_app"
    }
}
