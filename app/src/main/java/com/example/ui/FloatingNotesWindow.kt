package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.database.NoteDao
import com.example.database.NoteEntity
import com.example.notes.RichSpan
import com.example.notes.RichStyle
import com.example.notes.RichTextDocument
import com.example.notes.RichTextEditorLogic
import com.example.notes.RichTextSerializer
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun FloatingNotesContent(
    noteDao: NoteDao,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val savedNotes by noteDao.getAllNotes().collectAsState(initial = emptyList())

    var activeNoteId by remember { mutableStateOf<String?>(null) }
    var noteTitle by remember { mutableStateOf("") }
    var editorValue by remember { mutableStateOf(TextFieldValue("")) }
    var spans by remember { mutableStateOf<List<RichSpan>>(emptyList()) }
    var activeStyles by remember { mutableStateOf<Set<RichStyle>>(emptySet()) }
    var saveState by remember { mutableStateOf("Saved") }
    var hasLoadedInitial by remember { mutableStateOf(false) }

    fun loadNoteIntoEditor(note: NoteEntity) {
        val doc = RichTextSerializer.fromJson(note.richContentJson)
        activeNoteId = note.id
        noteTitle = note.title
        editorValue = TextFieldValue(
            text = doc.text,
            selection = TextRange(doc.text.length)
        )
        spans = doc.spans
        activeStyles = emptySet()
        saveState = "Saved"
    }

    fun startNewNote() {
        val newId = UUID.randomUUID().toString()
        activeNoteId = newId
        noteTitle = ""
        editorValue = TextFieldValue("")
        spans = emptyList()
        activeStyles = emptySet()
        saveState = "New"
    }

    suspend fun persistCurrentNote(
        id: String,
        title: String,
        text: String,
        currentSpans: List<RichSpan>
    ) {
        if (title.isBlank() && text.isBlank()) return
        val resolvedTitle = title.trim().ifEmpty {
            text.lineSequence().firstOrNull { it.isNotBlank() }?.take(28)?.trim() ?: "Untitled Note"
        }
        val docJson = RichTextSerializer.toJson(RichTextDocument(text = text, spans = currentSpans))
        val preview = text.trim().replace("\n", " ").take(80)
        val entity = NoteEntity(
            id = id,
            title = resolvedTitle,
            richContentJson = docJson,
            plainPreview = preview,
            updatedAt = System.currentTimeMillis()
        )
        withContext(Dispatchers.IO) {
            noteDao.insert(entity)
        }
        saveState = "Saved"
    }

    // Load initial note once Room emits
    LaunchedEffect(savedNotes) {
        if (!hasLoadedInitial) {
            hasLoadedInitial = true
            val first = savedNotes.firstOrNull()
            if (first != null) {
                loadNoteIntoEditor(first)
            } else {
                startNewNote()
            }
        }
    }

    // Debounced auto-save on content or formatting changes
    LaunchedEffect(activeNoteId, noteTitle, editorValue.text, spans) {
        val id = activeNoteId ?: return@LaunchedEffect
        if (noteTitle.isBlank() && editorValue.text.isBlank()) {
            saveState = "Ready"
            return@LaunchedEffect
        }
        saveState = "Saving..."
        delay(350)
        persistCurrentNote(id, noteTitle, editorValue.text, spans)
    }

    val richVisualTransformation = remember(spans) {
        VisualTransformation { annotated ->
            TransformedText(
                text = RichTextEditorLogic.buildAnnotatedString(
                    text = annotated.text,
                    spans = spans,
                    headingColor = SophisticatedPrimary,
                    highlightColor = WarningGold.copy(alpha = 0.35f)
                ),
                offsetMapping = OffsetMapping.Identity
            )
        }
    }

    fun handleStyleToggle(style: RichStyle) {
        val selMin = minOf(editorValue.selection.start, editorValue.selection.end)
        val selMax = maxOf(editorValue.selection.start, editorValue.selection.end)
        if (selMin < selMax) {
            spans = RichTextEditorLogic.toggleStyleOnSelection(
                spans = spans,
                start = selMin,
                end = selMax,
                style = style,
                textLength = editorValue.text.length
            )
            activeStyles = RichTextEditorLogic.stylesAtSelection(spans, selMin, selMax)
        } else {
            activeStyles = if (activeStyles.contains(style)) {
                activeStyles - style
            } else {
                activeStyles + style
            }
        }
    }

    fun handleLinePrefix(prefix: String) {
        val oldText = editorValue.text
        val (newText, newCursor) = RichTextEditorLogic.toggleLinePrefix(
            text = oldText,
            cursorIndex = editorValue.selection.start,
            prefix = prefix
        )
        spans = RichTextEditorLogic.applyTextEdit(
            oldText = oldText,
            newText = newText,
            oldSpans = spans,
            activeStyles = emptySet()
        )
        editorValue = TextFieldValue(
            text = newText,
            selection = TextRange(newCursor.coerceIn(0, newText.length))
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SophisticatedBg)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Saved Notes Switcher Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(savedNotes, key = { it.id }) { note ->
                    val isSelected = note.id == activeNoteId
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) SophisticatedPrimary else SophisticatedToolbarBg)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) SophisticatedPrimary else SophisticatedBorder,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { loadNoteIntoEditor(note) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = note.title.ifBlank { "Untitled" },
                            color = SophisticatedTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 110.dp)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { startNewNote() },
                modifier = Modifier
                    .height(32.dp)
                    .testTag("notes_new_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SophisticatedPrimary)
            ) {
                Text("+ New", fontSize = 11.sp, color = SophisticatedPrimary, fontWeight = FontWeight.Bold)
            }
        }

        // 2. Title + Save/Delete Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SophisticatedToolbarBg)
                .border(1.dp, SophisticatedBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BasicTextField(
                value = noteTitle,
                onValueChange = { noteTitle = it },
                singleLine = true,
                textStyle = TextStyle(
                    color = SophisticatedTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                ),
                cursorBrush = SolidColor(SophisticatedPrimary),
                modifier = Modifier
                    .weight(1f)
                    .testTag("notes_title_input"),
                decorationBox = { innerTextField ->
                    if (noteTitle.isEmpty()) {
                        Text("Note title...", color = SophisticatedTextHint, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    innerTextField()
                }
            )

            Text(
                text = saveState,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = when (saveState) {
                    "Saved" -> SuccessGreen
                    "Saving..." -> WarningGold
                    else -> SophisticatedTextSecondary
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        val id = activeNoteId ?: return@clickable
                        coroutineScope.launch {
                            saveState = "Saving..."
                            persistCurrentNote(id, noteTitle, editorValue.text, spans)
                        }
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("notes_save_button")
            )

            IconButton(
                onClick = {
                    val id = activeNoteId ?: return@IconButton
                    coroutineScope.launch {
                        withContext(Dispatchers.IO) {
                            noteDao.deleteById(id)
                        }
                        val next = savedNotes.firstOrNull { it.id != id }
                        if (next != null) {
                            loadNoteIntoEditor(next)
                        } else {
                            startNewNote()
                        }
                    }
                },
                modifier = Modifier
                    .size(28.dp)
                    .testTag("notes_delete_button")
            ) {
                Text("🗑", fontSize = 13.sp, color = SophisticatedAccent)
            }
        }

        // 3. Rich Text Formatting Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SophisticatedToolbarBg)
                .border(1.dp, SophisticatedBorder, RoundedCornerShape(10.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FormatChip(
                label = "B",
                fontWeight = FontWeight.ExtraBold,
                isActive = activeStyles.contains(RichStyle.BOLD),
                tag = "notes_bold_button",
                onClick = { handleStyleToggle(RichStyle.BOLD) }
            )
            FormatChip(
                label = "I",
                fontStyle = FontStyle.Italic,
                isActive = activeStyles.contains(RichStyle.ITALIC),
                tag = "notes_italic_button",
                onClick = { handleStyleToggle(RichStyle.ITALIC) }
            )
            FormatChip(
                label = "U",
                textDecoration = TextDecoration.Underline,
                isActive = activeStyles.contains(RichStyle.UNDERLINE),
                tag = "notes_underline_button",
                onClick = { handleStyleToggle(RichStyle.UNDERLINE) }
            )
            FormatChip(
                label = "H1",
                fontWeight = FontWeight.Bold,
                isActive = activeStyles.contains(RichStyle.HEADING),
                tag = "notes_heading_button",
                onClick = { handleStyleToggle(RichStyle.HEADING) }
            )
            FormatChip(
                label = "🖍",
                isActive = activeStyles.contains(RichStyle.HIGHLIGHT),
                tag = "notes_highlight_button",
                onClick = { handleStyleToggle(RichStyle.HIGHLIGHT) }
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(SophisticatedBorder)
            )
            FormatChip(
                label = "• List",
                isActive = false,
                tag = "notes_bullet_button",
                onClick = { handleLinePrefix("• ") }
            )
            FormatChip(
                label = "☑ Task",
                isActive = false,
                tag = "notes_checklist_button",
                onClick = { handleLinePrefix("☐ ") }
            )
        }

        // 4. Rich Text Editor Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SophisticatedFloatingBg.copy(alpha = 0.7f))
                .border(1.dp, SophisticatedBorder, RoundedCornerShape(12.dp))
                .padding(12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            BasicTextField(
                value = editorValue,
                onValueChange = { newValue ->
                    val oldText = editorValue.text
                    val newText = newValue.text
                    if (oldText != newText) {
                        spans = RichTextEditorLogic.applyTextEdit(
                            oldText = oldText,
                            newText = newText,
                            oldSpans = spans,
                            activeStyles = activeStyles
                        )
                    } else if (editorValue.selection != newValue.selection) {
                        activeStyles = RichTextEditorLogic.stylesAtSelection(
                            spans = spans,
                            start = newValue.selection.start,
                            end = newValue.selection.end
                        )
                    }
                    editorValue = newValue
                },
                visualTransformation = richVisualTransformation,
                textStyle = TextStyle(
                    color = SophisticatedTextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                ),
                cursorBrush = SolidColor(SophisticatedPrimary),
                modifier = Modifier
                    .fillMaxSize()
                    .defaultMinSize(minHeight = 160.dp)
                    .testTag("notes_editor_input"),
                decorationBox = { innerTextField ->
                    if (editorValue.text.isEmpty()) {
                        Text(
                            text = "Start writing rich notes... Select text to apply Bold, Italic, Underline, Headings, or Highlights.",
                            color = SophisticatedTextHint,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                    innerTextField()
                }
            )
        }

        // 5. Footer stats
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val words = remember(editorValue.text) {
                editorValue.text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            }
            Text(
                text = "$words words • ${editorValue.text.length} chars",
                fontSize = 10.sp,
                color = SophisticatedTextSecondary
            )
            Text(
                text = "Local Room Storage • ${savedNotes.size} saved",
                fontSize = 10.sp,
                color = SophisticatedPrimary
            )
        }
    }
}

@Composable
private fun FormatChip(
    label: String,
    isActive: Boolean,
    tag: String,
    fontWeight: FontWeight = FontWeight.SemiBold,
    fontStyle: FontStyle = FontStyle.Normal,
    textDecoration: TextDecoration = TextDecoration.None,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (isActive) SophisticatedPrimary else SophisticatedBg)
            .border(
                width = 1.dp,
                color = if (isActive) SophisticatedPrimary else SophisticatedBorder,
                shape = RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            textDecoration = textDecoration,
            color = SophisticatedTextPrimary
        )
    }
}
