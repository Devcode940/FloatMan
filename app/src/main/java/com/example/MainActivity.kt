package com.example

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.database.AppDatabase
import com.example.database.BookmarkEntity
import com.example.database.HistoryEntity
import com.example.database.PasswordEntity
import com.example.managers.PasswordManager
import com.example.helpers.configureAppCheck
import com.example.viewmodel.AiChatViewModel
import com.example.ui.screens.GeminiChatScreen
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = SophisticatedBg
                ) { innerPadding ->
                    MainScreen(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val db = remember { AppDatabase.getDatabase(context) }
    val aiChatViewModel = remember { AiChatViewModel() }

    // Navigation states: 0 = Service, 1 = History, 2 = Saved, 3 = Settings
    var selectedTab by remember { mutableStateOf(0) }

    var isServiceRunning by remember { mutableStateOf(false) }
    var hasOverlayPermission by remember { mutableStateOf(false) }

    // Load active service status
    LaunchedEffect(Unit) {
        hasOverlayPermission = Settings.canDrawOverlays(context)
        isServiceRunning = isServiceRunning(context, FloatingBrowserService::class.java)
    }

    // Permission launcher activity
    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPermission = Settings.canDrawOverlays(context)
        if (hasOverlayPermission) {
            Toast.makeText(context, "Permission granted! You can now start the browser.", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Overlay permission is mandatory for Floating Browser Pro.", Toast.LENGTH_LONG).show()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SophisticatedBg)
    ) {
        // App status bar mockup element conforming to the Sophisticated design spec
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "12:45",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = SophisticatedTextSecondary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("5G", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SophisticatedPrimary)
                Box(
                    modifier = Modifier
                        .size(16.dp, 10.dp)
                        .border(1.dp, SophisticatedTextSecondary.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(0.75f)
                            .background(SuccessGreen)
                    )
                }
            }
        }

        // App Header conforming to the design guidelines
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Browser Pro",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = SophisticatedPrimary,
                    fontFamily = FontFamily.SansSerif
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Floating Workspace Status:", fontSize = 11.sp, color = SophisticatedTextSecondary)
                    Text(
                        text = if (isServiceRunning) "Running" else "Stopped",
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (isServiceRunning) SuccessGreen else SophisticatedAccent
                    )
                }
            }

            // Launcher Quick-Settings visual button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(SophisticatedToolbarBg)
                    .clickable {
                        Toast
                            .makeText(context, "Floating Browser Engine initialized.", Toast.LENGTH_SHORT)
                            .show()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("⚙", color = SophisticatedTextPrimary, fontSize = 20.sp)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Main variable tab content switcher
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            when (selectedTab) {
                0 -> ServiceDashboardTab(
                    isServiceRunning = isServiceRunning,
                    hasPermission = hasOverlayPermission,
                    onRequestPermission = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        overlayPermissionLauncher.launch(intent)
                    },
                    onToggleService = {
                        if (!hasOverlayPermission) {
                            Toast.makeText(context, "Please grant overlay permissions first.", Toast.LENGTH_SHORT).show()
                            return@ServiceDashboardTab
                        }
                        if (isServiceRunning) {
                            context.stopService(Intent(context, FloatingBrowserService::class.java))
                            isServiceRunning = false
                        } else {
                            context.startService(Intent(context, FloatingBrowserService::class.java))
                            isServiceRunning = true
                        }
                    },
                    onLaunchNotes = {
                        if (!hasOverlayPermission) {
                            Toast.makeText(context, "Please grant overlay permissions first.", Toast.LENGTH_SHORT).show()
                            return@ServiceDashboardTab
                        }
                        val intent = Intent(context, FloatingBrowserService::class.java).apply {
                            putExtra(FloatingBrowserService.EXTRA_LAUNCH_MINI_APP, com.example.model.WindowType.NOTES.name)
                        }
                        context.startService(intent)
                        isServiceRunning = true
                    }
                )
                1 -> HistoryTab(db)
                2 -> SavedTab(db)
                3 -> ConfigurationSettingsTab()
                4 -> com.example.ui.screens.BrowserScreen(
                    url = "https://www.google.com",
                    onMove = { _, _ -> },
                    onResize = { },
                    onClose = { }
                )
                5 -> GeminiChatScreen(viewModel = aiChatViewModel)
            }
        }

        // Sophisticated Dark navigation tab bottom indicator
        Divider(color = SophisticatedBorder, thickness = 1.dp)

        BottomNavigationBar(
            selectedTab = selectedTab,
            onTabSelect = { selectedTab = it }
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
fun ServiceDashboardTab(
    isServiceRunning: Boolean,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onToggleService: () -> Unit,
    onLaunchNotes: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Stats boxes conforming to mockup HTML
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = SophisticatedToolbarBg.copy(alpha = 0.5f)),
                border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SophisticatedBorder, SophisticatedBorder)))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("MEMORY LIMIT", fontSize = 10.sp, color = SophisticatedTextSecondary, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("150 MB Max", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = SophisticatedPrimary)
                }
            }

            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = SophisticatedToolbarBg.copy(alpha = 0.5f)),
                border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SophisticatedBorder, SophisticatedBorder)))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("ACTIVE MODULES", fontSize = 10.sp, color = SophisticatedTextSecondary, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("AdBlock, AI, Capt", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = SophisticatedPrimary)
                }
            }
        }

        // Launcher panel Card style
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SophisticatedToolbarBg),
            shape = RoundedCornerShape(20.dp),
            border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SophisticatedBorder, SophisticatedBorder)))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Floating Window Controller",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = SophisticatedTextPrimary
                )

                Text(
                    text = "Floating Browser Pro displays an organic multi-tab overlay over other applications. Move, resize, search, block ads, and use Gemini Summaries on the fly.",
                    fontSize = 12.sp,
                    color = SophisticatedTextSecondary,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (!hasPermission) {
                    Button(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant System Overlay Permission", color = SophisticatedTextPrimary, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onToggleService,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isServiceRunning) SophisticatedAccent else SophisticatedPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isServiceRunning) "Stop Floating Overlay" else "Launch Floating Workspace",
                            color = SophisticatedTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onLaunchNotes,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, SophisticatedPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "📝 Open Floating Rich Notes",
                            color = SophisticatedPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val intent = Intent(context, FloatingBrowserService::class.java).apply {
                                putExtra(FloatingBrowserService.EXTRA_LAUNCH_MINI_APP, com.example.model.WindowType.AI_HUB.name)
                            }
                            context.startService(intent)
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, SophisticatedPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "🤖 Open AI Hub & Arena (10+ AIs)",
                            color = SophisticatedPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Quick tip info card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SophisticatedBg),
            border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SophisticatedBorder, SophisticatedBorder)))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("💡", fontSize = 24.sp)
                Column {
                    Text("Gestures Support", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = SophisticatedTextPrimary)
                    Text("Swipe left inside WebView to go forward, swipe right to go back, and double tap to toggle zoom.", fontSize = 11.sp, color = SophisticatedTextSecondary)
                }
            }
        }
    }
}

@Composable
fun HistoryTab(db: AppDatabase) {
    val historyList by db.historyDao().getRecentHistory(100).collectAsState(initial = emptyList())
    val coroutineScope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Logged History", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedPrimary)
            TextButton(
                onClick = {
                    coroutineScope.launch { db.historyDao().clearHistory() }
                }
            ) {
                Text("Clear All", color = SophisticatedAccent)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (historyList.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Your browsing history will appear here.", color = SophisticatedTextSecondary, fontSize = 12.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(historyList) { item ->
                    HistoryItemView(item) {
                        coroutineScope.launch { db.historyDao().delete(item) }
                    }
                }
            }
        }
    }
}

@Composable
fun SavedTab(db: AppDatabase) {
    val bookmarksList by db.bookmarkDao().getAllBookmarks().collectAsState(initial = emptyList())
    val credentialsList by db.passwordDao().getAllPasswords().collectAsState(initial = emptyList())
    val coroutineScope = rememberCoroutineScope()

    var showBookmarksTab by remember { mutableStateOf(true) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Bookmarks (${bookmarksList.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = if (showBookmarksTab) SophisticatedPrimary else SophisticatedTextSecondary,
                modifier = Modifier
                    .clickable { showBookmarksTab = true }
                    .padding(vertical = 4.dp)
            )

            Text(
                text = "Stored Credentials (${credentialsList.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = if (!showBookmarksTab) SophisticatedPrimary else SophisticatedTextSecondary,
                modifier = Modifier
                    .clickable { showBookmarksTab = false }
                    .padding(vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (showBookmarksTab) {
            if (bookmarksList.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No bookmarks added yet.", color = SophisticatedTextSecondary, fontSize = 12.sp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(bookmarksList) { bookmark ->
                        BookmarkItemView(bookmark) {
                            coroutineScope.launch { db.bookmarkDao().delete(bookmark) }
                        }
                    }
                }
            }
        } else {
            if (credentialsList.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No passwords stored locally.", color = SophisticatedTextSecondary, fontSize = 12.sp)
                }
            } else {
                val passwordManager = remember { PasswordManager(db.passwordDao(), coroutineScope) }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(credentialsList) { credential ->
                        CredentialItemView(
                            item = credential,
                            passwordManager = passwordManager
                        ) {
                            coroutineScope.launch(Dispatchers.IO) {
                                db.passwordDao().deleteByDomain(credential.domain)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConfigurationSettingsTab() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Browser Engine Configuration", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedPrimary)

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SophisticatedToolbarBg),
            border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SophisticatedBorder, SophisticatedBorder)))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Standard AdBlock Engine", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = SophisticatedTextPrimary)
                        Text("Filter out online banners & trackers", fontSize = 11.sp, color = SophisticatedTextSecondary)
                    }
                    Text("ACTIVE", color = SuccessGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Divider(color = SophisticatedBorder, thickness = 0.5.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Gemini Summary limits", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = SophisticatedTextPrimary)
                        Text("Limit text size to 5000 characters", fontSize = 11.sp, color = SophisticatedTextSecondary)
                    }
                    Text("ENABLED", color = SuccessGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Divider(color = SophisticatedBorder, thickness = 0.5.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Shake interaction threshold", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = SophisticatedTextPrimary)
                        Text("Requires 15m/s² accelerometer force", fontSize = 11.sp, color = SophisticatedTextSecondary)
                    }
                    Text("15 m/s²", color = SophisticatedPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun HistoryItemView(item: HistoryEntity, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SophisticatedToolbarBg.copy(alpha = 0.5f)),
        border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SophisticatedBorder, SophisticatedBorder)))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SophisticatedTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = item.url, fontSize = 11.sp, color = SophisticatedTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onDelete) {
                Text("✕", color = SophisticatedAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun BookmarkItemView(item: BookmarkEntity, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SophisticatedToolbarBg.copy(alpha = 0.5f)),
        border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SophisticatedBorder, SophisticatedBorder)))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = BookmarkGold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = item.url, fontSize = 11.sp, color = SophisticatedTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onDelete) {
                Text("✕", color = SophisticatedAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun CredentialItemView(
    item: PasswordEntity,
    passwordManager: PasswordManager,
    onDelete: () -> Unit
) {
    val decryptedUsername by produceState(initialValue = "Decrypting...", key1 = item.domain, key2 = item.encryptedUsername, key3 = item.usernameIv) {
        value = withContext(Dispatchers.IO) {
            passwordManager.decryptUsername(item) ?: "Encrypted User"
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SophisticatedToolbarBg.copy(alpha = 0.5f)),
        border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SophisticatedBorder, SophisticatedBorder)))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Domain: ${item.domain}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SophisticatedPrimary, maxLines = 1)
                Text(text = "User: $decryptedUsername", fontSize = 11.sp, color = SophisticatedTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = "🔒 Keystore AES-256 Encrypted", fontSize = 10.sp, color = SuccessGreen)
            }
            IconButton(onClick = onDelete) {
                Text("✕", color = SophisticatedAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun BottomNavigationBar(
    selectedTab: Int,
    onTabSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(SophisticatedToolbarBg)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BottomNavItem(
            label = "Service",
            icon = "📱",
            isSelected = selectedTab == 0,
            onClick = { onTabSelect(0) }
        )
        BottomNavItem(
            label = "History",
            icon = "⏳",
            isSelected = selectedTab == 1,
            onClick = { onTabSelect(1) }
        )
        BottomNavItem(
            label = "Saved",
            icon = "💾",
            isSelected = selectedTab == 2,
            onClick = { onTabSelect(2) }
        )
        BottomNavItem(
            label = "Settings",
            icon = "⚙",
            isSelected = selectedTab == 3,
            onClick = { onTabSelect(3) }
        )
        BottomNavItem(
            label = "Browser",
            icon = "🌐",
            isSelected = selectedTab == 4,
            onClick = { onTabSelect(4) }
        )
        BottomNavItem(
            label = "Gemini",
            icon = "🤖",
            isSelected = selectedTab == 5,
            onClick = { onTabSelect(5) }
        )
    }
}

@Composable
fun BottomNavItem(
    label: String,
    icon: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable { onClick() }
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = icon, fontSize = 18.sp, color = if (isSelected) SophisticatedPrimary else SophisticatedTextSecondary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, fontSize = 9.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, color = if (isSelected) SophisticatedPrimary else SophisticatedTextSecondary)
    }
}

private fun isServiceRunning(context: Context, serviceClass: Class<*>): Boolean {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    @Suppress("DEPRECATION")
    for (service in manager.getRunningServices(Integer.MAX_VALUE)) {
        if (serviceClass.name == service.service.className) {
            return true
        }
    }
    return false
}
