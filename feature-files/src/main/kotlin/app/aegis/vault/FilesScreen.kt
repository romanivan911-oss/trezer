package app.aegis.vault

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun FilesScreen(
    filesCoordinator: FilesCoordinator,
    searchCoordinator: SearchCoordinator,
    onOpenDocument: (VaultFileItem) -> Unit,
    onLockVault: () -> Unit,
    onUserActivity: () -> Unit
) {
    var uiState by remember { mutableStateOf(filesCoordinator.state()) }
    var searchQuery by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var newDocName by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<VaultFileItem?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var statusError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { searchCoordinator.rebuildIndex() }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Новый документ") },
            text = {
                OutlinedTextField(
                    value = newDocName,
                    onValueChange = { newDocName = it; onUserActivity() },
                    singleLine = true,
                    label = { Text("Имя файла (.txt или .md)") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onUserActivity()
                    when (val res = filesCoordinator.createEmpty(newDocName.trim(), System.currentTimeMillis())) {
                        is FileOpResult.Success -> {
                            uiState = filesCoordinator.state()
                            searchCoordinator.rebuildIndex()
                            newDocName = ""; showCreateDialog = false; statusError = null
                        }
                        is FileOpResult.ValidationError -> statusError = res.reason
                        FileOpResult.OutOfSpace -> statusError = "Недостаточно места в контейнере"
                        FileOpResult.NotFound -> Unit
                    }
                }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Отмена") } }
        )
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Переименовать файл") },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it; onUserActivity() },
                    singleLine = true,
                    label = { Text("Новое имя (.txt или .md)") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onUserActivity()
                    val target = renameTarget ?: return@TextButton
                    when (val res = filesCoordinator.renameDocument(target.name, renameValue.trim(), System.currentTimeMillis())) {
                        is FileOpResult.Success -> {
                            uiState = filesCoordinator.state()
                            searchCoordinator.rebuildIndex()
                            renameTarget = null; statusError = null
                        }
                        is FileOpResult.ValidationError -> statusError = res.reason
                        FileOpResult.OutOfSpace -> statusError = "Недостаточно места"
                        FileOpResult.NotFound -> renameTarget = null
                    }
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Отмена") } }
        )
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Документы (${uiState.files.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onUserActivity(); showCreateDialog = true }) { Text("+ Файл") }
                    Button(onClick = { searchCoordinator.onContainerLocked(); onLockVault() }) { Text("Замок") }
                }
            }

            if (uiState.showStaleBanner) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Файл мог быть изменён на другом устройстве", modifier = Modifier.weight(1f))
                        TextButton(onClick = { filesCoordinator.dismissStaleBanner(); uiState = filesCoordinator.state() }) { Text("Скрыть") }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { q ->
                    onUserActivity()
                    searchQuery = q
                    hits = if (q.isBlank()) emptyList() else searchCoordinator.search(q)
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Поиск в памяти (BM25)") }
            )

            if (statusError != null) Text(statusError!!, color = MaterialTheme.colorScheme.error)

            if (searchQuery.isNotBlank()) {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(hits, key = { it.docId }) { hit ->
                        Card(modifier = Modifier.fillMaxWidth().clickable {
                            onUserActivity()
                            uiState.files.firstOrNull { it.name == hit.name }?.let(onOpenDocument)
                        }) {
                            Column(Modifier.padding(12.dp)) {
                                Text(hit.name, fontWeight = FontWeight.Bold)
                                Text(hit.snippet, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(uiState.files, key = { it.id }) { item ->
                        Card(modifier = Modifier.fillMaxWidth().clickable { onUserActivity(); onOpenDocument(item) }) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, fontWeight = FontWeight.SemiBold)
                                    Text("${item.sizeBytes} Б • ${item.format}", style = MaterialTheme.typography.bodySmall)
                                }
                                Row {
                                    TextButton(onClick = { onUserActivity(); renameTarget = item; renameValue = item.name }) { Text("Имя") }
                                    TextButton(onClick = {
                                        onUserActivity()
                                        if (filesCoordinator.deleteDocument(item.name) is FileOpResult.Success) {
                                            uiState = filesCoordinator.state()
                                            searchCoordinator.rebuildIndex()
                                        }
                                    }) { Text("Удалить") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
