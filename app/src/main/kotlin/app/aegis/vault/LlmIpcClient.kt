package app.aegis.vault

import android.content.*
import android.os.*
import app.aegis.vault.audio.SharedMemoryPcmHolder
import app.aegis.vault.llm.GemmaService
import java.io.Closeable

class LlmIpcClient(
    private val context: Context,
    private val onRemotePid: (Int?) -> Unit
) : Closeable {
    private var serviceMessenger: Messenger? = null
    private var activeShm: SharedMemoryPcmHolder? = null
    private var pendingCallback: ((String) -> Unit)? = null
    private var bound = false

    private val replyMessenger = Messenger(object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                GemmaService.MSG_PING_PID -> onRemotePid(msg.data?.getInt(GemmaService.KEY_PID))
                GemmaService.MSG_TRANSCRIBE -> {
                    val text = msg.data?.getString(GemmaService.KEY_TEXT).orEmpty()
                    closeActiveShm()
                    val cb = pendingCallback; pendingCallback = null; cb?.invoke(text)
                }
            }
        }
    })

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            serviceMessenger = Messenger(service)
            runCatching { serviceMessenger?.send(Message.obtain(null, GemmaService.MSG_PING_PID).apply { replyTo = replyMessenger }) }
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            serviceMessenger = null; onRemotePid(null); closeActiveShm()
        }
    }

    fun ensureBound() {
        if (!bound) bound = context.bindService(Intent(context, GemmaService::class.java), connection, Context.BIND_AUTO_CREATE)
    }

    fun transcribePcmAndWipe(pcmBytes: ByteArray, onResult: (String) -> Unit) {
        closeActiveShm()
        val holder = SharedMemoryPcmHolder.fromPcmAndWipeSource(pcmBytes)
        activeShm = holder; pendingCallback = onResult; ensureBound()
        val remote = serviceMessenger ?: run { closeActiveShm(); pendingCallback = null; onResult(""); return }
        val msg = Message.obtain(null, GemmaService.MSG_TRANSCRIBE).apply {
            replyTo = replyMessenger
            data = Bundle().apply { putParcelable("shm", holder.sharedMemory); putInt("len", holder.lengthBytes) }
        }
        runCatching { remote.send(msg) }.onFailure { closeActiveShm(); pendingCallback = null; onResult("") }
    }

    fun closeActiveShm() { val s = activeShm; activeShm = null; s?.close() }

    override fun close() {
        closeActiveShm(); pendingCallback = null
        if (bound) { runCatching { context.unbindService(connection) }; bound = false }
        serviceMessenger = null; onRemotePid(null)
    }
}
