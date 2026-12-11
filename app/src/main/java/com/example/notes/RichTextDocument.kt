package com.example.notes

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

enum class RichStyle {
    BOLD,
    ITALIC,
    UNDERLINE,
    HIGHLIGHT,
    HEADING
}

data class RichSpan(
    val start: Int,
    val end: Int,
    val style: RichStyle
)

data class RichTextDocument(
    val text: String = "",
    val spans: List<RichSpan> = emptyList()
)

object RichTextSerializer {
    fun toJson(document: RichTextDocument): String {
        val root = JSONObject()
        root.put("text", document.text)
        val spansArray = JSONArray()
        document.spans.forEach { span ->
            if (span.start < span.end && span.start >= 0 && span.end <= document.text.length) {
                val obj = JSONObject()
                obj.put("start", span.start)
                obj.put("end", span.end)
                obj.put("style", span.style.name)
                spansArray.put(obj)
            }
        }
        root.put("spans", spansArray)
        return root.toString()
    }

    fun fromJson(json: String): RichTextDocument {
        if (json.isBlank()) return RichTextDocument()
        return try {
            val root = JSONObject(json)
            val text = root.optString("text", "")
            val spansArray = root.optJSONArray("spans") ?: JSONArray()
            val spans = mutableListOf<RichSpan>()
            for (i in 0 until spansArray.length()) {
                val obj = spansArray.optJSONObject(i) ?: continue
                val start = obj.optInt("start", -1)
                val end = obj.optInt("end", -1)
                val styleName = obj.optString("style", "")
                val style = runCatching { RichStyle.valueOf(styleName) }.getOrNull() ?: continue
                val clampedStart = start.coerceIn(0, text.length)
                val clampedEnd = end.coerceIn(0, text.length)
                if (clampedStart < clampedEnd) {
                    spans.add(RichSpan(clampedStart, clampedEnd, style))
                }
            }
            RichTextDocument(text = text, spans = RichTextEditorLogic.normalizeSpans(spans, text.length))
        } catch (_: Exception) {
            RichTextDocument(text = json)
        }
    }
}

object RichTextEditorLogic {

    fun normalizeSpans(spans: List<RichSpan>, maxLength: Int): List<RichSpan> {
        if (spans.isEmpty() || maxLength <= 0) return emptyList()
        val result = mutableListOf<RichSpan>()
        RichStyle.entries.forEach { style ->
            val sorted = spans
                .filter { it.style == style }
                .mapNotNull { span ->
                    val s = span.start.coerceIn(0, maxLength)
                    val e = span.end.coerceIn(0, maxLength)
                    if (s < e) RichSpan(s, e, style) else null
                }
                .sortedBy { it.start }

            var current: RichSpan? = null
            for (span in sorted) {
                current = if (current == null) {
                    span
                } else if (span.start <= current.end) {
                    current.copy(end = maxOf(current.end, span.end))
                } else {
                    result.add(current)
                    span
                }
            }
            if (current != null) result.add(current)
        }
        return result
    }

    fun applyTextEdit(
        oldText: String,
        newText: String,
        oldSpans: List<RichSpan>,
        activeStyles: Set<RichStyle>
    ): List<RichSpan> {
        if (oldText == newText) return oldSpans
        val minLen = minOf(oldText.length, newText.length)
        var prefixLen = 0
        while (prefixLen < minLen && oldText[prefixLen] == newText[prefixLen]) {
            prefixLen++
        }

        var suffixLen = 0
        val maxSuffix = minLen - prefixLen
        while (suffixLen < maxSuffix &&
            oldText[oldText.length - 1 - suffixLen] == newText[newText.length - 1 - suffixLen]
        ) {
            suffixLen++
        }

        val oldEditEnd = oldText.length - suffixLen
        val newEditEnd = newText.length - suffixLen
        val delta = newText.length - oldText.length

        val updated = mutableListOf<RichSpan>()
        for (span in oldSpans) {
            when {
                span.end <= prefixLen -> updated.add(span)
                span.start >= oldEditEnd -> {
                    val shiftedStart = (span.start + delta).coerceIn(0, newText.length)
                    val shiftedEnd = (span.end + delta).coerceIn(0, newText.length)
                    if (shiftedStart < shiftedEnd) {
                        updated.add(span.copy(start = shiftedStart, end = shiftedEnd))
                    }
                }
                else -> {
                    val newStart = if (span.start < prefixLen) span.start else prefixLen
                    val newEnd = if (span.end > oldEditEnd) {
                        (span.end + delta).coerceIn(0, newText.length)
                    } else {
                        // Edit occurred inside or cut off the tail of the span
                        if (newEditEnd > prefixLen && span.start < prefixLen && span.end > prefixLen) {
                            newEditEnd
                        } else {
                            prefixLen
                        }
                    }
                    if (newStart < newEnd) {
                        updated.add(span.copy(start = newStart, end = newEnd))
                    }
                }
            }
        }

        if (newEditEnd > prefixLen && activeStyles.isNotEmpty()) {
            activeStyles.forEach { style ->
                updated.add(RichSpan(prefixLen, newEditEnd, style))
            }
        }

        return normalizeSpans(updated, newText.length)
    }

    fun toggleStyleOnSelection(
        spans: List<RichSpan>,
        start: Int,
        end: Int,
        style: RichStyle,
        textLength: Int
    ): List<RichSpan> {
        val selStart = start.coerceIn(0, textLength)
        val selEnd = end.coerceIn(0, textLength)
        if (selStart >= selEnd) return spans

        val normalized = normalizeSpans(spans, textLength)
        val isCovered = normalized.any {
            it.style == style && it.start <= selStart && it.end >= selEnd
        }

        val next = mutableListOf<RichSpan>()
        for (span in normalized) {
            if (span.style != style) {
                next.add(span)
            } else if (!isCovered) {
                next.add(span)
            } else {
                // Remove [selStart, selEnd) from this span
                if (span.end <= selStart || span.start >= selEnd) {
                    next.add(span)
                } else {
                    if (span.start < selStart) {
                        next.add(span.copy(end = selStart))
                    }
                    if (span.end > selEnd) {
                        next.add(span.copy(start = selEnd))
                    }
                }
            }
        }

        if (!isCovered) {
            next.add(RichSpan(selStart, selEnd, style))
        }

        return normalizeSpans(next, textLength)
    }

    fun stylesAtSelection(spans: List<RichSpan>, start: Int, end: Int): Set<RichStyle> {
        val min = minOf(start, end)
        val max = maxOf(start, end)
        return if (min == max) {
            if (min == 0) emptySet()
            else spans.filter { it.start < min && it.end >= min }.map { it.style }.toSet()
        } else {
            RichStyle.entries.filter { style ->
                spans.any { it.style == style && it.start <= min && it.end >= max }
            }.toSet()
        }
    }

    fun toggleLinePrefix(text: String, cursorIndex: Int, prefix: String): Pair<String, Int> {
        val safeCursor = cursorIndex.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (safeCursor - 1).coerceAtLeast(0))
            .let { if (safeCursor == 0 || it == -1) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', safeCursor).let { if (it == -1) text.length else it }
        val line = text.substring(lineStart, lineEnd)

        return if (prefix == "☐ " && line.startsWith("☐ ")) {
            val newText = text.replaceRange(lineStart, lineStart + 2, "☑ ")
            newText to safeCursor
        } else if (prefix == "☐ " && line.startsWith("☑ ")) {
            val newText = text.replaceRange(lineStart, lineStart + 2, "")
            newText to (safeCursor - 2).coerceAtLeast(lineStart)
        } else if (line.startsWith(prefix)) {
            val newText = text.replaceRange(lineStart, lineStart + prefix.length, "")
            newText to (safeCursor - prefix.length).coerceAtLeast(lineStart)
        } else {
            val newText = text.substring(0, lineStart) + prefix + text.substring(lineStart)
            newText to (safeCursor + prefix.length)
        }
    }

    fun buildAnnotatedString(
        text: String,
        spans: List<RichSpan>,
        headingColor: Color,
        highlightColor: Color
    ): AnnotatedString {
        return buildAnnotatedString {
            append(text)
            spans.forEach { span ->
                val s = span.start.coerceIn(0, text.length)
                val e = span.end.coerceIn(0, text.length)
                if (s < e) {
                    val spanStyle = when (span.style) {
                        RichStyle.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                        RichStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                        RichStyle.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
                        RichStyle.HIGHLIGHT -> SpanStyle(background = highlightColor)
                        RichStyle.HEADING -> SpanStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = headingColor
                        )
                    }
                    addStyle(spanStyle, s, e)
                }
            }
        }
    }
}
