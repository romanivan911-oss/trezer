package app.aegis.vault

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.aegis.vault.nav.StartRoute
import app.aegis.vault.nav.StartRouteResolver
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        val vaultFile = File(noBackupFilesDir, "vault.bin")
        val initialRoute = StartRouteResolver.resolve(vaultFile)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AegisRootScaffold(
                        initialRoute = initialRoute,
                        vaultFile = vaultFile,
                        onExitApp = { finish() }
                    )
                }
            }
        }
    }
}

@Composable
private fun AegisRootScaffold(
    initialRoute: StartRoute,
    vaultFile: File,
    onExitApp: () -> Unit
) {
    var route by remember { mutableStateOf(initialRoute) }

    when (route) {
        StartRoute.Onboarding -> {
            val generatedPhrase = remember { Mnemonic.generate(Csprng()) }
            OnboardingScreen(
                primaryPhrase = generatedPhrase,
                onCreateContainer = { _, onProgress ->
                    onProgress(25)
                    val rng = Csprng()
                    Vault.create(vaultFile, ByteArray(0), rng)
                    onProgress(100)
                },
                onExitApp = onExitApp,
                onCompleted = { route = StartRoute.Unlock }
            )
        }
        StartRoute.Unlock -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = "Aegis Vault — Разблокировка")
            }
        }
    }
}
