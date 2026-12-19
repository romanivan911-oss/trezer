package app.aegis.vault

import android.app.Application
import app.aegis.vault.diagnostics.DiagnosticLog

class TrezerApplication : Application() {
    override fun onCreate() { super.onCreate(); DiagnosticLog.initialize(this) }
}
