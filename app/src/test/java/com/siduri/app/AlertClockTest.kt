package com.siduri.app

import com.siduri.app.reader.AlertClock
import com.siduri.app.reader.AlertClock.Cmd
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertClockTest {
    private fun run(c: AlertClock, from: Long, to: Long, pokes: Set<Long> = emptySet()): List<Pair<Long, Cmd>> {
        val out = mutableListOf<Pair<Long, Cmd>>()
        var t = from
        while (t <= to) {
            if (t in pokes) c.poke(t)
            val cmd = c.step(t)
            if (cmd != Cmd.NONE) out += t to cmd
            t += 500
        }
        return out
    }

    @Test fun repeatsWithoutResponse() {
        val c = AlertClock(idleMs = 60_000, buzzMs = 5_000, now = 0)
        val ev = run(c, 0, 200_000)
        // 60s idle, 5s buzz, then again 60s later: start at 60s, 125s, 190s
        assertEquals(listOf(60_000L to Cmd.START, 65_000L to Cmd.STOP, 125_000L to Cmd.START, 130_000L to Cmd.STOP,
            190_000L to Cmd.START, 195_000L to Cmd.STOP), ev)
    }

    @Test fun repeatsAfterResponse() {
        val c = AlertClock(idleMs = 60_000, buzzMs = 5_000, now = 0)
        val ev = run(c, 0, 200_000, pokes = setOf(62_000L))
        assertEquals(listOf(60_000L to Cmd.START, 62_000L to Cmd.STOP, 122_000L to Cmd.START, 127_000L to Cmd.STOP,
            187_000L to Cmd.START, 192_000L to Cmd.STOP), ev)
    }
}
