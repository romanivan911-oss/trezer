package app.aegis.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WhisperPresetUi(
    val id: String, val title: String, val quality: String, val hint: String,
    val installed: Boolean, val selected: Boolean, val recommended: Boolean,
    val downloadUrl: String = ""
)

@Composable
fun SecuritySettingsScreen(
    currentPin: CharArray,
    onVerifyOldPin: (CharArray) -> Boolean,
    onSaveNewPin: (CharArray) -> Boolean,
    onChangePrimaryPhrase: suspend (currentPhrase: List<CharArray>, newPhrase: List<CharArray>) -> Boolean,
    onOpenSlots: () -> Unit,
    presets: List<WhisperPresetUi> = emptyList(),
    diskUsageLine: String = "",
    deviceSpeedLine: String = "",
    importingPresetId: String? = null,
    importPct: Int = 0,
    modelHint: String? = null,
    modelError: String? = null,
    vaultSettings: VaultSettings = VaultSettings(),
    onUpdateVaultSettings: (VaultSettings) -> Unit = {},
    onSelectPreset: (String) -> Unit = {},
    onImportPreset: (String) -> Unit = {},
    onDeletePreset: (String) -> Unit = {},
    onBack: () -> Unit
) {
    var mode by remember { mutableStateOf(0) } // 0 = меню, 1 = смена PIN, 2 = смена основной фразы
    var statusMsg by remember { mutableStateOf<String?>(null) }

    TrezerGearsBackground {
        when (mode) {
            1 -> PinChangeFlow(
                onVerifyOldPin = onVerifyOldPin,
                onSaveNewPin = onSaveNewPin,
                onCancel = { mode = 0 },
                // P0-6: поток смены PIN сообщает результат вызывающему коду.
                onResult = { ok ->
                    statusMsg = if (ok) "6-значный PIN обновлён" else "PIN не изменён"
                    mode = 0
                }
            )
            2 -> PhraseChangeFlow(
                onCommitNewPhrase = { cur, next ->
                    val ok = onChangePrimaryPhrase(cur, next)
                    if (ok) {
                        statusMsg = "Основная фраза из 7 слов обновлена"
                        mode = 0
                    }
                    ok
                },
                onCancel = { mode = 0 }
            )
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 64.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text("← Назад") }
                    Spacer(Modifier.width(8.dp))
                    Text("Безопасность и ключи", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                }
                if (statusMsg != null) {
                    Text(statusMsg!!, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                ) {
                    Text(
                        "Для удобства пользования в первую очередь добавьте 6-значный PIN-код ниже — тогда при сворачивании приложения не придётся каждый раз вводить 7 слов.",
                        fontSize = 13.sp, lineHeight = 18.sp, color = Color.White,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                // P1-6: тумблер USB-guard, по умолчанию ВКЛ
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Блокировать при подключении USB", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("Режим передачи данных (MTP / ADB): сессия закрывается, как только приложение уходит в фон", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    }
                    Switch(checked = vaultSettings.usbGuard, onCheckedChange = { onUpdateVaultSettings(vaultSettings.copy(usbGuard = it)) })
                }

                Button(
                    onClick = { statusMsg = null; mode = 1 },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)
                ) { Text("Сменить 6-значный PIN") }

                Button(
                    onClick = { statusMsg = null; mode = 2 },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)
                ) { Text("Сменить основную фразу (7 слов)") }

                Button(
                    onClick = { statusMsg = null; onOpenSlots() },
                    colors = ButtonDefaults.buttonColors(containerColor = TrezerColors.ErrorRed, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)
                ) { Text("Дуресс-слот (фраза принуждения)", color = Color.White, fontWeight = FontWeight.Bold) }

                Card(modifier = Modifier.fillMaxWidth()) {
                    val clipboard = LocalClipboardManager.current
                    val ctx = LocalContext.current
                    var downloadedTitle by remember { mutableStateOf<String?>(null) }
                    var downloadedPresetId by remember {
                        mutableStateOf(
                            runCatching {
                                val dlDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                                presets.firstOrNull { pr ->
                                    !pr.installed && pr.downloadUrl.isNotEmpty() &&
                                        java.io.File(dlDir, pr.downloadUrl.substringAfterLast('/')).let { it.exists() && it.length() > 10_000_000L }
                                }?.id
                            }.getOrNull()
                        )
                    }
                    val installedItems = presets.filter { it.installed }
                    val activeInstalled = installedItems.firstOrNull { it.selected } ?: installedItems.firstOrNull()
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Распознавание речи", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                        if (activeInstalled != null) {
                            Text(
                                "Установлена и активна: ${activeInstalled.title} (${activeInstalled.quality.substringBefore(" —")})",
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF4ADE80)
                            )
                        } else {
                            Text(
                                "Модель не установлена. Скачайте нужную модель и нажмите зелёную кнопку «Импорт».",
                                fontSize = 13.sp, color = Color(0xFFFBBF24)
                            )
                        }
                        Text(
                            "1. Нажмите «Скачать» напротив нужной модели — браузер загрузит файл в «Загрузки».\n2. Вернитесь сюда и нажмите «Импорт».",
                            fontSize = 13.sp,
                            color = Color.White
                        )
                        if (downloadedTitle != null) {
                            Text(
                                "Загрузка «$downloadedTitle» открыта в браузере (ссылка также скопирована). После скачивания нажмите «Импорт».",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        presets.forEach { item ->
                            val isBusy = importingPresetId == item.id
                            val badge = when {
                                item.installed && item.selected -> " • Установлена (активна)"
                                item.installed -> " • Установлена"
                                else -> ""
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    (if (item.selected && item.installed) "● " else "○ ") + item.title + (if (item.recommended) " ★" else "") + badge,
                                    fontWeight = if (item.installed) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 15.sp,
                                    color = if (item.installed) Color(0xFF4ADE80) else Color.White
                                )
                                Text(item.quality, fontSize = 13.sp, color = Color.White)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (item.installed) {
                                        if (!item.selected) OutlinedButton(onClick = { onSelectPreset(item.id) }, enabled = importingPresetId == null, modifier = Modifier.weight(1f)) { Text("Выбрать") }
                                        Button(onClick = { onDeletePreset(item.id) }, enabled = importingPresetId == null, colors = ButtonDefaults.buttonColors(containerColor = TrezerColors.ErrorRed, contentColor = Color.White), modifier = Modifier.weight(1f)) { Text("Удалить", color = Color.White) }
                                    } else {
                                        if (item.downloadUrl.isNotEmpty()) {
                                            OutlinedButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(item.downloadUrl))
                                                    downloadedTitle = item.title
                                                    downloadedPresetId = item.id
                                                    runCatching {
                                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.downloadUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                                    }
                                                },
                                                enabled = importingPresetId == null,
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Скачать") }
                                        }
                                        val isReadyToImport = downloadedPresetId == item.id
                                        Button(
                                            onClick = { onImportPreset(item.id) },
                                            enabled = importingPresetId == null,
                                            colors = if (isReadyToImport) {
                                                ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A), contentColor = Color.White)
                                            } else {
                                                ButtonDefaults.buttonColors()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (isBusy) "$importPct%" else "Импорт", color = Color.White, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                        if (modelHint != null) Text(modelHint, fontSize = 12.sp, color = TrezerColors.TextCaption)
                        if (importingPresetId != null) TrezerProgressBar(progress = null)
                        if (modelError != null) Text(modelError, fontSize = 13.sp, color = TrezerColors.ErrorRed)
                        if (diskUsageLine.isNotEmpty()) Text(diskUsageLine, fontSize = 12.sp, color = TrezerColors.TextCaption)
                        if (deviceSpeedLine.isNotEmpty()) Text(deviceSpeedLine, fontSize = 12.sp, color = TrezerColors.TextCaption)
                    }
                }
            }
        }
    }
}

@Composable
private fun PinChangeFlow(
    onVerifyOldPin: (CharArray) -> Boolean,
    onSaveNewPin: (CharArray) -> Boolean,
    onCancel: () -> Unit,
    onResult: (Boolean) -> Unit = {}
) {
    var step by remember { mutableStateOf(if (AppScreenLockHolder.getOrCreate().isConfigured()) 0 else 1) }
    val digits = remember { listOf('1', '2', '3', '4', '5', '6', '7', '8', '9', '0') }
    val buf = remember { SecureKeyBuffer(6) }
    var rev by remember { mutableStateOf(0) }
    var firstNewPin by remember { mutableStateOf<CharArray?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            buf.wipe()
            firstNewPin?.fill('\u0000')
        }
    }

    fun pushDigit(d: Char) {
        if (buf.length >= 6) return
        buf.onKey(Key.CharKey(d)); rev++; err = null
        if (buf.length == 6) {
            val entered = buf.copyToCharArray()
            buf.wipe(); rev++
            when (step) {
                0 -> {
                    val ok = onVerifyOldPin(entered)
                    entered.fill('\u0000')
                    if (ok) step = 1 else err = "Неверный текущий PIN"
                }
                1 -> {
                    if (ScreenLockVerifier.isTrivialPin(entered)) {
                        entered.fill('\u0000')
                        err = "Слишком простой PIN. Выберите другую комбинацию из 6 цифр."
                    } else {
                        firstNewPin?.fill('\u0000')
                        firstNewPin = entered
                        step = 2
                    }
                }
                2 -> {
                    val expected = firstNewPin
                    val match = expected != null && entered.contentEquals(expected)
                    if (match) {
                        val saved = onSaveNewPin(entered)
                        entered.fill('\u0000')
                        firstNewPin?.fill('\u0000')
                        firstNewPin = null
                        onResult(saved)
                    } else {
                        entered.fill('\u0000')
                        firstNewPin?.fill('\u0000')
                        firstNewPin = null
                        step = 1
                        err = "PIN не совпадает. Введите новый PIN заново."
                    }
                }
            }
        }
    }

    val title = when (step) {
        0 -> "Введите текущий 6-значный PIN"
        1 -> "Введите новый 6-значный PIN"
        else -> "Повторите новый 6-значный PIN"
    }

    NoSystemImeContainer {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 52.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth()) { TextButton(onClick = onCancel) { Text("Отмена") } }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                SecurePhraseBox(buffer = buf, revision = rev, masked = true, placeholder = "")
                if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                for (r in 0..2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        for (c in 0..2) {
                            val d = digits[r * 3 + c]
                            Box(
                                Modifier.weight(1f).defaultMinSize(minHeight = 52.dp).clip(RoundedCornerShape(10.dp))
                                    .background(Color.White).clickable { pushDigit(d) },
                                contentAlignment = Alignment.Center
                            ) { Text(d.toString(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF111111)) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.weight(1f).defaultMinSize(minHeight = 52.dp).clip(RoundedCornerShape(10.dp))
                            .background(Color.White).clickable { pushDigit(digits[9]) },
                        contentAlignment = Alignment.Center
                    ) { Text(digits[9].toString(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF111111)) }
                    Box(
                        Modifier.weight(1f).defaultMinSize(minHeight = 52.dp).clip(RoundedCornerShape(10.dp))
                            .background(Color.White).clickable { buf.onKey(Key.Backspace); rev++ },
                        contentAlignment = Alignment.Center
                    ) { Text("⌫", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF111111)) }
                }
            }
        }
    }
}

@Composable
private fun PhraseChangeFlow(
    onCommitNewPhrase: suspend (currentPhrase: List<CharArray>, newPhrase: List<CharArray>) -> Boolean,
    onCancel: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf(0) } // 0=ввод текущей, 1=показ новой по 1 слову, 2=проверка 3 слов
    val curCtrl = remember { PhraseRowsController(displayNumbers = (1..7).toList(), expectedWords = null, dictionary = Mnemonic.WORDS_LIST) }
    val proxy = remember { SecureKeyBuffer(32) }
    var rev by remember { mutableStateOf(0) }
    var curSaved by remember { mutableStateOf<List<CharArray>?>(null) }
    val newWords = remember { Mnemonic.generate(Csprng()) }
    var revealIdx by remember { mutableStateOf(0) }
    val checkIndices = remember { listOf(1, 3, 5) }
    var checkPos by remember { mutableStateOf(0) }
    val checkAnswers = remember { mutableMapOf<Int, CharArray>() }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            curCtrl.wipe()
            proxy.wipe()
            curSaved?.forEach { it.fill('\u0000') }
            Mnemonic.wipe(newWords)
            checkAnswers.values.forEach { it.fill('\u0000') }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, top = 56.dp, bottom = 16.dp), Arrangement.SpaceBetween) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth()) { TextButton(enabled = !busy, onClick = onCancel) { Text("Отмена") } }
            when (stage) {
                0 -> {
                    Text("1. Введите текущую фразу (7 слов)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 0 until curCtrl.rowCount) {
                            PhraseCheckRow(i, i + 1, curCtrl, rev, curCtrl.activeRow() == i, { if (!busy) { curCtrl.selectRow(i); rev++ } }, { curCtrl.toggleVisibility(i); rev++ })
                        }
                    }
                }
                1 -> {
                    Text("2. Запишите новую фразу: слово ${revealIdx + 1} из 7", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Card(Modifier.fillMaxWidth()) {
                        Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            Text(String(newWords[revealIdx]), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (revealIdx > 0) {
                            OutlinedButton(onClick = { revealIdx-- }, modifier = Modifier.weight(1f)) { Text("Назад") }
                        }
                        Button(
                            onClick = { if (revealIdx < 6) revealIdx++ else { proxy.wipe(); rev++; stage = 2 } },
                            modifier = Modifier.weight(1f)
                        ) { Text(if (revealIdx < 6) "Следующее слово" else "К проверке 3 слов") }
                    }
                }
                2 -> {
                    val targetNum = checkIndices[checkPos] + 1
                    Text("3. Проверка записи (${checkPos + 1} из 3): введите слово №$targetNum", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    SecurePhraseBox(buffer = proxy, revision = rev, masked = false, placeholder = "Слово №$targetNum")
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error)
        }

        if (stage == 0) {
            VaultKeyboard(
                buffer = proxy,
                revision = rev,
                dictionary = Mnemonic.WORDS_LIST,
                mode = PhraseInputMode.Enter,
                showSpace = false,
                submitEnabled = curCtrl.isAllValid() && !busy,
                onNextField = { if (!busy) { curCtrl.moveNext(); rev++ } },
                onBackspaceAction = { if (!busy) { curCtrl.onBackspace(); rev++; err = null } },
                longPressDeletesWord = true,
                onLongBackspaceAction = { if (!busy) { curCtrl.onLongBackspace(); rev++; err = null } },
                onBufferChanged = {
                    val raw = proxy.copyToCharArray(); proxy.wipe()
                    try { for (ch in raw) if (ch != ' ') curCtrl.onChar(ch) } finally { raw.fill('\u0000') }
                    rev++; err = null
                },
                onSubmit = {
                    if (!curCtrl.isAllValid()) { err = "Заполните все 7 слов текущей фразы"; return@VaultKeyboard }
                    curSaved = curCtrl.exportAllWords()
                    curCtrl.wipe(); rev++; stage = 1
                }
            )
        } else if (stage == 2) {
            VaultKeyboard(
                buffer = proxy,
                revision = rev,
                dictionary = Mnemonic.WORDS_LIST,
                mode = PhraseInputMode.Create,
                onBufferChanged = { rev++; err = null },
                onSubmit = {
                    if (busy) return@VaultKeyboard
                    val entered = Mnemonic.normalize(proxy.copyToCharArray())
                    proxy.wipe(); rev++
                    val idx = checkIndices[checkPos]
                    if (!entered.contentEquals(newWords[idx])) {
                        entered.fill('\u0000')
                        err = "Слово №${idx + 1} не совпадает с новой фразой"
                        return@VaultKeyboard
                    }
                    checkAnswers[idx] = entered
                    if (checkPos < checkIndices.lastIndex) {
                        checkPos++
                    } else {
                        val cur = curSaved ?: return@VaultKeyboard
                        busy = true
                        scope.launch {
                            val ok = withContext(Dispatchers.Default) { onCommitNewPhrase(cur, newWords) }
                            busy = false
                            if (!ok) {
                                err = "Текущая фраза неверна. Повторите заново."
                                stage = 0; checkPos = 0
                            }
                        }
                    }
                }
            )
        }
    }
}
