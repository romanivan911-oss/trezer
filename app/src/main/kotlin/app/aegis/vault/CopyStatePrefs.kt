package app.aegis.vault

import android.content.Context

class SharedPrefsCopyStateStore(context: Context) : CopyStateStore {
    private val prefs = context.getSharedPreferences("aegis_copy_state", Context.MODE_PRIVATE)

    override fun load(): CopyState = CopyState(
        lastCopyAt = prefs.getLong("last_copy_at", 0L),
        lastCopySeq = prefs.getLong("last_copy_seq", 0L),
        lastCopyBytes = prefs.getLong("last_copy_bytes", 0L),
        lastCopyVerified = prefs.getBoolean("last_copy_verified", false)
    )

    override fun save(state: CopyState) {
        prefs.edit()
            .putLong("last_copy_at", state.lastCopyAt)
            .putLong("last_copy_seq", state.lastCopySeq)
            .putLong("last_copy_bytes", state.lastCopyBytes)
            .putBoolean("last_copy_verified", state.lastCopyVerified)
            .apply()
    }
}
