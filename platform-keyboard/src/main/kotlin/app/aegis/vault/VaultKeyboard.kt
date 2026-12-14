package app.aegis.vault

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun SecurePhraseBox(buffer: SecureKeyBuffer, revision: Int, masked: Boolean, placeholder: String, modifier: Modifier = Modifier) {
    val display = remember(revision, masked) {
        val raw = buffer.copyToCharArray()
        try { if (raw.isEmpty()) "" else if (masked) String(CharArray(raw.size) { '•' }) else String(raw) } finally { raw.fill('\u0000') }
    }
    Box(
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = if (display.isEmpty()) placeholder else "$display|",
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace, fontSize = 18.sp),
            color = if (display.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultKeyboard(buffer: SecureKeyBuffer, revision: Int, dictionary: List<String> = emptyList(), onBufferChanged: () -> Unit, onSubmit: () -> Unit, modifier: Modifier = Modifier) {
    var layer by remember { mutableStateOf(KeyboardLayer.LETTERS_RU) }
    var shiftActive by remember { mutableStateOf(false) }
    val suggestions = remember(revision, dictionary) {
        if (dictionary.isEmpty()) emptyList() else {
            val prefix = buffer.currentWordPrefix()
            try { Suggestions.filterWords(dictionary, prefix, limit = 4) } finally { prefix.fill('\u0000') }
        }
    }
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Column(modifier = Modifier.fillMaxWidth().padding(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (suggestions.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (word in suggestions) {
                        Box(
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clickable { buffer.onKey(Key.SelectSuggestion(word)); shiftActive = false; onBufferChanged() },
                            contentAlignment = Alignment.Center
                        ) { Text(word, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer) }
                    }
                }
            }
            for ((rowIdx, rowChars) in Layouts.rowsForLayer(layer, shiftActive).withIndex()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (rowIdx == 2 && layer == KeyboardLayer.LETTERS_RU) KeyCap(if (shiftActive) "⇧" else "↑", Modifier.weight(1.3f), shiftActive) { shiftActive = !shiftActive }
                    for (ch in rowChars) {
                        val alt = Layouts.longPressMap[ch]
                        Box(
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surface)
                                .combinedClickable(
                                    onClick = { buffer.onKey(Key.CharKey(ch)); if (shiftActive) shiftActive = false; onBufferChanged() },
                                    onLongClick = { buffer.onKey(Key.CharKey(alt ?: ch)); if (shiftActive) shiftActive = false; onBufferChanged() }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(ch.toString(), fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                if (alt != null) Text(alt.toString(), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (rowIdx == 2) BackspaceKey(Modifier.weight(1.4f)) { buffer.onKey(Key.Backspace); onBufferChanged() }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val (nextLayer, label) = when (layer) {
                    KeyboardLayer.LETTERS_RU -> KeyboardLayer.DIGITS to "123"
                    KeyboardLayer.DIGITS -> KeyboardLayer.SYMBOLS to "#+="
                    KeyboardLayer.SYMBOLS -> KeyboardLayer.LETTERS_RU to "АБВ"
                }
                KeyCap(label, Modifier.weight(1.4f), true) { layer = nextLayer }
                KeyCap("Пробел", Modifier.weight(4.2f), false) { buffer.onKey(Key.Space); onBufferChanged() }
                KeyCap("Готово", Modifier.weight(1.6f), true) { if (buffer.onKey(Key.Submit)) onSubmit() }
            }
        }
    }
}

@Composable
private fun KeyCap(label: String, modifier: Modifier, emphasized: Boolean, onClick: () -> Unit) {
    val bg = if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val fg = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Box(modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(8.dp)).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

@Composable
private fun BackspaceKey(modifier: Modifier, onDeleteOne: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (pressed) {
            onDeleteOne(); delay(380L); var interval = 95L
            while (pressed) { onDeleteOne(); delay(interval); interval = (interval - 10L).coerceAtLeast(35L) }
        }
    }
    Box(
        modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
            .pointerInput(Unit) { detectTapGestures(onPress = { pressed = true; tryAwaitRelease(); pressed = false }) },
        contentAlignment = Alignment.Center
    ) { Text("⌫", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer) }
}
