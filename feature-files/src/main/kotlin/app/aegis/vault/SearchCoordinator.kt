package app.aegis.vault

class SearchCoordinator(
    private val session: VaultSession,
    private val bm25: Bm25Index = Bm25Index()
) {
    fun rebuildIndex() {
        val entries = session.listEntries()
        val docs = ArrayList<FileDoc>(entries.size)
        for (entry in entries) {
            val bytes = session.readFile(entry.name) ?: continue
            val text = try {
                Utf8.decode(bytes)
            } catch (_: IllegalArgumentException) {
                continue
            } finally {
                bytes.fill(0)
            }
            docs.add(
                FileDoc(
                    id = entry.id.toString(),
                    name = entry.name,
                    format = RenameValidator.byteToFormat(entry.format),
                    text = text,
                    createdAt = entry.updatedAt,
                    updatedAt = entry.updatedAt
                )
            )
        }
        bm25.build(docs)
    }

    fun search(query: String, limit: Int = 20): List<SearchHit> =
        bm25.query(query, limit)

    fun onContainerLocked() {
        bm25.clear()
    }
}
