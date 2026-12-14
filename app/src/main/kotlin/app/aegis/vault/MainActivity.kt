package app.aegis.vault

import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import app.aegis.vault.nav.StartRoute
import app.aegis.vault.nav.StartRouteResolver
import java.io.File
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val lockController = LockController(
        myPid = Process.myPid(),
        processKiller = { pid -> Process.killProcess(pid) }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        val vaultFile = File(noBackupFilesDir, "vault.bin")
        val initialRoute = StartRouteResolver.resolve(vaultFile)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AegisRootScaffold(
                        initialRoute = initialRoute,
                        vaultFile = vaultFile,
                        lockController = lockController,
                        onExitApp = { finish() }
                    )
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        lockController.onBackground()
    }
}

@Composable
private fun AegisRootScaffold(
    initialRoute: StartRoute,
    vaultFile: File,
    lockController: LockController,
    onExitApp: () -> Unit
) {
    var route by remember { mutableStateOf(initialRoute) }
    var lockState by remember { mutableStateOf(lockController.currentState()) }
    var staleBanner by remember { mutableStateOf(false) }
    var openDoc by remember { mutableStateOf<VaultFileItem?>(null) }

    LaunchedEffect(lockState) {
        while (lockState != LockState.CryptoLocked) {
            delay(1_000L)
            lockController.onTick(SystemClock.elapsedRealtime())
            lockState = lockController.currentState()
        }
    }

    when (route) {
        StartRoute.Onboarding -> {
            val generatedPhrase = remember { Mnemonic.generate(Csprng()) }
            OnboardingScreen(
                primaryPhrase = generatedPhrase,
                onCreateContainer = { primaryWords, onProgress ->
                    val joined = Mnemonic.joinWords(primaryWords)
                    try {
                        FileChannelIO(vaultFile.toPath()).use { initIo ->
                            VaultInitializer.initialize(
                                io = initIo, primaryPass = joined, kdf = Argon2id(),
                                aead = XChaCha20Poly1305(), random = Csprng(), bucketMiB = 16,
                                onProgress = onProgress
                            )
                        }
                    } finally { joined.fill('\u0000') }
                },
                onExitApp = onExitApp,
                onCompleted = { route = StartRoute.Unlock }
            )
        }
        StartRoute.Unlock -> {
            val io = remember(vaultFile) { FileChannelIO(vaultFile.toPath()) }
            val unlockCoordinator = remember(io) { UnlockCoordinator(io = io, kdf = Argon2id(), aead = XChaCha20Poly1305()) }
            when (lockState) {
                LockState.CryptoLocked -> {
                    openDoc = null
                    UnlockScreen(
                        coordinator = unlockCoordinator,
                        onWipeRequested = { onProgress ->
                            VaultWiper.wipe(
                                io = io, aead = XChaCha20Poly1305(), random = Csprng(),
                                onProgress = onProgress, onDeleteFile = { io.close(); vaultFile.delete() }
                            )
                        },
                        onUnlocked = { session, _, stale ->
                            staleBanner = stale
                            lockController.onSessionOpened(session, io, SystemClock.elapsedRealtime())
                            lockState = lockController.currentState()
                        }
                    )
                }
                LockState.ScreenLocked -> {
                    val sessionPin = remember { "000000".toCharArray() }
                    ScreenPinLockOverlay(
                        expectedPin = sessionPin,
                        onUnlocked = { lockController.onScreenPinVerified(SystemClock.elapsedRealtime()); lockState = lockController.currentState() },
                        onCryptoLock = { openDoc = null; lockController.cryptoLock(); lockState = lockController.currentState() }
                    )
                }
                LockState.Unlocked -> {
                    val session = lockController.activeSession() ?: return
                    val filesCoordinator = remember(session, staleBanner) { FilesCoordinator(session, io.size(), staleBanner) }
                    val searchCoordinator = remember(session) { SearchCoordinator(session) }
                    val currentDoc = openDoc
                    if (currentDoc != null) {
                        val initialText = remember(currentDoc.name) {
                            val bytes = session.readFile(currentDoc.name) ?: ByteArray(0)
                            try { Utf8.decode(bytes) } finally { bytes.fill(0) }
                        }
                        val editorCoordinator = remember(currentDoc.name) {
                            EditorCoordinator(session, currentDoc.name, currentDoc.format, initialText)
                        }
                        EditorScreen(
                            coordinator = editorCoordinator,
                            onClose = { openDoc = null; searchCoordinator.rebuildIndex() },
                            onUserActivity = { lockController.onUserActivity(SystemClock.elapsedRealtime()) }
                        )
                    } else {
                        FilesScreen(
                            filesCoordinator = filesCoordinator,
                            searchCoordinator = searchCoordinator,
                            onOpenDocument = { item -> openDoc = item },
                            onLockVault = { openDoc = null; lockController.cryptoLock(); lockState = lockController.currentState() },
                            onUserActivity = { lockController.onUserActivity(SystemClock.elapsedRealtime()) }
                        )
                    }
                }
            }
        }
    }
}
