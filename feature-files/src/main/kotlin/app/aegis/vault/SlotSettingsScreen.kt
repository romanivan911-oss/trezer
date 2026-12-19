package app.aegis.vault

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DURESS_WARNING_TEXT =
    "ДУРЕСС-ФРАЗА (ФРАЗА ПРИНУЖДЕНИЯ)\n" +
    "• Если вас заставляют открыть сейф под давлением — вводите её вместо основной.\n" +
    "• На экране входа она немедленно и безвозвратно стирает ключи и все данные контейнера.\n" +
    "• Для вас это значит: записи пропадут, восстановить их нельзя ни по одной фразе — контейнер придётся создать заново.\n" +
    "• Снаружи всё выглядит как обычный вход: приложение не сообщает, что защита сработала, не оставляет следов и уведомлений — никто вокруг не узнает, что вы ввели дуресс-фразу.\n" +
    "• На месте записей будет пустой контейнер — как будто их и не было.\n" +
    "• Не вводите её при обычном входе — только основную фразу!"

@Composable
fun SlotSettingsScreen(
    hasDuressSlot: Boolean,
    isPhraseUnique: (List<CharArray>) -> Boolean = { true },
    onSetDuressPhrase: suspend (primary: List<CharArray>, duress: List<CharArray>) -> VaultSession.SlotOpResult,
    onRemoveDuressSlot: suspend () -> Unit, onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var activeFlow by remember { mutableStateOf(0) }
    var backupStep by remember { mutableStateOf(0) }
    var duressStep by remember { mutableStateOf(0) }
    var revealIdx by remember { mutableStateOf(0) }
    var generatedWords by remember { mutableStateOf<List<CharArray>>(emptyList()) }
    var checkIndices by remember { mutableStateOf<List<Int>>(emptyList()) }
    var savedPrimaryWords by remember { mutableStateOf<List<CharArray>>(emptyList()) }
    var duressConfigured by remember { mutableStateOf(hasDuressSlot) }
    val primaryCtrl = remember { PhraseRowsController(displayNumbers = (1..7).toList(), expectedWords = null, dictionary = Mnemonic.WORDS_LIST) }
    val proxy = remember { SecureKeyBuffer(32) }
    var rev by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    fun clearTemp() {
        primaryCtrl.wipe(); proxy.wipe()
        if (generatedWords.isNotEmpty()) { Mnemonic.wipe(generatedWords); generatedWords = emptyList() }
        if (savedPrimaryWords.isNotEmpty()) { Mnemonic.wipe(savedPrimaryWords); savedPrimaryWords = emptyList() }
    }
    DisposableEffect(Unit) { onDispose { clearTemp() } }

    if (activeFlow == 2 && duressStep >= 2 && generatedWords.size == 7) {
        if (duressStep == 2) {
            PhraseRevealScreen(
                words = generatedWords, currentIndex = revealIdx,
                onPrevWord = { if (revealIdx > 0) revealIdx-- else { clearTemp(); activeFlow = 0 } },
                onNextWord = { if (revealIdx < 6) revealIdx++ else duressStep = 3 }
            )
            return
        }
        PhraseCheckScreen(
            expectedWords = generatedWords, selectedIndices = listOf(0, 1, 2, 3, 4, 5, 6),
            onBackToReveal = { revealIdx = 0; duressStep = 2 },
            onCompleted = {
                val pCopy = savedPrimaryWords.map { it.copyOf() }
                val dCopy = generatedWords.map { it.copyOf() }
                clearTemp(); busy = true
                scope.launch {
                    val res = withContext(Dispatchers.Default) { if (!isPhraseUnique(dCopy)) VaultSession.SlotOpResult.SameAsPrimary else onSetDuressPhrase(pCopy, dCopy) }
                    Mnemonic.wipe(pCopy); Mnemonic.wipe(dCopy); busy = false
                    if (res == VaultSession.SlotOpResult.Ok) {
                        duressConfigured = true; msg = "Дуресс-слот установлен"; activeFlow = 0
                    } else {
                        err = if (res == VaultSession.SlotOpResult.SameAsPrimary) "Эта фраза уже занята в одном из контейнеров!" else "Не удалось установить дуресс-слот (проверьте основную фразу)"
                        duressStep = 1; activeFlow = 2
                    }
                }
            }
        )
        return
    }

    TrezerGearsBackground(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
        if (activeFlow == 2) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 52.dp, bottom = 12.dp), Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = !busy, onClick = { clearTemp(); activeFlow = 0 }) { Text("← Назад", color = TrezerColors.NeonLilac, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(8.dp))
                        Text("Дуресс-слот (слот 2)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    if (duressStep == 0) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                            Text(DURESS_WARNING_TEXT, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
                        }
                        val typed = remember(rev) { val r = proxy.copyToCharArray(); try { String(r) } finally { r.fill('\u0000') } }
                        Text("Шаг 1 из 4. Для продолжения введите слово УНИЧТОЖИТЬ:", color = Color.White, fontWeight = FontWeight.SemiBold)
                        VaultTextField(text = typed, placeholder = "УНИЧТОЖИТЬ")
                        Button(
                            enabled = typed.trim().equals("УНИЧТОЖИТЬ", ignoreCase = true),
                            onClick = { proxy.wipe(); rev++; primaryCtrl.wipe(); duressStep = 1 },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)
                        ) { Text("Подтвердить текстом") }
                    } else {
                        Text("Шаг 2 из 4. Введите текущую основную фразу (7 слов):", fontWeight = FontWeight.SemiBold, color = Color.White)
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (i in 0 until primaryCtrl.rowCount) {
                                PhraseCheckRow(i, i + 1, primaryCtrl, rev, primaryCtrl.activeRow() == i, { if (!busy) { primaryCtrl.selectRow(i); rev++ } }, { primaryCtrl.toggleVisibility(i); rev++ })
                            }
                        }
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (err != null) Text(err!!, color = TrezerColors.ErrorRed, fontWeight = FontWeight.SemiBold)
                }
                if (duressStep == 0) {
                    val typed = remember(rev) { val r = proxy.copyToCharArray(); try { String(r) } finally { r.fill('\u0000') } }
                    val okWord = typed.trim().equals("УНИЧТОЖИТЬ", ignoreCase = true)
                    VaultKeyboard(
                        buffer = proxy, revision = rev, dictionary = emptyList(), mode = PhraseInputMode.Enter,
                        showSpace = false, submitEnabled = okWord, submitLabel = "Дальше",
                        onBufferChanged = { rev++; err = null },
                        onSubmit = { if (okWord) { proxy.wipe(); rev++; primaryCtrl.wipe(); duressStep = 1 } }
                    )
                } else {
                    VaultKeyboard(
                        buffer = proxy, revision = rev, dictionary = Mnemonic.WORDS_LIST, mode = PhraseInputMode.Enter,
                        showSpace = false, submitEnabled = primaryCtrl.isAllValid() && !busy, submitLabel = "Дальше",
                        onNextField = { if (!busy) { primaryCtrl.moveNext(); rev++ } },
                        onBackspaceAction = { if (!busy) { primaryCtrl.onBackspace(); rev++; err = null } },
                        longPressDeletesWord = true,
                        onLongBackspaceAction = { if (!busy) { primaryCtrl.onLongBackspace(); rev++; err = null } },
                        onBufferChanged = {
                            val raw = proxy.copyToCharArray(); proxy.wipe()
                            try { for (ch in raw) if (ch != ' ') primaryCtrl.onChar(ch) } finally { raw.fill('\u0000') }
                            rev++; err = null
                        },
                        onSubmit = {
                            if (!primaryCtrl.isAllValid()) { err = "Введите все 7 слов основной фразы"; return@VaultKeyboard }
                            savedPrimaryWords = primaryCtrl.exportAllWords()
                            primaryCtrl.wipe(); proxy.wipe(); rev++
                            generatedWords = (1..32).asSequence().map { Mnemonic.generate(Csprng()) }.firstOrNull { isPhraseUnique(it) } ?: Mnemonic.generate(Csprng())
                            revealIdx = 0; duressStep = 2
                        }
                    )
                }
            }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 52.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text("← Назад", color = TrezerColors.NeonLilac, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(8.dp))
                    Text("Дуресс-слот", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                }
                if (msg != null) Text(msg!!, color = TrezerColors.ValidGreen, fontWeight = FontWeight.SemiBold)
                Text("Эта фраза стирает только текущий контейнер без возможности восстановления.", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                Button(
                    onClick = { msg = null; err = null; clearTemp(); rev++; duressStep = 0; activeFlow = 2 },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)
                ) { Text(if (duressConfigured) "Сменить дуресс-слот" else "Установить дуресс-слот") }
                if (duressConfigured) {
                    Button(
                        onClick = { scope.launch { onRemoveDuressSlot(); duressConfigured = false; msg = "Дуресс-слот удалён" } },
                        colors = ButtonDefaults.buttonColors(containerColor = TrezerColors.ErrorRed, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Удалить дуресс-слот", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
