package com.example.managers

import android.content.Context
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.FloatingWindow
import com.example.model.WindowType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

class MiniAppManager(private val context: Context, private val windowManagerHelper: WindowManagerHelper) {

    private val _activeWindows = MutableStateFlow<List<FloatingWindow>>(emptyList())
    val activeWindows: StateFlow<List<FloatingWindow>> = _activeWindows

    fun launchApp(type: WindowType, initialX: Int = 100, initialY: Int = 200, width: Int = 600, height: Int = 800) {
        val window = FloatingWindow(
            id = UUID.randomUUID().toString(),
            type = type,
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
                MaterialTheme {
                    FloatingWindowContainer(window)
                }
            }
        }

        windowManagerHelper.addWindow(window.id, composeView, width, height, initialX, initialY)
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
        var isMinimized by remember { window.isMinimized }
        
        // Update layout params whenever state changes
        LaunchedEffect(x, y, w, h) {
            windowManagerHelper.updateWindow(window.id, w, h, x, y)
        }

        if (isMinimized) {
            // Minimized Bubble
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color(0xFF2C2C2E))
                    .border(1.dp, Color(0xFF3A3A3C), RoundedCornerShape(30.dp))
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            x += dragAmount.x.toInt()
                            y += dragAmount.y.toInt()
                        }
                    }
                    .clickable { isMinimized = false },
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
                    },
                    fontSize = 24.sp
                )
            }
        } else {
            // Expanded Window
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(8.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1C1C1E))
                    .border(1.dp, Color(0xFF3A3A3C), RoundedCornerShape(16.dp))
            ) {
                // Title Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .background(Color(0xFF2C2C2E))
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                x += dragAmount.x.toInt()
                                y += dragAmount.y.toInt()
                            }
                        }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = window.type.name,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { isMinimized = true }, modifier = Modifier.size(32.dp)) {
                        Text("—", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { closeWindow(window.id) }, modifier = Modifier.size(32.dp)) {
                        Text("✕", color = Color(0xFFFF453A), fontWeight = FontWeight.Bold)
                    }
                }

                // Content Area
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (window.type) {
                        WindowType.CALCULATOR -> CalculatorApp()
                        WindowType.NOTES -> NotesApp()
                        WindowType.TRANSLATOR -> TranslatorApp()
                        WindowType.STOPWATCH -> StopwatchApp()
                        else -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Content for ${window.type.name}", color = Color.Gray)
                        }
                    }
                }
                
                // Resize Handle
                Box(
                    modifier = Modifier
                        .align(Alignment.End)
                        .size(24.dp)
                        .background(Color(0xFF2C2C2E), RoundedCornerShape(topStart = 8.dp))
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                w = (w + dragAmount.x.toInt()).coerceAtLeast(300)
                                h = (h + dragAmount.y.toInt()).coerceAtLeast(300)
                            }
                        }
                ) {
                    Text("↘", color = Color.Gray, modifier = Modifier.align(Alignment.Center), fontSize = 12.sp)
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
    fun NotesApp() {
        var text by remember { mutableStateOf("") }
        TextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxSize().padding(8.dp),
            placeholder = { Text("Write your notes here...") },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = Color(0xFF0A84FF)
            )
        )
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
}
