package app.aegis.vault

sealed interface UnlockOutcome {
    data class Opened(val session: VaultSession, val seq: Long, val stale: Boolean) : UnlockOutcome
    object InvalidPhrase : UnlockOutcome
    object CorruptContainer : UnlockOutcome
    object DuressTriggered : UnlockOutcome
    object AlreadyWiped : UnlockOutcome
}
