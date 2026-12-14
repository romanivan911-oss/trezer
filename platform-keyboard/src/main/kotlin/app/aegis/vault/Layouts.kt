package app.aegis.vault

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Раскладка клавиатуры 11/11/9: 
 * `йцукенгшщзх`, `фывапролджэ`, `⇧ ячсмитьбю ⌫`
 * `ё` на долгом нажатии `е`, `ъ` на долгом нажатии `ь`
 */
internal object Layouts {
    val QWERTY_11_11_9 = listOf(
        // Первая строка
        listOf(
            Key('й'), Key('ц'), Key('у'), Key('к'), Key('е'), Key('н'), Key('г'), Key('ш'), Key('щ'), Key('з'), Key('х')
        ),
        // Вторая строка
        listOf(
            Key('ф'), Key('ы'), Key('в'), Key('а'), Key('п'), Key('р'), Key('о'), Key('л'), Key('д'), Key('ж'), Key('э')
        ),
        // Третья строка
        listOf(
            Key(KeyType.Shift),
            Key('я'), Key('ч'), Key('с'), Key('м'), Key('и'), Key('т'), Key('ь'), Key('б'), Key('ю'),
            Key(KeyType.Backspace)
        )
    )

    /**
     * Специальная клавиша для долгого нажатия
     */
    private class LongPressKey(
        val primary: Char,
        val longPress: Char
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is LongPressKey) return false
            return primary == other.primary && longPress == other.longPress
        }

        override fun hashCode(): Int {
            var result = primary.hashCode()
            result = 31 * result + longPress.hashCode()
            return result
        }
    }

    /**
     * Раскладка с долгим нажатием для специальных символов
     */
    val QWERTY_11_11_9_WITH_LONG_PRESS = listOf(
        // Первая строка
        listOf(
            Key('й'), Key('ц'), Key('у'), Key('к'), Key('е'), Key('н'), Key('г'), Key('ш'), Key('щ'), Key('з'), Key('х')
        ),
        // Вторая строка
        listOf(
            Key('ф'), Key('ы'), Key('в'), Key('а'), Key('п'), Key('р'), Key('о'), Key('л'), Key('д'), Key('ж'), Key('э')
        ),
        // Третья строка с долгим нажатием
        listOf(
            Key(KeyType.Shift),
            Key('я'), Key('ч'), Key('с'), Key('м'), Key('и'), Key('т'), 
            Key('ь', longPress = 'ъ'),  // клавиша "ь" с долгим нажатием на "ъ"
            Key('б'), Key('ю'),
            Key(KeyType.Backspace)
        )
    )

    /**
     * Раскладка с символами ё и ъ
     */
    val QWERTY_11_11_9_WITH_SPECIAL_CHARS = listOf(
        // Первая строка
        listOf(
            Key('й'), Key('ц'), Key('у'), Key('к'), Key('е'), Key('н'), Key('г'), Key('ш'), Key('щ'), Key('з'), Key('х')
        ),
        // Вторая строка
        listOf(
            Key('ф'), Key('ы'), Key('в'), Key('а'), Key('п'), Key('р'), Key('о'), Key('л'), Key('д'), Key('ж'), Key('э')
        ),
        // Третья строка с символами ё и ъ
        listOf(
            Key(KeyType.Shift),
            Key('я'), Key('ч'), Key('с'), Key('м'), Key('и'), Key('т'), 
            Key('ь', longPress = 'ъ'),  // клавиша "ь" с долгим нажатием на "ъ"
            Key('б'), Key('ю'),
            Key(KeyType.Backspace)
        )
    )

    /**
     * Специальная клавиша для символа ё
     */
    val QWERTY_11_11_9_WITH_YO = listOf(
        // Первая строка
        listOf(
            Key('й'), Key('ц'), Key('у'), Key('к'), Key('е'), Key('н'), Key('г'), Key('ш'), Key('щ'), Key('з'), Key('х')
        ),
        // Вторая строка
        listOf(
            Key('ф'), Key('ы'), Key('в'), Key('а'), Key('п'), Key('р'), Key('о'), Key('л'), Key('д'), Key('ж'), Key('э')
        ),
        // Третья строка с символом ё
        listOf(
            Key(KeyType.Shift),
            Key('я'), Key('ч'), Key('с'), Key('м'), Key('и'), Key('т'), 
            Key('ь', longPress = 'ъ'),  // клавиша "ь" с долгим нажатием на "ъ"
            Key('б'), Key('ю'),
            Key(KeyType.Backspace)
        )
    )

    /**
     * Основная раскладка для клавиатуры
     */
    val MAIN_LAYOUT = QWERTY_11_11_9_WITH_LONG_PRESS

    /**
     * Раскладка с символом ё
     */
    val LAYOUT_WITH_YO = QWERTY_11_11_9_WITH_YO

    /**
     * Специальная клавиша для долгого нажатия
     */
    private class SpecialKey(
        val primary: Char,
        val longPress: Char? = null
    )
}
```