package app.aegis.vault.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import app.aegis.vault.LockController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun StartRoute(
    navController: NavHostController,
    lockController: LockController
) {
    var startDestination by remember { mutableStateOf<Int?>(null) }
    
    LaunchedEffect(Unit) {
        val destination = checkVaultStatus()
        startDestination = destination
    }
    
    if (startDestination != null) {
        when (startDestination) {
            R.id.onboarding -> navController.navigate(R.id.onboarding)
            R.id.unlock -> navController.navigate(R.id.unlock)
            else -> navController.navigate(R.id.onboarding)
        }
    }
}

private suspend fun checkVaultStatus(): Int {
    return withContext(Dispatchers.IO) {
        try {
            // Используем правильный путь к файлу контейнера
            val vaultFile = File("vault.vault")
            if (!vaultFile.exists()) {
                return@withContext R.id.onboarding
            }
            
            // Проверяем заголовок файла
            val isValid = validateHeader(vaultFile)
            if (isValid) {
                R.id.unlock
            } else {
                R.id.onboarding
            }
        } catch (e: Exception) {
            R.id.onboarding
        }
    }
}

private fun validateHeader(file: File): Boolean {
    return try {
        // Читаем первые 8192 байта заголовка
        val header = file.readBytes().take(8192)
        
        // Проверяем MAGIC "OBRG" (4 байта в начале)
        if (header.size >= 4) {
            // Преобразуем первые 4 байта в строку для проверки MAGIC
            val magicBytes = header.sliceArray(0..3)
            val magicString = String(magicBytes)
            
            // Проверяем, что MAGIC равен "OBRG"
            magicString == "OBRG"
        } else {
            false
        }
    } catch (e: Exception) {
        false
    }
}
```