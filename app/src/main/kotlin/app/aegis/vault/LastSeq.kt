package app.aegis.vault

interface SeqStore {
    fun getLastSeenSeq(vaultId: String): Long
    fun updateLastSeenSeq(vaultId: String, seq: Long)
}

class InMemorySeqStore : SeqStore {
    private val map = HashMap<String, Long>()

    override fun getLastSeenSeq(vaultId: String): Long = map[vaultId] ?: 0L

    override fun updateLastSeenSeq(vaultId: String, seq: Long) {
        val prev = map[vaultId] ?: 0L
        if (seq > prev) {
            map[vaultId] = seq
        }
    }
}
