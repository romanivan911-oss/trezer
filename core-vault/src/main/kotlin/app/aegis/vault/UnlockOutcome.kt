package app.aegis.vault

sealed interface UnlockOutcome {
    data class Opened(val session: VaultSession, val seq: Long, val stale: Boolean) : UnlockOutcome
    object InvalidPhrase : UnlockOutcome
    object CorruptContainer : UnlockOutcome
    object DuressTriggered : UnlockOutcome
    object AlreadyWiped : UnlockOutcome
    /** P0-2: ключ/оборудование Keystore недоступны — это НЕ «неверная фраза». */
    object KeystoreUnavailable : UnlockOutcome
}
