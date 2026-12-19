package app.aegis.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun VaultTextField(
    text: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    focused: Boolean = true,
    error: Boolean = false,
    fontSize: Int = 18
) {
    val borderColor = when {
        error -> TrezerColors.ErrorRed
        focused -> TrezerColors.TextPrimary
        else -> TrezerColors.ProgressTrack
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(TrezerColors.Background)
            .border(if (focused || error) 2.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val shown = when {
            text.isNotEmpty() && focused -> "$text|"
            text.isNotEmpty() -> text
            focused -> "|"
            else -> placeholder
        }
        Text(
            text = shown,
            fontSize = fontSize.sp,
            fontFamily = FontFamily.Monospace,
            color = if (text.isEmpty() && !focused) TrezerColors.TextCaption else TrezerColors.TextPrimary,
            maxLines = 1
        )
    }
}
