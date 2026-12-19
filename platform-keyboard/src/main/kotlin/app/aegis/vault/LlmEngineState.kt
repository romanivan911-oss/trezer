package app.aegis.vault

sealed interface LlmEngineState {
    object NotInstalled : LlmEngineState
    object Loading : LlmEngineState
    object Ready : LlmEngineState
    data class Unavailable(val reason: String) : LlmEngineState
}
