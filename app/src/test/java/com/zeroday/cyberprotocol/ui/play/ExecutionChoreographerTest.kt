package com.zeroday.cyberprotocol.ui.play

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ExecutionChoreographerTest {
    /** Tutorial 1 solved: two steps, take the cell, two more steps, open the exit. */
    private val tutorial1 = listOf(
        "move:1:2", "move:2:2", "collect_energy", "move:3:2", "move:4:2", "open_exit"
    )

    private fun build(timeline: List<String> = tutorial1, completed: Boolean = true, speed: Float = 1f) =
        ExecutionChoreographer.build(timeline, 0, 2, completed, speed = speed)

    @Test
    fun beatsFollowTheTimelineInOrder() {
        val kinds = build().beats.map { it.kind }
        assertEquals(
            listOf(
                BeatKind.WALK, BeatKind.WALK, BeatKind.INTERACT, BeatKind.WALK, BeatKind.WALK,
                BeatKind.INTERACT, BeatKind.SUCCESS
            ),
            kinds
        )
    }

    @Test
    fun consecutiveWalksAreContiguousSoTheGaitNeverStutters() {
        val walks = build().beats.take(2)
        assertEquals(walks[0].endMs, walks[1].startMs)
        assertEquals(PlaybackTiming.STEP, walks[0].durationMs)
    }

    @Test
    fun otherBeatsAreSeparatedByAShortGap() {
        val beats = build().beats
        assertEquals(beats[1].endMs + PlaybackTiming.GAP, beats[2].startMs)
        assertEquals(beats[2].endMs + PlaybackTiming.GAP, beats[3].startMs)
    }

    @Test
    fun theWorldReactsAtTheImpactNotAtTheEndOfTheAnimation() {
        val c = build()
        val interact = c.beats[2]
        val before = ExecutionChoreographer.stateAt(c, interact.startMs + interact.impactMs - 1, 0, 2)
        val after = ExecutionChoreographer.stateAt(c, interact.startMs + interact.impactMs + 1, 0, 2)
        assertFalse(before.energyCollected)
        assertTrue(after.energyCollected)
        assertEquals("interact", after.action) // the robot is still finishing its animation
        assertEquals("collect", after.effect)
    }

    @Test
    fun theRobotWaitsForTheDoorToFinishOpening() {
        val c = ExecutionChoreographer.build(listOf("open_door", "move:1:2"), 0, 2, completed = false)
        val interact = c.beats[0]
        val walk = c.beats[1]
        val doorFullyOpen = interact.startMs + interact.impactMs + PlaybackTiming.DOOR_OPEN
        assertTrue(walk.startMs >= doorFullyOpen)
        assertEquals(1f, ExecutionChoreographer.stateAt(c, walk.startMs, 0, 2).doorOpen, 0.001f)
    }

    @Test
    fun doorOpensSmoothlyFromTheImpact() {
        val c = ExecutionChoreographer.build(listOf("open_exit"), 4, 2, completed = true)
        val i = c.beats[0]
        val t0 = i.startMs + i.impactMs
        assertEquals(0f, ExecutionChoreographer.stateAt(c, t0 - 1, 4, 2).doorOpen, 0f)
        val half = ExecutionChoreographer.stateAt(c, t0 + PlaybackTiming.DOOR_OPEN / 2, 4, 2).doorOpen
        assertTrue(half > 0.4f && half < 0.6f)
        assertEquals(1f, ExecutionChoreographer.stateAt(c, t0 + PlaybackTiming.DOOR_OPEN + 10, 4, 2).doorOpen, 0.001f)
    }

    @Test
    fun scanReadoutAppearsMidAnimationAndFades() {
        val c = ExecutionChoreographer.build(listOf("scan:42", "move:1:2"), 0, 2, completed = false)
        val scan = c.beats[0]
        assertEquals(-1, ExecutionChoreographer.stateAt(c, scan.startMs + 100, 0, 2).scanReading)
        val shown = ExecutionChoreographer.stateAt(c, scan.startMs + PlaybackTiming.SCAN_READOUT_AT + 50, 0, 2)
        assertEquals(42, shown.scanReading)
        assertEquals("scan", shown.action)
        assertEquals(-1, ExecutionChoreographer.stateAt(c, scan.startMs + PlaybackTiming.SCAN_READOUT_AT + PlaybackTiming.SCAN_READOUT_HOLD + 50, 0, 2).scanReading)
    }

    @Test
    fun theRobotMovesContinuouslyAtOneTilePerStep() {
        val c = build()
        var previous = ExecutionChoreographer.stateAt(c, 0, 0, 2)
        val maxPerMs = 1f / PlaybackTiming.STEP * 1.01f
        for (t in 1..c.totalMs) {
            val state = ExecutionChoreographer.stateAt(c, t, 0, 2)
            val jump = abs(state.col - previous.col) + abs(state.row - previous.row)
            assertTrue("jump of $jump at $t ms", jump <= maxPerMs)
            previous = state
        }
        assertEquals(4f, previous.col, 0.001f)
    }

    @Test
    fun theRobotIdlesBeforeTheFirstCommandAndAfterTheLast() {
        val c = build()
        assertEquals("idle", ExecutionChoreographer.stateAt(c, 10, 0, 2).action)
        assertEquals(0f, ExecutionChoreographer.stateAt(c, 10, 0, 2).col, 0f)
        val end = ExecutionChoreographer.stateAt(c, c.totalMs + 50, 0, 2)
        assertTrue(end.finished)
        assertEquals(4f, end.col, 0f)
    }

    @Test
    fun successBeatClosesACompletedRun() {
        val c = build()
        assertEquals(BeatKind.SUCCESS, c.beats.last().kind)
        assertEquals("success", ExecutionChoreographer.stateAt(c, c.beats.last().startMs + 10, 0, 2).effect)
    }

    @Test
    fun failureShowsDamageAndNeverSuccess() {
        val c = ExecutionChoreographer.build(listOf("move:1:2", "fail:hazard"), 0, 2, completed = false, failure = "hazard")
        assertTrue(c.beats.none { it.kind == BeatKind.SUCCESS })
        val fail = c.beats.last()
        assertEquals(BeatKind.FAIL, fail.kind)
        val during = ExecutionChoreographer.stateAt(c, fail.startMs + 100, 0, 2)
        assertEquals("damaged", during.action)
        assertEquals("fail", during.effect)
    }

    @Test
    fun speedScalesEveryTiming() {
        val normal = build()
        val fast = build(speed = 2f)
        assertTrue(abs(normal.totalMs / 2 - fast.totalMs) <= normal.beats.size + 2)
        assertEquals(PlaybackTiming.STEP / 2, fast.beats[0].durationMs)
        val slow = build(speed = 0.5f)
        assertEquals(PlaybackTiming.STEP * 2, slow.beats[0].durationMs)
    }

    @Test
    fun unknownTokensAreIgnored() {
        val c = ExecutionChoreographer.build(listOf("door_open", "weird:token", "move:1:2"), 0, 2, completed = false)
        assertEquals(1, c.beats.size)
        assertEquals(BeatKind.WALK, c.beats[0].kind)
    }

    @Test
    fun emptyTimelineProducesAnIdleReplay() {
        val c = ExecutionChoreographer.build(emptyList(), 0, 2, completed = false)
        assertTrue(c.beats.isEmpty())
        val s = ExecutionChoreographer.stateAt(c, 100, 0, 2)
        assertEquals("idle", s.action)
        assertEquals(0f, s.col, 0f)
    }

    @Test
    fun damagedBeatUsesTheRobotPositionOfTheLastMove() {
        val c = ExecutionChoreographer.build(listOf("move:1:2", "move:2:2", "fail:battery_depleted"), 0, 2, completed = false)
        val fail = c.beats.last()
        assertEquals(2, fail.col)
        assertEquals(2f, ExecutionChoreographer.stateAt(c, fail.startMs + 5, 0, 2).col, 0.001f)
    }
}
