package app.aegis.vault

import java.io.Closeable

sealed interface LockState {
    object CryptoLocked : LockState
    object ScreenLocked : LockState
    object Unlocked : LockState
}

fun interface ProcessKiller {
    fun killProcess(pid: Int)
}

class LockController(
    private val myPid: Int,
    private val processKiller: ProcessKiller,
    private val onClearSearchIndex: () -> Unit = {},
    private val onCloseSharedMemory: () -> Unit = {},
    private val screenIdleTimeoutMs: Long = 15_000L,
    private val sessionTtlMs: Long = 300_000L
) {
    private var session: VaultSession? = null
    private var ioCloser: Closeable? = null
    private var llmPid: Int? = null

    private var state: LockState = LockState.CryptoLocked
    private var isForeground: Boolean = true
    private var lastActivityMs: Long = 0L
    private var sessionStartMs: Long = 0L

    fun currentState(): LockState = state
    fun activeSession(): VaultSession? = session

    fun registerLlmProcess(pid: Int?) {
        llmPid = pid
    }

    fun onSessionOpened(newSession: VaultSession, closer: Closeable?, nowMs: Long) {
        session = newSession
        ioCloser = closer
        isForeground = true
        lastActivityMs = nowMs
        sessionStartMs = nowMs
        state = LockState.Unlocked
    }

    fun onUserActivity(nowMs: Long) {
        if (state == LockState.Unlocked && isForeground) {
            lastActivityMs = nowMs
        }
    }

    fun onScreenPinVerified(nowMs: Long) {
        if (session != null && state == LockState.ScreenLocked) {
            lastActivityMs = nowMs
            state = LockState.Unlocked
        }
    }

    fun onTick(nowMs: Long) {
        if (session == null || !isForeground) return
        if (nowMs - sessionStartMs >= sessionTtlMs) {
            cryptoLock()
            return
        }
        if (state == LockState.Unlocked && nowMs - lastActivityMs >= screenIdleTimeoutMs) {
            state = LockState.ScreenLocked
        }
    }

    fun onBackground() {
        isForeground = false
        cryptoLock()
    }

    fun onScreenOff() {
        cryptoLock()
    }

    fun onWipeCompleted() {
        cryptoLock()
    }

    fun cryptoLock() {
        val active = session
        session = null
        active?.close()

        val closer = ioCloser
        ioCloser = null
        runCatching { closer?.close() }

        onClearSearchIndex()
        onCloseSharedMemory()

        val targetPid = llmPid
        llmPid = null
        if (targetPid != null && targetPid != myPid) {
            processKiller.killProcess(targetPid)
        }

        sessionStartMs = 0L
        lastActivityMs = 0L
        state = LockState.CryptoLocked
    }
}
