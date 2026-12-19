package app.aegis.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun WelcomeScreen(onStartCreate: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(TrezerColors.Background).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 20.dp).padding(top = 24.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Трейзер", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = TrezerColors.TextPrimary)
            Text("Автономное зашифрованное хранилище", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TrezerColors.TextCaption)
            Spacer(Modifier.height(4.dp))
            Text("Всё, что вы напишете, лежит в одном зашифрованном файле на этом телефоне. Ни аккаунта, ни сервера, ни синхронизации: у приложения нет разрешения на интернет, и оно его не запрашивает. Единственное разрешение—микрофон, для диктовки голосом.", fontSize = 15.sp, lineHeight = 21.sp, color = TrezerColors.TextPrimary)
            Text("Ключ не хранится нигде. Он выводится из фразы из семи слов, которую вы получите на следующем шаге. Фраза существует только на бумаге, которую вы запишете или напечатаете: в приложении её нет, и мы не сможем её восстановить.", fontSize = 15.sp, lineHeight = 21.sp, color = TrezerColors.TextPrimary)
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Если фраза потеряна, контейнер не открыть ничем. ") }
                    append("Восстановления нет—это не упущение, а условие, при котором шифрование вообще имеет смысл. Семь слов—это 84 бита: перебрать их нереально, а угадать невозможно.")
                },
                fontSize = 15.sp, lineHeight = 21.sp, color = TrezerColors.TextPrimary, modifier = Modifier.padding(vertical = 4.dp)
            )
            Text("Данные шифруются XChaCha20-Poly1305, ключ выводится из фразы через Argon2id. Прочность всей схемы равна прочности вашей фразы и вашей привычке запирать телефон.", fontSize = 15.sp, lineHeight = 21.sp, color = TrezerColors.TextPrimary)
            Text("Чего приложение не делает: не отправляет ничего в сеть, не показывает превью заметок в «недавних», не допускает скриншотов, не хранит копий в облаке и не просит аккаунт.", fontSize = 15.sp, lineHeight = 21.sp, color = TrezerColors.TextPrimary)
            Text("Что дальше: вы получите фразу, проверите семь слов из неё и создадите хранилище. Около минуты.", fontSize = 15.sp, lineHeight = 21.sp, color = TrezerColors.TextPrimary)
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrezerPrimaryButton(text = "Создать хранилище", onClick = onStartCreate)
            Text("Фраза будет показана один раз. Запишите её или распечатайте карту", fontSize = 13.sp, color = TrezerColors.TextCaption, textAlign = TextAlign.Center)
        }
    }
}
