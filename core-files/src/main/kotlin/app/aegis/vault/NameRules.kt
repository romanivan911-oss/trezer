package app.aegis.vault

import java.nio.charset.StandardCharsets

internal object NameRules {
    private const val MAX_NAME_LENGTH = 255

    fun validate(name: String) {
        if (name.isEmpty()) {
            throw IllegalArgumentException("мя файла не может быть пустым")
        }
        if (name.all { it == '.' }) {
            throw IllegalArgumentException("мя файла не может состоять только из точек")
        }
        val utf8Bytes = name.toByteArray(StandardCharsets.UTF_8)
        if (utf8Bytes.size > MAX_NAME_LENGTH) {
            throw IllegalArgumentException("мя файла превышает максимальную длину в $MAX_NAME_LENGTH байт")
        }
        for (c in name) {
            if (c.code < 0x20 || c.code == 0x7F) {
                throw IllegalArgumentException("мя файла содержит управляющий символ")
            }
            if (c == '/' || c == '\\') {
                throw IllegalArgumentException("мя файла содержит запрещённый символ")
            }
        }
        if (".." in name) {
            throw IllegalArgumentException("мя файла содержит '..'")
        }
    }
}
