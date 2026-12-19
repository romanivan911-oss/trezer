package app.aegis.vault

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun BackupScreen(
    containerSizeBytes: Long,
    currentSeq: Long,
    copyState: CopyState,
    isCopying: Boolean,
    copiedBytes: Long,
    totalBytes: Long,
    statusMessage: String?,
    errorMessage: String?,
    onSaveCopyClick: () -> Unit,
    onBack: () -> Unit
) {
    val sizeMiB = ((containerSizeBytes + (1024L * 1024L - 1)) / (1024L * 1024L)).coerceAtLeast(16L)
    val lastCopyLabel = formatCopyAge(copyState.lastCopyAt, System.currentTimeMillis())

    TrezerGearsBackground {
        Column(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 52.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = !isCopying, onClick = onBack) { Text("← Назад", color = TrezerColors.NeonLilac, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(8.dp))
                Text("Копия контейнера", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }

            Text(
                "Файл зашифрован, копию можно хранить где угодно—без фразы бесполезна.",
                style = MaterialTheme.typography.bodyMedium, color = Color.White
            )
            Text(
                "Фраза хранится отдельно, копия не заменяет бумажную карту.",
                style = MaterialTheme.typography.bodyMedium, color = Color.White
            )
            Text(
                "Файл можно сохранить на флешку или в папку облака—содержимое остаётся зашифрованным.",
                style = MaterialTheme.typography.bodyMedium, color = Color.White,
                fontWeight = FontWeight.Medium
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Последняя копия: $lastCopyLabel", fontWeight = FontWeight.SemiBold)
                    if (copyState.hasUnbackedChanges(currentSeq)) {
                        Text(
                            "Есть изменения с прошлой копии",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Text(
                "Подсказка: сохраните в «Загрузки»—так файл виден по кабелю.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isCopying) {
                val fraction = if (totalBytes > 0L) (copiedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                val pct = (fraction * 100f).toInt()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Text("Копирование: $pct% ($copiedBytes / $totalBytes байт)", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (statusMessage != null) {
                Text(statusMessage, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
            if (errorMessage != null) {
                Text(errorMessage, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.weight(1f))

            Button(
                enabled = !isCopying,
                onClick = onSaveCopyClick,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)
            ) {
                Text("Сохранить копию · $sizeMiB МиБ", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun formatCopyAge(lastCopyAtMs: Long, nowMs: Long): String {
    if (lastCopyAtMs <= 0L) return "не делалась"
    val diffDays = ((nowMs - lastCopyAtMs).coerceAtLeast(0L)) / (24L * 60L * 60L * 1000L)
    return when {
        diffDays == 0L -> "сегодня"
        diffDays == 1L -> "1 день назад"
        diffDays in 2L..4L -> "$diffDays дня назад"
        else -> "$diffDays дней назад"
    }
}
