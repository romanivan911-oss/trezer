package app.aegis.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun UnlockScreen(
    coordinator: UnlockCoordinator,
    expectedSeq: Long = 0L,
    dictionary: List<String> = Mnemonic.BUILTIN_WORDS,
    onWipeRequested: (onProgress: (Float) -> Unit) -> Unit,
    onUnlocked: (VaultSession, Long, Boolean) -> Unit
) {
    val buffer = remember { SecureKeyBuffer(128) }
    var rev by remember { mutableStateOf(0) }
    var masked by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var wipingProgress by remember { mutableStateOf<Float?>(null) }
    var wipedDone by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { buffer.wipe() } }

    if (wipedDone) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text("Хранилище недоступно", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text("Контейнер был уничтожен. Создайте новое хранилище.", textAlign = TextAlign.Center)
            }
        }
        return
    }

    if (wipingProgress != null) {
        LaunchedEffect(Unit) { onWipeRequested { p -> wipingProgress = p; if (p >= 1.0f) wipedDone = true } }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text("Очистка хранилища...", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(progress = { (wipingProgress ?: 0f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("${((wipingProgress ?: 0f) * 100).toInt()}%", fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Разблокировка хранилища", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Введите фразу из 7 слов через пробел:")
                SecurePhraseBox(buffer = buffer, revision = rev, masked = masked, placeholder = "7 слов через пробел")
                TextButton(onClick = { masked = !masked }) { Text(if (masked) "Показать слова" else "Скрыть слова") }
                if (errorMsg != null) Text(errorMsg!!, color = MaterialTheme.colorScheme.error)
            }
            VaultKeyboard(buffer = buffer, revision = rev, dictionary = dictionary, onBufferChanged = { rev++; errorMsg = null }, onSubmit = {
                val raw = buffer.copyToCharArray()
                val words = try { MnemonicNormalizer.splitWords(raw) } finally { raw.fill('\u0000') }
                buffer.wipe(); rev++
                try {
                    when (val outcome = coordinator.unlock(words, expectedSeq)) {
                        is UnlockOutcome.Opened -> onUnlocked(outcome.session, outcome.seq, outcome.stale)
                        UnlockOutcome.InvalidPhrase -> errorMsg = "Неверная фраза. Повторите ввод."
                        UnlockOutcome.CorruptContainer -> errorMsg = "Контейнер повреждён или нечитаем."
                        UnlockOutcome.DuressTriggered -> wipingProgress = 0.01f
                        UnlockOutcome.AlreadyWiped -> wipedDone = true
                    }
                } finally { words.forEach { it.fill('\u0000') } }
            })
        }
    }
}

@Composable
fun ScreenPinLockOverlay(
    expectedPin: CharArray,
    onUnlocked: () -> Unit,
    onCryptoLock: () -> Unit
) {
    val digits = remember { Layouts.shuffledDigits(Csprng()) }
    val pinBuf = remember { SecureKeyBuffer(6) }
    var rev by remember { mutableStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) { onDispose { pinBuf.wipe() } }

    fun pushDigit(d: Char) {
        if (pinBuf.length < 6) {
            pinBuf.onKey(Key.CharKey(d)); rev++; errorMsg = null
            if (pinBuf.length == 6) {
                val entered = pinBuf.copyToCharArray()
                val ok = entered.contentEquals(expectedPin)
                entered.fill('\u0000'); pinBuf.wipe(); rev++
                if (ok) onUnlocked() else errorMsg = "Неверный PIN"
            }
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Экран заблокирован", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Введите 6-значный PIN сессии")
                SecurePhraseBox(buffer = pinBuf, revision = rev, masked = true, placeholder = "••••••")
                if (errorMsg != null) Text(errorMsg!!, color = MaterialTheme.colorScheme.error)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                for (row in 0..2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        for (col in 0..2) {
                            val d = digits[row * 3 + col]
                            PinPadKey(d.toString(), Modifier.weight(1f)) { pushDigit(d) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    PinPadKey("Закрыть", Modifier.weight(1f)) { onCryptoLock() }
                    PinPadKey(digits[9].toString(), Modifier.weight(1f)) { pushDigit(digits[9]) }
                    PinPadKey("⌫", Modifier.weight(1f)) { pinBuf.onKey(Key.Backspace); rev++ }
                }
            }
        }
    }
}

@Composable
private fun PinPadKey(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.defaultMinSize(minHeight = 52.dp).clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
}
