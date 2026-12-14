package app.aegis.vault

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
     * Основная раскладка для клавиатуры
     */
    val MAIN_LAYOUT = QWERTY_11_11_9_WITH_LONG_PRESS
}
```