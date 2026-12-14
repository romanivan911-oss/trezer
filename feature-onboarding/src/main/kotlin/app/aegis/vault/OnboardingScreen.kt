package app.aegis.vault

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun OnboardingScreen(
    primaryPhrase: List<CharArray>,
    dictionary: List<String> = Mnemonic.BUILTIN_WORDS,
    onCreateContainer: (primary: List<CharArray>, onProgress: (Int) -> Unit) -> Unit,
    onExitApp: () -> Unit,
    onCompleted: () -> Unit
) {
    val sm = remember { OnboardingStateMachine(primaryPhrase) }
    var step by remember { mutableStateOf(sm.currentStep()) }
    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler {
        when (val action = sm.onBack()) {
            is BackAction.MovedTo -> step = action.step
            BackAction.ConfirmExitUnsavedPhrase -> showExitDialog = true
            BackAction.ExitApp -> { sm.wipeSecrets(); onExitApp() }
            BackAction.BlockedDuringCommit -> Unit
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Фраза не сохранена") },
            text = { Text("Если выйти сейчас, сгенерированная фраза из 7 слов будет стёрта.") },
            confirmButton = { TextButton(onClick = { showExitDialog = false; sm.wipeSecrets(); onExitApp() }) { Text("Выйти и стереть") } },
            dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("Остаться") } }
        )
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        when (val s = step) {
            OnboardingStep.Welcome -> WelcomePane(onStart = { sm.startCreate(); step = sm.currentStep() })
            is OnboardingStep.PhraseReveal -> RevealPane(
                step = s,
                word = sm.currentWord() ?: CharArray(0),
                onNext = { sm.nextWord(); step = sm.currentStep() },
                onBack = { val act = sm.onBack(); if (act is BackAction.MovedTo) step = act.step else showExitDialog = true }
            )
            is OnboardingStep.PhraseCheck -> CheckPane(indices = s.checkIndices, dictionary = dictionary) { answers ->
                val ok = sm.verifyPhraseCheck(answers); if (ok) step = sm.currentStep(); ok
            }
            is OnboardingStep.SecondSlot -> SecondSlotPane(s.skipWarningAccepted) { sm.skipSecondSlotWithWarning(); step = sm.currentStep() }
            is OnboardingStep.CreateVault -> {
                LaunchedEffect(Unit) {
                    onCreateContainer(primaryPhrase) { pct ->
                        sm.onCreateProgress(pct); step = sm.currentStep()
                        if (sm.currentStep() == OnboardingStep.Completed) { sm.wipeSecrets(); onCompleted() }
                    }
                }
                CreateProgressPane(s.progressPercent, s.bucketMiB)
            }
            OnboardingStep.Completed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Готово") }
        }
    }
}

@Composable
private fun WelcomePane(onStart: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Оберег (Aegis Vault)", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            "Автономное зашифрованное хранилище. Ключ формируется из 7 слов и никогда не покидает устройство.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)) {
            Text("Создать хранилище")
        }
    }
}

@Composable
private fun RevealPane(step: OnboardingStep.PhraseReveal, word: CharArray, onNext: () -> Unit, onBack: () -> Unit) {
    val wordStr = remember(step.wordIndex) { String(word) }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Запишите слово ${step.wordIndex + 1} из 7 на бумагу", style = MaterialTheme.typography.titleMedium)
        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)) {
            Box(Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                Text(wordStr, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)) { Text("Назад") }
            Button(onClick = onNext, modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)) {
                Text(if (step.wordIndex < 6) "Следующее слово" else "К проверке")
            }
        }
    }
}

@Composable
private fun CheckPane(indices: List<Int>, dictionary: List<String>, onVerify: (Map<Int, CharArray>) -> Boolean) {
    var pos by remember { mutableStateOf(0) }
    val buffer = remember { SecureKeyBuffer(64) }
    var rev by remember { mutableStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val collected = remember { mutableMapOf<Int, CharArray>() }

    DisposableEffect(Unit) { onDispose { buffer.wipe(); collected.values.forEach { it.fill('\u0000') } } }

    val targetWordNum = indices[pos] + 1
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Проверка записи (${pos + 1} из 3)", style = MaterialTheme.typography.titleMedium)
            Text("Введите слово №$targetWordNum из вашей фразы:")
            SecurePhraseBox(buffer = buffer, revision = rev, masked = false, placeholder = "Слово №$targetWordNum")
            if (errorMsg != null) Text(errorMsg!!, color = MaterialTheme.colorScheme.error)
        }
        VaultKeyboard(
            buffer = buffer,
            revision = rev,
            dictionary = dictionary,
            onBufferChanged = { rev++; errorMsg = null },
            onSubmit = {
                collected[indices[pos]] = Mnemonic.normalize(buffer.copyToCharArray())
                buffer.wipe(); rev++
                if (pos < indices.lastIndex) {
                    pos++
                } else if (!onVerify(collected)) {
                    errorMsg = "Слова не совпадают с записанной фразой. Повторите проверку."
                    collected.values.forEach { it.fill('\u0000') }; collected.clear(); pos = 0
                }
            }
        )
    }
}

@Composable
private fun SecondSlotPane(warningAccepted: Boolean, onSkip: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Резервный второй ключ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            if (!warningAccepted) "Вы можете продолжить с одним ключом, но при утрате единственной фразы данные невозможно восстановить."
            else "Подтвердите создание хранилища без резервного ключа (восстановление при потере фразы невозможно).",
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onSkip, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
            Text(if (!warningAccepted) "Продолжить с одним ключом" else "Подтвердить и создать")
        }
    }
}

@Composable
private fun CreateProgressPane(percent: Int, bucketMiB: Int) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Инициализация контейнера ($bucketMiB МиБ)...", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Text("$percent%", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
    }
}
