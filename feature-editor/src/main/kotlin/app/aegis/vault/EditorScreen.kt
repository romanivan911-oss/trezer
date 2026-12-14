package app.aegis.vault

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aegis.vault.audio.PttAudioBuffer
import kotlinx.coroutines.delay

@Composable
fun EditorScreen(
    coordinator: EditorCoordinator,
    onClose: () -> Unit,
    onUserActivity: () -> Unit,
    onVoiceRecorded: (pcmBytes: ByteArray, onTranscribed: (String) -> Unit) -> Unit = { b, _ -> b.fill(0) }
) {
    var state by remember { mutableStateOf(coordinator.currentState()) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    val pttBuffer = remember { PttAudioBuffer() }
    var isHoldingMic by remember { mutableStateOf(false) }
    var voiceSeconds by remember { mutableStateOf(0) }

    DisposableEffect(Unit) { onDispose { pttBuffer.wipe() } }

    LaunchedEffect(isHoldingMic) {
        if (isHoldingMic) {
            pttBuffer.start(SystemClock.elapsedRealtime())
            voiceSeconds = 0
            while (isHoldingMic && pttBuffer.isRecording()) {
                delay(250L)
                onUserActivity()
                val now = SystemClock.elapsedRealtime()
                val cont = pttBuffer.append(ByteArray(8_000), now)
                voiceSeconds = ((pttBuffer.recordedBytes() / 32_000)).coerceIn(0, 30)
                if (!cont) isHoldingMic = false
            }
            val pcm = pttBuffer.snapshotCopy()
            pttBuffer.wipe()
            if (pcm.isNotEmpty()) {
                onVoiceRecorded(pcm) { recognized ->
                    if (recognized.isNotBlank()) {
                        val cur = (state as? EditorState.Editing)?.text.orEmpty()
                        val updated = if (cur.isEmpty()) recognized else "$cur $recognized"
                        coordinator.onTextChanged(updated, 0, updated.length)
                        state = coordinator.currentState()
                    }
                }
            }
        }
    }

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
            confirmButton = { TextButton(onClick = { showDiscardDialog = false; if (coordinator.save(System.currentTimeMillis())) onClose() else state = coordinator.currentState() }) { Text("Сохранить") } },
            dismissButton = { Row { TextButton(onClick = { showDiscardDialog = false; onClose() }) { Text("Не сохранять") }; TextButton(onClick = { showDiscardDialog = false }) { Text("Остаться") } } }
        )
    }

    val editing = (state as? EditorState.Editing) ?: (state as? EditorState.SaveFailed)?.previous
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { attemptBack() }) { Text("← Назад") }
                Text(editing?.docName ?: "", fontWeight = FontWeight.Bold)
                Button(enabled = editing?.dirty == true && state !is EditorState.Saving, onClick = { onUserActivity(); coordinator.save(System.currentTimeMillis()); state = coordinator.currentState() }) { Text("Сохранить") }
            }
            if (editing?.format == Format.MD) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(BlockStyle.PLAIN to "Текст", BlockStyle.HEADING to "Заголовок", BlockStyle.BULLET_LIST to "Список", BlockStyle.QUOTE to "Цитата").forEach { (style, label) ->
                        OutlinedButton(modifier = Modifier.weight(1f), onClick = { onUserActivity(); coordinator.applyBlockStyle(style); state = coordinator.currentState() }) { Text(label, maxLines = 1) }
                    }
                }
            }
            if (state is EditorState.SaveFailed) Text((state as EditorState.SaveFailed).reason, color = MaterialTheme.colorScheme.error)
            OutlinedTextField(
                value = editing?.text.orEmpty(),
                onValueChange = { txt -> onUserActivity(); coordinator.onTextChanged(txt, 0, txt.length); state = coordinator.currentState() },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            Box(
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (isHoldingMic) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer)
                    .pointerInput(Unit) { detectTapGestures(onPress = { isHoldingMic = true; tryAwaitRelease(); isHoldingMic = false }) },
                contentAlignment = Alignment.Center
            ) {
                Text(if (isHoldingMic) "Запись: ${voiceSeconds}с / 30с (отпустите)" else "Удерживайте для диктовки (оффлайн)", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
