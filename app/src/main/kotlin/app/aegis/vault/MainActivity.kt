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
import androidx.compose.runtime.Composable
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
        val startRoute = StartRouteResolver.resolve(vaultFile)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AegisRootScaffold(startRoute)
                }
            }
        }
    }
}

@Composable
private fun AegisRootScaffold(startRoute: StartRoute) {
    val label = when (startRoute) {
        StartRoute.Onboarding -> "Aegis Vault — Первый запуск"
        StartRoute.Unlock -> "Aegis Vault — Разблокировка"
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = label)
    }
}
