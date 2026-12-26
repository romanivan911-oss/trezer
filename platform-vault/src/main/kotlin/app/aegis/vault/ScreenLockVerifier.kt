package app.aegis.vault

import java.security.MessageDigest

/**
 * Шаги 18В.1, 18В.3, 18В.5, 18В.11, 18В.13:
 * Верификатор 6-значного экранного PIN живёт исключительно в RAM,
 * не пишется в файл контейнера, умирает вместе с DEK при lockNow,
 * отклоняет тривиальные PIN до Argon2id и блокирует сессию после 10 неверных попыток.
 */
class ScreenLockVerifier(
    private val kdf: Argon2 = Argon2id(),
    private val random: RandomSource = Csprng(),
    private val params: Argon2Params = Argon2Params(mKib = 65_536, t = 3, p = 1)
) {
    companion object {
        const val MAX_FAILED_ATTEMPTS = 10

        fun isTrivialPin(pin: CharArray): Boolean {
            if (pin.size != 6) return true
            if (pin.any { it !in '0'..'9' }) return true
            // 1. Все 6 цифр одинаковые (000000, 111111, ...)
            if (pin.all { it == pin[0] }) return true
            // 2. Повтор пары цифр трижды (121212, 343434, ...)
            if (pin[0] == pin[2] && pin[2] == pin[4] && pin[1] == pin[3] && pin[3] == pin[5]) return true
            // 3. Повтор тройки цифр дважды (123123, 456456, ...)
            if (pin[0] == pin[3] && pin[1] == pin[4] && pin[2] == pin[5]) return true
            // 4. Монотонная арифметическая последовательность (+1 или -1 на каждом шаге: 123456, 654321, ...)
            val step = pin[1].code - pin[0].code
            if (step == 1 || step == -1) {
                var seq = true
                for (i in 2 until 6) {
                    if (pin[i].code - pin[i - 1].code != step) {
                        seq = false
                        break
                    }
                }
                if (seq) return true
            }
            return false
        }
    }

    private var salt: ByteArray? = null
    private var tag: ByteArray? = null
    private var failedAttempts: Int = 0

    @Synchronized
    fun isConfigured(): Boolean = salt != null && tag != null

    @Synchronized
    fun failedCount(): Int = failedAttempts

    /**
     * Устанавливает новый 6-значный PIN только в RAM.
     * Возвращает false, если PIN тривиальный (отклоняется до Argon2id).
     */
    @Synchronized
    fun setPin(newPin: CharArray): Boolean {
        if (isTrivialPin(newPin)) return false
        wipeInternal()
        val newSalt = random.bytes(32)
        val newTag = kdf.derive(newPin, newSalt, params)
        salt = newSalt
        tag = newTag
        failedAttempts = 0
        return true
    }

    /** P0-1: экспорт верификатора (соль + Argon2id-тег) в настройки контейнера. PIN не экспортируется. */
    @Synchronized
    fun exportVerifier(): String? {
        val s = salt ?: return null
        val g = tag ?: return null
        return PinVerifier.format(s, g)
    }

    /** P0-1: восстановление верификатора из настроек без повторного Argon2id. */
    @Synchronized
    fun restoreVerifier(encoded: String): Boolean {
        val parsed = PinVerifier.parse(encoded) ?: return false
        wipeInternal()
        salt = parsed.first
        tag = parsed.second
        failedAttempts = 0
        return true
    }

    sealed interface VerifyOutcome {
        object Valid : VerifyOutcome
        data class Invalid(val attemptsLeft: Int) : VerifyOutcome
        object TooManyAttemptsLocked : VerifyOutcome
        object NotConfigured : VerifyOutcome
    }

    @Synchronized
    fun verify(candidatePin: CharArray): VerifyOutcome {
        val curSalt = salt
        val curTag = tag
        if (curSalt == null || curTag == null) return VerifyOutcome.NotConfigured
        if (candidatePin.size != 6) {
            failedAttempts++
            return if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                wipeInternal()
                VerifyOutcome.TooManyAttemptsLocked
            } else {
                VerifyOutcome.Invalid(MAX_FAILED_ATTEMPTS - failedAttempts)
            }
        }
        val computed = kdf.derive(candidatePin, curSalt, params)
        val ok = try {
            MessageDigest.isEqual(computed, curTag)
        } finally {
            computed.fill(0)
        }
        return if (ok) {
            failedAttempts = 0
            VerifyOutcome.Valid
        } else {
            failedAttempts++
            if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                wipeInternal()
                VerifyOutcome.TooManyAttemptsLocked
            } else {
                VerifyOutcome.Invalid(MAX_FAILED_ATTEMPTS - failedAttempts)
            }
        }
    }

    @Synchronized
    fun wipe() {
        wipeInternal()
    }

    private fun wipeInternal() {
        salt?.fill(0)
        tag?.fill(0)
        salt = null
        tag = null
        failedAttempts = 0
    }
}

/**
 * Шаг 18В.11: держатель верификатора уровня приложения, переживающий пересоздание Activity
 * внутри 180-секундного окна и стираемый вместе с DEK при lockNow.
 */
object AppScreenLockHolder {
    private var instance: ScreenLockVerifier? = null

    @Synchronized
    fun getOrCreate(): ScreenLockVerifier {
        val cur = instance
        if (cur != null) return cur
        val created = ScreenLockVerifier()
        instance = created
        return created
    }

    @Synchronized
    fun wipeIfInitialized() {
        instance?.wipe()
    }
}
