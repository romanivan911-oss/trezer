package app.aegis.vault

import android.os.*
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import app.aegis.vault.nav.*
import java.io.File
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var llmClient: LlmIpcClient
    private val lockController = LockController(
        myPid = Process.myPid(),
        processKiller = { pid -> Process.killProcess(pid) },
        onCloseSharedMemory = { if (::llmClient.isInitialized) llmClient.closeActiveShm() }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        llmClient = LlmIpcClient(applicationContext) { pid -> lockController.registerLlmProcess(pid) }
        val vaultFile = File(noBackupFilesDir, "vault.bin")
        val initialRoute = StartRouteResolver.resolve(vaultFile)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    AegisRootScaffold(initialRoute, vaultFile, lockController, llmClient) { finish() }
                }
            }
        }
    }

    override fun onStop() { super.onStop(); lockController.onBackground() }
    override fun onDestroy() { if (::llmClient.isInitialized) llmClient.close(); super.onDestroy() }
}

@Composable
private fun AegisRootScaffold(
    initialRoute: StartRoute, vaultFile: File, lockController: LockController, llmClient: LlmIpcClient, onExitApp: () -> Unit
) {
    var route by remember { mutableStateOf(initialRoute) }
    var lockState by remember { mutableStateOf(lockController.currentState()) }
    var staleBanner by remember { mutableStateOf(false) }
    var openDoc by remember { mutableStateOf<VaultFileItem?>(null) }

    LaunchedEffect(lockState) {
        while (lockState != LockState.CryptoLocked) {
            delay(1_000L); lockController.onTick(SystemClock.elapsedRealtime()); lockState = lockController.currentState()
        }
    }

    when (route) {
        StartRoute.Onboarding -> {
            val phrase = remember { Mnemonic.generate(Csprng()) }
            OnboardingScreen(phrase, onCreateContainer = { words, onProgress ->
                val joined = Mnemonic.joinWords(words)
                try { FileChannelIO(vaultFile.toPath()).use { VaultInitializer.initialize(it, joined, Argon2id(), XChaCha20Poly1305(), onProgress = onProgress) } } finally { joined.fill('\u0000') }
            }, onExitApp = onExitApp, onCompleted = { route = StartRoute.Unlock })
        }
        StartRoute.Unlock -> {
            val io = remember(vaultFile) { FileChannelIO(vaultFile.toPath()) }
            val unlock = remember(io) { UnlockCoordinator(io, Argon2id(), XChaCha20Poly1305()) }
            when (lockState) {
                LockState.CryptoLocked -> { openDoc = null; UnlockScreen(unlock, onWipeRequested = { p -> VaultWiper.wipe(io, XChaCha20Poly1305(), Csprng(), onProgress = p, onDeleteFile = { io.close(); vaultFile.delete() }) }, onUnlocked = { s, _, st -> staleBanner = st; lockController.onSessionOpened(s, io, SystemClock.elapsedRealtime()); lockState = lockController.currentState() }) }
                LockState.ScreenLocked -> { val pin = remember { "000000".toCharArray() }; ScreenPinLockOverlay(pin, { lockController.onScreenPinVerified(SystemClock.elapsedRealtime()); lockState = lockController.currentState() }, { openDoc = null; lockController.cryptoLock(); lockState = lockController.currentState() }) }
                LockState.Unlocked -> {
                    val session = lockController.activeSession() ?: return
                    val files = remember(session, staleBanner) { FilesCoordinator(session, io.size(), staleBanner) }
                    val search = remember(session) { SearchCoordinator(session) }
                    val doc = openDoc
                    if (doc != null) {
                        val text = remember(doc.name) { val b = session.readFile(doc.name) ?: ByteArray(0); try { Utf8.decode(b) } finally { b.fill(0) } }
                        val editor = remember(doc.name) { EditorCoordinator(session, doc.name, doc.format, text) }
                        EditorScreen(editor, { openDoc = null; search.rebuildIndex() }, { lockController.onUserActivity(SystemClock.elapsedRealtime()) }, { pcm, cb -> llmClient.transcribePcmAndWipe(pcm, cb) })
                    } else {
                        FilesScreen(files, search, { openDoc = it }, { openDoc = null; lockController.cryptoLock(); lockState = lockController.currentState() }, { lockController.onUserActivity(SystemClock.elapsedRealtime()) })
                    }
                }
            }
        }
    }
}
