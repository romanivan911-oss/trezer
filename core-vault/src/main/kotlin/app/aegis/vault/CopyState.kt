package app.aegis.vault

data class CopyState(
    val lastCopyAt: Long = 0L,
    val lastCopySeq: Long = 0L,
    val lastCopyBytes: Long = 0L,
    val lastCopyVerified: Boolean = false
) {
    fun hasUnbackedChanges(currentSeq: Long): Boolean = currentSeq > lastCopySeq
}

interface CopyStateStore {
    fun load(): CopyState
    fun save(state: CopyState)
}

class InMemoryCopyStateStore(private var current: CopyState = CopyState()) : CopyStateStore {
    override fun load(): CopyState = current
    override fun save(state: CopyState) {
        current = state
    }
}
