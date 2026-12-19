package app.aegis.vault.export

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TransferUiState(
    private val scope: CoroutineScope,
    private val onExternalPickerOpen: (Boolean) -> Unit,
    private val onImportedCallback: () -> Unit
) {
    var tab by mutableStateOf(0)
    var busy by mutableStateOf(false)
    var status by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    var progress by mutableStateOf<Pair<Int, Int>?>(null)

    fun switchTab(newTab: Int) {
        if (busy) return
        tab = newTab; status = null; error = null
    }

    fun startExport(
        context: Context, uri: Uri, source: VaultContentSource,
        files: List<String>, password: CharArray?, encrypted: Boolean, onClear: () -> Unit
    ) {
        busy = true; progress = 0 to files.size; error = null; status = null
        onExternalPickerOpen(true)
        scope.launch(Dispatchers.IO) {
            try {
                val res = VaultExport.exportToUri(context, uri, source, files, password) { d, t, _ -> progress = d to t }
                withContext(Dispatchers.Main) {
                    res.fold(
                        onSuccess = { b ->
                            onClear()
                            status = "Выгружено ${files.size} файл(ов), ${b / 1024} КБ" + if (encrypted) " · зашифровано" else " · ОТКРЫТЫЙ ТЕКСТ"
                        },
                        onFailure = { t -> error = "Ошибка выгрузки: ${t.javaClass.simpleName}" }
                    )
                }
            } finally {
                withContext(Dispatchers.Main) { busy = false; progress = null }
                onExternalPickerOpen(false)
            }
        }
    }

    fun startImport(
        context: Context, uris: List<Uri>, source: VaultContentSource,
        existingNames: List<String>, onClear: () -> Unit
    ) {
        busy = true; error = null; status = null
        onExternalPickerOpen(true)
        scope.launch(Dispatchers.IO) {
            try {
                val res = VaultImport.importMany(context, uris, existingNames) { docs -> source.writeBatch(docs) }
                withContext(Dispatchers.Main) {
                    res.fold(
                        onSuccess = { saved -> status = "Импортировано: ${saved.joinToString(", ")}"; onClear(); onImportedCallback() },
                        onFailure = { t -> error = t.message ?: "ошибка импорта" }
                    )
                }
            } finally {
                withContext(Dispatchers.Main) { busy = false }
                onExternalPickerOpen(false)
            }
        }
    }
}
