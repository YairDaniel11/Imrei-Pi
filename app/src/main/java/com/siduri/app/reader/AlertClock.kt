package com.siduri.app.reader

/**
 * שמירת ערנות as a plain state machine, so it can be tested without a device.
 * [step] is called often (every ~half second); it says when to start and stop vibrating.
 * After each alert, answered or not, counting starts again, so it repeats for the whole prayer.
 */
class AlertClock(private val idleMs: Long, private val buzzMs: Long, now: Long) {
    enum class Cmd { NONE, START, STOP }

    var lastActive = now
        private set
    private var buzzStart = -1L
    val buzzing get() = buzzStart >= 0

    fun poke(now: Long) { lastActive = now }

    fun step(now: Long): Cmd {
        if (!buzzing) {
            if (now - lastActive >= idleMs) { buzzStart = now; return Cmd.START }
            return Cmd.NONE
        }
        if (lastActive > buzzStart || now - buzzStart >= buzzMs) {
            buzzStart = -1L
            lastActive = maxOf(lastActive, now)  // count again from now
            return Cmd.STOP
        }
        return Cmd.NONE
    }
}
