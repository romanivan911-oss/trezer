package app.aegis.vault

import java.nio.charset.StandardCharsets

/**
 * Правила валидации имён файлов.
 */
internal object NameRules {
    private const val MAX_NAME_LENGTH = 255

    /**
     * Валидирует имя файла.
     *
     * @param name имя файла
     * @return результат валидации
     */
    fun validate(name: String): Result {
        // Проверка на пустое имя
        if (name.isEmpty()) {
            return Result.Error("Имя файла не может быть пустым")
        }

        // Проверка на имя из одних точек
        if (name.all { it == '.' }) {
            return Result.Error("Имя файла не может состоять только из точек")
        }

        // Проверка длины имени в байтах UTF-8
        val utf8Bytes = name.toByteArray(StandardCharsets.UTF_8)
        if (utf8Bytes.size > MAX_NAME_LENGTH) {
            return Result.Error("Имя файла превышает максимальную длину в $MAX_NAME_LENGTH байт")
        }

        // Проверка на запрещённые символы
        for (c in name) {
            // Запрет символов управления (< '\u0020')
            if (c < '\u0020') {
                return Result.Error("Имя файла содержит управляющий символ")
            }

            // Запрет на слэши и точки
            if (c == '/' || c == '\\' || c == '.') {
                // Проверка, что точка не является частью ".."
                if (c == '.' && name.length >= 2) {
                    val index = name.indexOf('.')
                    if (index != -1 && index + 1 < name.length && name[index + 1] == '.') {
                        return Result.Error("Имя файла содержит '..'")
                    }
                } else if (c == '/') {
                    return Result.Error("Имя файла содержит запрещённый символ '/'")
                } else if (c == '\\') {
                    return Result.Error("Имя файла содержит запрещённый символ '\\'")
                }
            }
        }

        // Проверка на последовательность ".."
        if (".." in name) {
            return Result.Error("Имя файла содержит '..'")
        }

        return Result.Ok
    }

    /**
     * Результат валидации.
     */
    sealed class Result {
        object Ok : Result()
        data class Error(val message: String) : Result()
    }
}
