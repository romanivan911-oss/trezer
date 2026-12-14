package app.aegis.vault

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun EditorScreen(coordinator: EditorCoordinator, onClose: () -> Unit, onUserActivity: () -> Unit) {
    var state by remember { mutableStateOf(coordinator.currentState()) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    fun attemptBack() {
        onUserActivity()
        when (coordinator.onBack()) {
            EditorBackDecision.CloseEditor -> onClose()
            EditorBackDecision.ConfirmDiscard -> showDiscardDialog = true
        }
    }

    BackHandler { attemptBack() }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Несохранённые изменения") },
            text = { Text("Сохранить изменения перед выходом?") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    if (coordinator.save(System.currentTimeMillis())) onClose() else state = coordinator.currentState()
                }) { Text("Сохранить") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showDiscardDialog = false; onClose() }) { Text("Не сохранять") }
                    TextButton(onClick = { showDiscardDialog = false }) { Text("Остаться") }
                }
            }
        )
    }

    val editing = when (val s = state) {
        is EditorState.Editing -> s
        is EditorState.SaveFailed -> s.previous
        EditorState.Saving -> null
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { attemptBack() }) { Text("← Назад") }
                Text(editing?.docName ?: "", fontWeight = FontWeight.Bold)
                Button(
                    enabled = editing?.dirty == true && state !is EditorState.Saving,
                    onClick = { onUserActivity(); coordinator.save(System.currentTimeMillis()); state = coordinator.currentState() }
                ) { Text("Сохранить") }
            }
            if (editing?.format == Format.MD) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(BlockStyle.PLAIN to "Текст", BlockStyle.HEADING to "Заголовок", BlockStyle.BULLET_LIST to "Список", BlockStyle.QUOTE to "Цитата").forEach { (style, label) ->
                        OutlinedButton(modifier = Modifier.weight(1f), onClick = { onUserActivity(); coordinator.applyBlockStyle(style); state = coordinator.currentState() }) {
                            Text(label, maxLines = 1)
                        }
                    }
                }
            }
            if (state is EditorState.SaveFailed) Text((state as EditorState.SaveFailed).reason, color = MaterialTheme.colorScheme.error)
            OutlinedTextField(
                value = editing?.text.orEmpty(),
                onValueChange = { txt -> onUserActivity(); coordinator.onTextChanged(txt, 0, txt.length); state = coordinator.currentState() },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        }
    }
}
