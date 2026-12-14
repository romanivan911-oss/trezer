package app.aegis.vault

import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
                onCreateContainer = { _, onProgress ->
                    onProgress(25)
                    Vault.create(vaultFile, ByteArray(0), Csprng())
                    onProgress(100)
                },
                onExitApp = onExitApp,
                onCompleted = { route = StartRoute.Unlock }
            )
        }
        StartRoute.Unlock -> {
            val io = remember(vaultFile) { FileChannelIO(vaultFile.toPath()) }
            val unlockCoordinator = remember(io) {
                UnlockCoordinator(io = io, kdf = Argon2id(), aead = XChaCha20Poly1305())
            }
            when (lockState) {
                LockState.CryptoLocked -> {
                    UnlockScreen(
                        coordinator = unlockCoordinator,
                        onWipeRequested = { onProgress ->
                            VaultWiper.wipe(
                                io = io,
                                aead = XChaCha20Poly1305(),
                                random = Csprng(),
                                onProgress = onProgress,
                                onDeleteFile = { io.close(); vaultFile.delete() }
                            )
                        },
                        onUnlocked = { session, _, _ ->
                            lockController.onSessionOpened(session, io, SystemClock.elapsedRealtime())
                            lockState = lockController.currentState()
                        }
                    )
                }
                LockState.ScreenLocked -> {
                    val sessionPin = remember { "000000".toCharArray() }
                    ScreenPinLockOverlay(
                        expectedPin = sessionPin,
                        onUnlocked = {
                            lockController.onScreenPinVerified(SystemClock.elapsedRealtime())
                            lockState = lockController.currentState()
                        },
                        onCryptoLock = {
                            lockController.cryptoLock()
                            lockState = lockController.currentState()
                        }
                    )
                }
                LockState.Unlocked -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Хранилище открыто")
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = {
                            lockController.cryptoLock()
                            lockState = lockController.currentState()
                        }) { Text("Заблокировать") }
                    }
                }
            }
        }
    }
}
