package app.aegis.vault

/**
 * Интерфейс для операций ввода-вывода чанков.
 */
interface ChunkIO {
    /**
     * Читает чанк по индексу.
     *
     * @param i индекс чанка
     * @return содержимое чанка
     */
    fun readChunk(i: Int): ByteArray

    /**
     * Записывает данные в чанк.
     *
     * @param i индекс чанка
     * @param b данные для записи
     */
    fun writeChunk(i: Int, b: ByteArray)

    /**
     * Синхронизирует все несохраненные изменения на диск.
     */
    fun fsync()

    /**
     * Возвращает размер контейнера в байтах.
     *
     * @return размер контейнера
     */
    fun size(): Long
}
