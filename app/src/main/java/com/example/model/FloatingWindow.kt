package com.example.model

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

enum class WindowType {
    LAUNCHER,
    BROWSER,
    CALCULATOR,
    NOTES,
    TRANSLATOR,
    STOPWATCH,
    SEARCH_BAR,
    MEDIA_PLAYER,
    AI_HUB
}

data class FloatingWindow(
    val id: String,
    val type: WindowType,
    val x: MutableState<Int> = mutableStateOf(50),
    val y: MutableState<Int> = mutableStateOf(150),
    val width: MutableState<Int> = mutableStateOf(800),
    val height: MutableState<Int> = mutableStateOf(1000),
    val opacity: MutableState<Float> = mutableStateOf(0.95f),
    val isMinimized: MutableState<Boolean> = mutableStateOf(false),
    val isMaximized: MutableState<Boolean> = mutableStateOf(false)
)
