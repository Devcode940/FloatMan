package com.example.managers

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.database.NoteDao
import com.example.model.FloatingWindow
import com.example.model.WindowType
import com.example.ui.FloatingNotesContent
import com.example.ui.theme.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

class MiniAppManager(
    private val context: Context,
    private val windowManagerHelper: WindowManagerHelper,
    private val noteDao: NoteDao
) {

    private val _activeWindows = MutableStateFlow<List<FloatingWindow>>(emptyList())
    val activeWindows: StateFlow<List<FloatingWindow>> = _activeWindows

    fun launchApp(
        type: WindowType,
        initialX: Int = 80,
        initialY: Int = 180,
        width: Int = if (type == WindowType.NOTES) 860 else 650,
        height: Int = if (type == WindowType.NOTES) 1040 else 840
    ) {
        val window = FloatingWindow(
            id = UUID.randomUUID().toString(),
            type = type
        )
        window.width.value = width
        window.height.value = height
        window.x.value = initialX
        window.y.value = initialY

        val currentList = _activeWindows.value.toMutableList()
        currentList.add(window)
        _activeWindows.value = currentList

        val composeView = ComposeView(context).apply {
            setContent {
                MyApplicationTheme {
                    FloatingWindowContainer(window)
                }
            }
        }

        windowManagerHelper.addWindow(
            id = window.id,
            composeView = composeView,
            initialWidth = width,
            initialHeight = height,
            initialX = initialX,
            initialY = initialY,
            initialAlpha = window.opacity.value,
            focusable = true
        )
    }

    fun closeWindow(id: String) {
        windowManagerHelper.removeWindow(id)
        val currentList = _activeWindows.value.toMutableList()
        currentList.removeAll { it.id == id }
        _activeWindows.value = currentList
    }

    @Composable
    fun FloatingWindowContainer(window: FloatingWindow) {
        var x by remember { window.x }
        var y by remember { window.y }
        var w by remember { window.width }
        var h by remember { window.height }
        var opacity by remember { window.opacity }
        var isMinimized by remember { window.isMinimized }

        // Sync window dimensions, position, focusability, and hardware alpha
        LaunchedEffect(x, y, w, h, opacity, isMinimized) {
            val targetWidth = if (isMinimized) 180 else w
            val targetHeight = if (isMinimized) 180 else h
            windowManagerHelper.updateWindow(
                id = window.id,
                width = targetWidth,
                height = targetHeight,
                x = x,
                y = y,
                alpha = opacity,
                focusable = !isMinimized
            )
        }

        if (isMinimized) {
            // Minimized Floating Bubble
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .alpha(opacity)
                    .clip(RoundedCornerShape(30.dp))
                    .background(SophisticatedToolbarBg)
                    .border(1.5.dp, SophisticatedPrimary, RoundedCornerShape(30.dp))
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            x += dragAmount.x.toInt()
                            y += dragAmount.y.toInt()
                        }
                    }
                    .clickable { isMinimized = false }
                    .testTag("miniapp_restore_bubble"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (window.type) {
                        WindowType.BROWSER -> "🌐"
                        WindowType.CALCULATOR -> "🧮"
                        WindowType.NOTES -> "📝"
                        WindowType.LAUNCHER -> "🚀"
                        WindowType.TRANSLATOR -> "🌐"
                        WindowType.STOPWATCH -> "⏱️"
                        WindowType.SEARCH_BAR -> "🔍"
                        WindowType.MEDIA_PLAYER -> "🎵"
                        WindowType.AI_HUB -> "🤖"
                    },
                    fontSize = 24.sp
                )
            }
        } else {
            // Expanded Floating Window
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(opacity)
                    .shadow(10.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(SophisticatedFloatingBg)
                    .border(1.dp, SophisticatedBorder, RoundedCornerShape(16.dp))
            ) {
                // Header / Title Bar with Drag, Transparency Slider, Minimize, and Close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(SophisticatedToolbarBg)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                x += dragAmount.x.toInt()
                                y += dragAmount.y.toInt()
                            }
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = when (window.type) {
                            WindowType.NOTES -> "📝 Notes"
                            WindowType.CALCULATOR -> "🧮 Calc"
                            WindowType.TRANSLATOR -> "🌐 Translate"
                            WindowType.STOPWATCH -> "⏱️ Timer"
                            WindowType.AI_HUB -> "🤖 AI Hub"
                            WindowType.SEARCH_BAR -> "🔍 Search"
                            WindowType.MEDIA_PLAYER -> "🎵 Media"
                            WindowType.BROWSER -> "🌐 Browser"
                            WindowType.LAUNCHER -> "🚀 Launcher"
                        },
                        color = SophisticatedTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    // Window Snapping Buttons (Snap Left, Snap Right, Maximize)
                    IconButton(
                        onClick = {
                            x = 20
                            y = 100
                            w = 500
                            h = 1100
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Text("◰", color = SophisticatedPrimary, fontSize = 13.sp)
                    }
                    IconButton(
                        onClick = {
                            x = 540
                            y = 100
                            w = 500
                            h = 1100
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Text("◱", color = SophisticatedPrimary, fontSize = 13.sp)
                    }

                    // Transparency adjustment slider in header
                    Text(
                        text = "💧${(opacity * 100).toInt()}%",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SophisticatedTextSecondary
                    )
                    Slider(
                        value = opacity,
                        onValueChange = { opacity = it },
                        valueRange = 0.25f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = SophisticatedPrimary,
                            activeTrackColor = SophisticatedPrimary,
                            inactiveTrackColor = SophisticatedBorder
                        ),
                        modifier = Modifier
                            .width(72.dp)
                            .height(24.dp)
                            .testTag("miniapp_opacity_slider")
                    )

                    IconButton(
                        onClick = { isMinimized = true },
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("miniapp_minimize_button")
                    ) {
                        Text("—", color = SophisticatedPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    IconButton(
                        onClick = { closeWindow(window.id) },
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("miniapp_close_button")
                    ) {
                        Text("✕", color = SophisticatedAccent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }

                HorizontalDivider(color = SophisticatedBorder, thickness = 1.dp)

                // Content Area
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (window.type) {
                        WindowType.CALCULATOR -> CalculatorApp()
                        WindowType.NOTES -> FloatingNotesContent(noteDao = noteDao)
                        WindowType.TRANSLATOR -> TranslatorApp()
                        WindowType.STOPWATCH -> StopwatchApp()
                        WindowType.SEARCH_BAR -> SearchBarApp(context)
                        WindowType.MEDIA_PLAYER -> MediaPlayerApp()
                        WindowType.AI_HUB -> AiHubApp(context)
                        else -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Content for ${window.type.name}", color = SophisticatedTextSecondary)
                        }
                    }
                }

                // Bottom Resize Handle Row
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .background(SophisticatedToolbarBg),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp, 22.dp)
                            .background(SophisticatedPrimary.copy(alpha = 0.35f), RoundedCornerShape(topStart = 8.dp))
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    w = (w + dragAmount.x.toInt()).coerceAtLeast(360)
                                    h = (h + dragAmount.y.toInt()).coerceAtLeast(360)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("↘", color = SophisticatedTextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    @Composable
    fun CalculatorApp() {
        var text by remember { mutableStateOf("0") }
        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Bottom) {
            Text(text, fontSize = 48.sp, color = Color.White, modifier = Modifier.align(Alignment.End).padding(bottom = 16.dp))
            val buttons = listOf(
                listOf("7", "8", "9", "/"),
                listOf("4", "5", "6", "*"),
                listOf("1", "2", "3", "-"),
                listOf("C", "0", "=", "+")
            )
            buttons.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { btn ->
                        Button(
                            onClick = {
                                if (btn == "C") text = "0"
                                else if (btn == "=") text = "Ready!"
                                else text = if (text == "0") btn else text + btn
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A3A3C))
                        ) {
                            Text(btn, fontSize = 24.sp, color = Color.White)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    @Composable
    fun TranslatorApp() {
        var sourceText by remember { mutableStateOf("") }
        var translatedText by remember { mutableStateOf("") }

        Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            TextField(
                value = sourceText,
                onValueChange = { sourceText = it },
                modifier = Modifier.fillMaxWidth().weight(1f),
                placeholder = { Text("Enter text to translate...") },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF2C2C2E),
                    unfocusedContainerColor = Color(0xFF2C2C2E),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )
            Button(
                onClick = { translatedText = "Translated: $sourceText" },
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF))
            ) {
                Text("Translate", color = Color.White)
            }
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).background(Color(0xFF2C2C2E)).padding(16.dp)
            ) {
                Text(if (translatedText.isEmpty()) "Translation will appear here" else translatedText, color = Color.LightGray)
            }
        }
    }

    @Composable
    fun StopwatchApp() {
        var time by remember { mutableStateOf(0) }
        var isRunning by remember { mutableStateOf(false) }

        LaunchedEffect(isRunning) {
            while (isRunning) {
                kotlinx.coroutines.delay(1000)
                time++
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val minutes = time / 60
            val seconds = time % 60
            Text(
                text = String.format("%02d:%02d", minutes, seconds),
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(
                    onClick = { isRunning = !isRunning },
                    colors = ButtonDefaults.buttonColors(containerColor = if (isRunning) Color(0xFFFF453A) else Color(0xFF32D74B))
                ) {
                    Text(if (isRunning) "Stop" else "Start", color = Color.White)
                }
                Button(
                    onClick = { time = 0; isRunning = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A3A3C))
                ) {
                    Text("Reset", color = Color.White)
                }
            }
        }
    }

    @Composable
    fun SearchBarApp(context: Context) {
        var query by remember { mutableStateOf("") }
        var result by remember { mutableStateOf("") }

        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Global Quick Search", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedPrimary)
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    result = if (it.isNotBlank()) "Search results or instant answer for: $it" else ""
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search web or compute expression...") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SophisticatedPrimary,
                    unfocusedBorderColor = SophisticatedBorder,
                    focusedTextColor = SophisticatedTextPrimary,
                    unfocusedTextColor = SophisticatedTextPrimary
                )
            )
            if (result.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SophisticatedToolbarBg)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(result, color = SophisticatedTextPrimary, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    @Composable
    fun MediaPlayerApp() {
        var isPlaying by remember { mutableStateOf(false) }
        var volume by remember { mutableStateOf(0.7f) }

        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("🎵 Floating Media Controller", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedPrimary)
            Spacer(modifier = Modifier.height(16.dp))
            Text(if (isPlaying) "Playing: Ambient Focus Track" else "Paused", color = SophisticatedTextSecondary, fontSize = 13.sp)
            Spacer(modifier = Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { isPlaying = !isPlaying }, colors = ButtonDefaults.buttonColors(containerColor = SophisticatedPrimary)) {
                    Text(if (isPlaying) "Pause" else "Play", color = Color.White)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text("Volume: ${(volume * 100).toInt()}%", fontSize = 12.sp, color = SophisticatedTextSecondary)
            Slider(
                value = volume,
                onValueChange = { volume = it },
                colors = SliderDefaults.colors(thumbColor = SophisticatedPrimary, activeTrackColor = SophisticatedPrimary)
            )
        }
    }

    @Composable
    fun AiHubApp(context: Context) {
        val aiShortcuts = listOf(
            Pair("🏆 LMSYS Chatbot Arena", "https://chat.lmsys.org"),
            Pair("🧠 OpenAI ChatGPT", "https://chatgpt.com"),
            Pair("🤖 Anthropic Claude", "https://claude.ai"),
            Pair("✨ Google Gemini", "https://gemini.google.com"),
            Pair("🔍 Perplexity AI", "https://www.perplexity.ai"),
            Pair("🚀 DeepSeek Chat", "https://chat.deepseek.com"),
            Pair("🌪️ Mistral Le Chat", "https://chat.mistral.ai"),
            Pair("⚡ xAI Grok", "https://x.com/i/grok"),
            Pair("💻 Microsoft Copilot", "https://copilot.microsoft.com"),
            Pair("🤗 HuggingChat", "https://huggingface.co/chat")
        )

        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("🤖 AI Hub & Arena Shortcuts", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedPrimary)
            Text("Tap any AI platform to open in floating window or browser:", fontSize = 11.sp, color = SophisticatedTextSecondary)
            Spacer(modifier = Modifier.height(4.dp))

            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(aiShortcuts.size) { index ->
                    val (name, url) = aiShortcuts[index]
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                context.startActivity(intent)
                            },
                        colors = CardDefaults.cardColors(containerColor = SophisticatedToolbarBg)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = SophisticatedTextPrimary)
                                Text(url, fontSize = 10.sp, color = SophisticatedTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("➔", color = SophisticatedPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
