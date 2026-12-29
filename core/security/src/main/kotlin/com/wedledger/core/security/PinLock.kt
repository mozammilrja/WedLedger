package com.wedledger.core.security

import java.nio.ByteBuffer
import java.security.MessageDigest

/** After five wrong tries every further one has to wait: 30 s, 1 min, 2 min … up to 30 min. */
object LockoutPolicy {
    const val FREE_TRIES = 5

    fun waitMillis(wrong: Int): Long =
        if (wrong < FREE_TRIES) 0 else (30_000L shl (wrong - FREE_TRIES).coerceAtMost(6)).coerceAtMost(30 * 60_000L)
}

/**
 * When the app locks again after being in the background. Times are from the clock that runs since the phone started,
 * which nobody can set back.
 */
object RelockPolicy {
    /** Picking a photo or taking a picture for the app isn't leaving it. */
    const val PICKER_GRACE_MS = 2 * 60_000L

    fun shouldLock(now: Long, leftAt: Long, lockAfterMs: Long, pickerOpenedAt: Long = 0): Boolean =
        when {
            leftAt <= 0 -> false
            pickerOpenedAt in 1..leftAt && now - leftAt < PICKER_GRACE_MS -> false
            else -> now - leftAt >= lockAfterMs
        }
}

/**
 * The app's PIN. Only a salted PBKDF2 hash is stored, and that file is wrapped by the Keystore, so it can't be tried
 * out on another machine. The count of wrong tries is written before the answer is given: stopping the app doesn't
 * reset it.
 *
 * The PIN keeps people out of the open app. It isn't what encrypts the records; that is the Keystore key of this phone.
 */
class PinLock(
    private val file: SecretFile,
    private val uptime: () -> Long,
    private val boot: () -> Long,
    private val rounds: Int = 120_000,
) {
    sealed interface Answer {
        data object Right : Answer

        data class Wrong(val triesLeft: Int) : Answer

        data class Wait(val millis: Long) : Answer
    }

    val isSet
        get() = file.exists

    @Synchronized
    fun set(pin: String) {
        require(isAcceptable(pin))
        val salt = random(16)
        store(State(rounds, salt, BackupCrypto.derive(pin.toCharArray(), salt, rounds), 0, 0, 0))
    }

    @Synchronized fun remove() = file.delete()

    /** How long to wait before the next try. A restart starts the wait again, because the clock does too. */
    @Synchronized
    fun waitLeft(): Long {
        val s = load() ?: return 0
        val wait = LockoutPolicy.waitMillis(s.wrong)
        if (wait == 0L) return 0
        if (s.boot != boot()) {
            store(s.copy(at = uptime(), boot = boot()))
            return wait
        }
        return (s.at + wait - uptime()).coerceIn(0, wait)
    }

    @Synchronized
    fun check(pin: String): Answer {
        waitLeft().let { if (it > 0) return Answer.Wait(it) }
        val s = load() ?: return Answer.Right
        store(s.copy(wrong = s.wrong + 1, at = uptime(), boot = boot()))
        if (MessageDigest.isEqual(s.hash, BackupCrypto.derive(pin.toCharArray(), s.salt, s.rounds))) {
            store(s.copy(wrong = 0, at = 0, boot = 0))
            return Answer.Right
        }
        val wait = LockoutPolicy.waitMillis(s.wrong + 1)
        return if (wait > 0) Answer.Wait(wait) else Answer.Wrong(LockoutPolicy.FREE_TRIES - s.wrong - 1)
    }

    /** After unlocking with the fingerprint or the phone's own lock. */
    @Synchronized
    fun clearTries() {
        load()?.let { if (it.wrong != 0) store(it.copy(wrong = 0, at = 0, boot = 0)) }
    }

    private data class State(
        val rounds: Int,
        val salt: ByteArray,
        val hash: ByteArray,
        val wrong: Int,
        val at: Long,
        val boot: Long,
    )

    private fun store(s: State) =
        file.write(
            ByteBuffer.allocate(4 + 16 + 32 + 4 + 8 + 8)
                .putInt(s.rounds)
                .put(s.salt)
                .put(s.hash)
                .putInt(s.wrong)
                .putLong(s.at)
                .putLong(s.boot)
                .array()
        )

    private fun load(): State? =
        file.read()?.let { b ->
            ByteBuffer.wrap(b).run { State(int, ByteArray(16).also(::get), ByteArray(32).also(::get), int, long, long) }
        }

    companion object {
        fun isAcceptable(pin: String) = pin.length in 4..8 && pin.all { it in '0'..'9' } && !isWeak(pin)

        /** 0000, 1234, 9876: the first ones anybody tries. */
        fun isWeak(pin: String) =
            pin.toSet().size == 1 ||
                pin.zipWithNext().all { (a, b) -> b - a == 1 } ||
                pin.zipWithNext().all { (a, b) -> a - b == 1 }
    }
}
