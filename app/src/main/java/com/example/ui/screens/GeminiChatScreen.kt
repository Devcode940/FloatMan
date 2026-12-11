package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.viewmodel.AiChatViewModel
import com.example.viewmodel.AiUiState
import com.example.viewmodel.ChatMessage

@Composable
fun GeminiChatScreen(viewModel: AiChatViewModel) {
    val messages by viewModel.messages.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    var inputPrompt by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Auto scroll to bottom when messages change
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SophisticatedBg)
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "🤖 Gemini AI Assistant",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = SophisticatedPrimary
                )
                Text(
                    text = "Powered by Firebase AI Logic (Gemini 4)",
                    fontSize = 11.sp,
                    color = SophisticatedTextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Quick Prompt Action Chips (Summarize, Explain Code, Define Term)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                ActionChip("💡 Summarize Article") {
                    viewModel.summarizeText("Summarize the key takeaways of modern mobile multitasking and overlay apps.")
                }
            }
            item {
                ActionChip("💻 Explain Code") {
                    viewModel.explainCode("fun <T> runWithFallback(block: suspend () -> T) = ... explain this Kotlin coroutine function.")
                }
            }
            item {
                ActionChip("📖 Define Term") {
                    viewModel.defineTerm("Android WindowManager and SYSTEM_ALERT_WINDOW permission.")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Chat Messages Area
        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SophisticatedToolbarBg),
            border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(SophisticatedBorder, SophisticatedBorder))),
            shape = RoundedCornerShape(16.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages) { msg ->
                        MessageBubble(msg)
                    }

                    if (uiState is AiUiState.Streaming) {
                        item {
                            MessageBubble(ChatMessage("gemini", (uiState as AiUiState.Streaming).partialText + " ▌"))
                        }
                    }
                }

                if (uiState is AiUiState.Loading) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = SophisticatedPrimary)
                    }
                }
            }
        }

        if (uiState is AiUiState.Error) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "⚠️ ${(uiState as AiUiState.Error).message}",
                color = SophisticatedAccent,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Input & Send Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputPrompt,
                onValueChange = { inputPrompt = it },
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                placeholder = { Text("Ask Gemini anything...", color = SophisticatedTextSecondary, fontSize = 13.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SophisticatedPrimary,
                    unfocusedBorderColor = SophisticatedBorder,
                    focusedTextColor = SophisticatedTextPrimary,
                    unfocusedTextColor = SophisticatedTextPrimary,
                    focusedContainerColor = SophisticatedToolbarBg,
                    unfocusedContainerColor = SophisticatedToolbarBg
                ),
                shape = RoundedCornerShape(14.dp),
                maxLines = 2
            )

            Button(
                onClick = {
                    if (inputPrompt.isNotBlank()) {
                        viewModel.sendMessage(inputPrompt)
                        inputPrompt = ""
                    }
                },
                modifier = Modifier.height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SophisticatedPrimary),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Send", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ActionChip(text: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .border(1.dp, SophisticatedPrimary.copy(alpha = 0.5f), RoundedCornerShape(20.dp)),
        color = SophisticatedToolbarBg
    ) {
        Text(
            text = text,
            color = SophisticatedTextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun MessageBubble(message: ChatMessage) {
    val isUser = message.sender == "user"
    val backgroundColor = if (isUser) SophisticatedPrimary.copy(alpha = 0.2f) else SophisticatedBg
    val borderColor = if (isUser) SophisticatedPrimary else SophisticatedBorder
    val alignment = if (isUser) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Card(
            modifier = Modifier.widthIn(max = 300.dp),
            colors = CardDefaults.cardColors(containerColor = backgroundColor),
            border = CardDefaults.outlinedCardBorder().copy(brush = Brush.verticalGradient(listOf(borderColor, borderColor))),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = if (isUser) "You" else "Gemini AI",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isUser) SophisticatedPrimary else BookmarkGold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = message.text,
                    fontSize = 13.sp,
                    color = SophisticatedTextPrimary,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
