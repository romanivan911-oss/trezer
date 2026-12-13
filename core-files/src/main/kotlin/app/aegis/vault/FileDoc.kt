package app.aegis.vault

/**
 * Документ в файловом хранилище.
 *
 * @property id идентификатор документа
 * @property name имя файла
 * @property format формат файла
 * @property text содержимое файла
 * @property createdAt дата создания
 * @property updatedAt дата последнего обновления
 */
data class FileDoc(
    val id: String,
    val name: String,
    val format: Format,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * Формат файла.
 */
enum class Format {
    TXT,
    MD
}
