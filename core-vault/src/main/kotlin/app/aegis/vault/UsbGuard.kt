package app.aegis.vault

/**
 * P1-6. Решающая функция для ACTION_USB_STATE: блокировать ли сессию.
 * Только режимы передачи данных (mtp / ptp / adb / rndis). Зарядка сессию не трогает.
 */
object UsbGuard {
    val DATA_KEYS = listOf("mtp", "ptp", "adb", "rndis")

    fun shouldLock(extras: Map<String, Boolean>): Boolean = DATA_KEYS.any { extras[it] == true }

    /** ADB включён в «Для разработчиков» — отдельный признак, сам по себе ещё не передача данных. */
    fun isAdbEnabled(globalAdbEnabled: Int): Boolean = globalAdbEnabled != 0
}
