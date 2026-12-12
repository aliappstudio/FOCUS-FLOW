package com.example.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.model.ColorTag
import com.example.data.model.FocusNote
import com.example.data.model.FocusReminder
import com.example.data.model.FocusTask
import com.example.data.model.ReminderSourceType
import com.example.ui.components.FocusCard
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.TagPill
import com.example.ui.components.containerColor
import com.example.ui.theme.FocusPurple
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesAndRemindersScreen(
    notes: List<FocusNote>,
    reminders: List<FocusReminder>,
    tasks: List<FocusTask>,
    onBack: () -> Unit,
    onSaveNote: (FocusNote) -> Unit,
    onDeleteNote: (String) -> Unit,
    onSaveReminder: (FocusReminder) -> Unit,
    onToggleReminder: (FocusReminder) -> Unit,
    onDeleteReminder: (String) -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Notes, 1 = Reminders
    var searchQuery by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<FocusNote?>(null) }
    var showNoteSheet by remember { mutableStateOf(false) }
    var showReminderSheet by remember { mutableStateOf(false) }

    val filteredNotes = remember(notes, searchQuery, showArchived) {
        notes.filter { note ->
            note.archived == showArchived && (
                searchQuery.isBlank() ||
                    note.title.contains(searchQuery, ignoreCase = true) ||
                    note.content.contains(searchQuery, ignoreCase = true) ||
                    note.category.contains(searchQuery, ignoreCase = true) ||
                    note.tags.any { it.contains(searchQuery, ignoreCase = true) }
                )
        }.sortedByDescending { it.pinned }
    }

    val sortedReminders = remember(reminders) {
        reminders.sortedWith(compareBy<FocusReminder> { it.completed }.thenBy { it.triggerAtEpochMillis })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notes & Reminders") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (activeTab == 0) {
                        editingNote = null
                        showNoteSheet = true
                    } else {
                        showReminderSheet = true
                    }
                },
                containerColor = FocusPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_note_or_reminder_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = if (activeTab == 0) "New Note" else "New Reminder")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        label = { Text("Notes (${notes.count { !it.archived }})") }
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        label = { Text("Reminders (${reminders.count { !it.completed }})") }
                    )
                }
            }

            if (activeTab == 0) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search notes, categories, tags...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showArchived) "Archived Notes" else "Active Notes",
                            style = MaterialTheme.typography.titleSmall
                        )
                        TextButton(onClick = { showArchived = !showArchived }) {
                            Text(if (showArchived) "Show Active" else "Show Archived")
                        }
                    }
                }

                if (filteredNotes.isEmpty()) {
                    item {
                        FriendlyEmptyState(
                            icon = Icons.Rounded.Description,
                            title = if (showArchived) "No archived notes" else "No notes yet",
                            subtitle = "Tap + to jot down ideas, rich-text checklists, or notes linked to tasks."
                        )
                    }
                } else {
                    items(filteredNotes, key = { it.id }) { note ->
                        val linkedTask = tasks.firstOrNull { it.id == note.linkedTaskId }
                        FocusCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = note.safeColorTag().containerColor().copy(alpha = 0.4f),
                            onClick = {
                                editingNote = note
                                showNoteSheet = true
                            }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(note.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    Row {
                                        IconButton(onClick = { onSaveNote(note.copy(pinned = !note.pinned)) }) {
                                            Icon(
                                                Icons.Rounded.PushPin,
                                                contentDescription = "Pin note",
                                                tint = if (note.pinned) FocusPurple else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onSaveNote(note.copy(archived = !note.archived)) }) {
                                            Icon(
                                                if (note.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                                contentDescription = "Archive note"
                                            )
                                        }
                                    }
                                }
                                RichNotePreviewText(note.content)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TagPill(note.category)
                                    if (linkedTask != null) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(14.dp), tint = FocusPurple)
                                            Spacer(Modifier.width(4.dp))
                                            Text(linkedTask.title, style = MaterialTheme.typography.labelSmall, color = FocusPurple)
                                        }
                                    }
                                    note.tags.forEach { TagPill("#$it") }
                                }
                            }
                        }
                    }
                }
            } else {
                if (sortedReminders.isEmpty()) {
                    item {
                        FriendlyEmptyState(
                            icon = Icons.Rounded.Notifications,
                            title = "No reminders scheduled",
                            subtitle = "Create a reminder with date and time to get alerted on schedule."
                        )
                    }
                } else {
                    items(sortedReminders, key = { it.id }) { rem ->
                        val timeText = Instant.ofEpochMilli(rem.triggerAtEpochMillis)
                            .atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))
                        FocusCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = rem.completed, onCheckedChange = { onToggleReminder(rem) })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rem.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        textDecoration = if (rem.completed) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    Text(
                                        text = "$timeText • ${rem.safeSourceType().label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (rem.note.isNotBlank()) {
                                        Text(rem.note, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                IconButton(onClick = { onDeleteReminder(rem.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete reminder")
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showNoteSheet) {
        NoteEditorSheet(
            initialNote = editingNote,
            tasks = tasks,
            onDismiss = { showNoteSheet = false },
            onSave = { note ->
                onSaveNote(note)
                showNoteSheet = false
            },
            onDelete = if (editingNote != null) {
                {
                    onDeleteNote(editingNote!!.id)
                    showNoteSheet = false
                }
            } else null
        )
    }

    if (showReminderSheet) {
        ReminderCreatorSheet(
            onDismiss = { showReminderSheet = false },
            onSave = { rem ->
                onSaveReminder(rem)
                showReminderSheet = false
            }
        )
    }
}

@Composable
private fun RichNotePreviewText(raw: String) {
    val annotated = remember(raw) {
        buildAnnotatedString {
            raw.lines().take(6).forEachIndexed { idx, line ->
                if (idx > 0) append("\n")
                when {
                    line.startsWith("# ") -> {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(line.removePrefix("# "))
                        }
                    }
                    line.startsWith("- [x] ") -> {
                        append("☑ ")
                        withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                            append(line.removePrefix("- [x] "))
                        }
                    }
                    line.startsWith("- [ ] ") -> {
                        append("☐ ${line.removePrefix("- [ ] ")}")
                    }
                    line.startsWith("- ") -> {
                        append("• ${line.removePrefix("- ")}")
                    }
                    else -> {
                        // Simple **bold** and *italic* span parsing
                        var i = 0
                        while (i < line.length) {
                            if (line.startsWith("**", i)) {
                                val end = line.indexOf("**", i + 2)
                                if (end != -1) {
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append(line.substring(i + 2, end))
                                    }
                                    i = end + 2
                                    continue
                                }
                            }
                            if (line.startsWith("*", i) && !line.startsWith("**", i)) {
                                val end = line.indexOf("*", i + 1)
                                if (end != -1) {
                                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                                        append(line.substring(i + 1, end))
                                    }
                                    i = end + 1
                                    continue
                                }
                            }
                            append(line[i])
                            i++
                        }
                    }
                }
            }
        }
    }
    Text(text = annotated, style = MaterialTheme.typography.bodyMedium, maxLines = 6)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NoteEditorSheet(
    initialNote: FocusNote?,
    tasks: List<FocusTask>,
    onDismiss: () -> Unit,
    onSave: (FocusNote) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(initialNote?.title ?: "") }
    var content by remember { mutableStateOf(initialNote?.content ?: "") }
    var category by remember { mutableStateOf(initialNote?.category ?: "Ideas") }
    var tagsText by remember { mutableStateOf(initialNote?.tags?.joinToString(", ") ?: "") }
    var colorTag by remember { mutableStateOf(initialNote?.safeColorTag() ?: ColorTag.PURPLE) }
    var pinned by remember { mutableStateOf(initialNote?.pinned ?: false) }
    var linkedTaskId by remember { mutableStateOf(initialNote?.linkedTaskId) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (initialNote == null) "New Note" else "Edit Note", style = MaterialTheme.typography.headlineSmall)
                Row {
                    IconButton(onClick = { pinned = !pinned }) {
                        Icon(Icons.Rounded.PushPin, contentDescription = "Pin", tint = if (pinned) FocusPurple else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Note title *") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("note_title_input")
            )

            // Rich-Text Formatting Toolbar
            Text("Formatting Toolbar", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    OutlinedButton(onClick = { content += "\n# Heading" }) { Text("H1") }
                }
                item {
                    OutlinedButton(onClick = { content += "**bold**" }) { Text("Bold") }
                }
                item {
                    OutlinedButton(onClick = { content += "*italic*" }) { Text("Italic") }
                }
                item {
                    OutlinedButton(onClick = { content += "\n- Bullet item" }) { Text("• List") }
                }
                item {
                    OutlinedButton(onClick = { content += "\n- [ ] Checklist item" }) { Text("☑ Check") }
                }
            }

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Write note (supports **bold**, *italic*, # headings, - [ ] checklists)") },
                minLines = 5,
                maxLines = 10,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("note_content_input")
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Ideas", "Work", "Journal", "Meeting", "Guide").forEach { cat ->
                    FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                }
            }

            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("Tags (comma-separated)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ColorTag.entries) { c ->
                    FilterChip(selected = colorTag == c, onClick = { colorTag = c }, label = { Text(c.label) })
                }
            }

            if (tasks.isNotEmpty()) {
                Text("Link to Task (Optional)", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = linkedTaskId == null, onClick = { linkedTaskId = null }, label = { Text("None") })
                    }
                    items(tasks.take(8)) { t ->
                        FilterChip(
                            selected = linkedTaskId == t.id,
                            onClick = { linkedTaskId = t.id },
                            label = { Text(t.title.take(22)) }
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(10)
                    onSave(
                        (initialNote ?: FocusNote()).copy(
                            title = title.trim(),
                            content = content,
                            category = category,
                            tags = tags,
                            pinned = pinned,
                            linkedTaskId = linkedTaskId,
                            colorTag = colorTag.name
                        )
                    )
                },
                enabled = title.trim().isNotEmpty(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_note_button")
            ) {
                Text("Save Note")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderCreatorSheet(
    onDismiss: () -> Unit,
    onSave: (FocusReminder) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var offsetMinutes by remember { mutableLongStateOf(30L) }
    var sourceType by remember { mutableStateOf(ReminderSourceType.CUSTOM) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("New Reminder", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Reminder title *") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Optional note") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Text("Remind me in:", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    listOf(
                        15L to "15 min",
                        30L to "30 min",
                        60L to "1 hour",
                        180L to "3 hours",
                        24L * 60L to "Tomorrow"
                    )
                ) { (mins, label) ->
                    FilterChip(
                        selected = offsetMinutes == mins,
                        onClick = { offsetMinutes = mins },
                        label = { Text(label) }
                    )
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReminderSourceType.entries) { src ->
                    FilterChip(
                        selected = sourceType == src,
                        onClick = { sourceType = src },
                        label = { Text(src.label) }
                    )
                }
            }
            Button(
                onClick = {
                    onSave(
                        FocusReminder(
                            title = title.trim(),
                            note = note.trim(),
                            triggerAtEpochMillis = System.currentTimeMillis() + offsetMinutes * 60_000L,
                            sourceType = sourceType.name
                        )
                    )
                },
                enabled = title.trim().isNotEmpty(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Schedule Reminder")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
