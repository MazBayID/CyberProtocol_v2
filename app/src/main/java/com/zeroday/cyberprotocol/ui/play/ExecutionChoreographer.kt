package com.zeroday.cyberprotocol.ui.play

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the robot does during one beat of the replay. */
enum class BeatKind { WALK, INTERACT, SCAN, FAIL, SUCCESS }

/** What an interaction changes in the world. It lands at [Beat.impactMs], not at the end of the animation. */
enum class BeatEffect { NONE, COLLECT_ENERGY, OPEN_DOOR, RECHARGE }

/**
 * One step of the replay. All times are milliseconds from the start of playback, already divided by the speed.
 * [fromCol]/[fromRow] and [col]/[row] are where the robot stands at the start and at the end of the beat.
 */
data class Beat(
    val kind: BeatKind,
    val startMs: Int,
    val durationMs: Int,
    val fromCol: Int,
    val fromRow: Int,
    val col: Int,
    val row: Int,
    val impactMs: Int = 0,
    val effect: BeatEffect = BeatEffect.NONE,
    val value: Int = 0
) {
    val endMs: Int get() = startMs + durationMs
}

/** Fixed timings at 1x speed, in milliseconds. They are tied to the animation sheets (see docs/ANIMATION_SPEC.md). */
object PlaybackTiming {
    /** Robot "wakes up" before the first command. */
    const val ANTICIPATION = 150

    /** One tile. The walk sheet has 8 frames = 2 steps, so 4 frames per tile: 90 ms per frame. */
    const val STEP = 360
    const val INTERACT = 800
    /** The press happens on frame 4 of 8, the moment the world must react. */
    const val IMPACT = 400
    const val DOOR_OPEN = 450
    const val COLLECT_FX = 500
    const val SCAN = 800
    const val SCAN_READOUT_AT = 450
    const val SCAN_READOUT_HOLD = 1100
    const val LOOK = 450
    const val FAIL = 570
    const val SUCCESS = 900
    const val GAP = 40
}

class Choreography(
    val beats: List<Beat>,
    val totalMs: Int,
    val completed: Boolean,
    val failure: String,
    val speed: Float
)

/** What is on screen at one instant. Everything the UI needs to draw one frame. */
data class PlaybackState(
    val col: Float,
    val row: Float,
    /** idle, move, interact, scan, damaged or success. */
    val action: String,
    /** 0..1 inside the current beat; drives the sprite frame. */
    val actionProgress: Float,
    val energyCollected: Boolean,
    /** 0 closed .. 1 open. */
    val doorOpen: Float,
    /** Sensor reading to show, or -1. */
    val scanReading: Int,
    val scanProgress: Float,
    /** collect, success, fail or empty. */
    val effect: String,
    val effectProgress: Float,
    val finished: Boolean
)

object ExecutionChoreographer {
    private fun scaled(ms: Int, speed: Float) = max(1, (ms / speed).roundToInt())

    /**
     * Turns the runner's timeline tokens into beats. Unknown tokens are ignored (see GAME_DESIGN.md).
     * Consecutive walk beats are contiguous, so the gait never stutters between tiles.
     */
    fun build(
        timeline: List<String>,
        startCol: Int,
        startRow: Int,
        completed: Boolean,
        failure: String = "",
        speed: Float = 1f
    ): Choreography {
        val s = max(0.1f, speed)
        val beats = ArrayList<Beat>()
        var t = scaled(PlaybackTiming.ANTICIPATION, s)
        var col = startCol
        var row = startRow
        var lastKind: BeatKind? = null

        fun gapIfNeeded(next: BeatKind) {
            if (lastKind != null && !(lastKind == BeatKind.WALK && next == BeatKind.WALK)) t += scaled(PlaybackTiming.GAP, s)
        }

        for (token in timeline) {
            when {
                token.startsWith("move:") -> {
                    val parts = token.split(":")
                    val toCol = parts.getOrNull(1)?.toIntOrNull() ?: continue
                    val toRow = parts.getOrNull(2)?.toIntOrNull() ?: continue
                    gapIfNeeded(BeatKind.WALK)
                    val d = scaled(PlaybackTiming.STEP, s)
                    beats += Beat(BeatKind.WALK, t, d, col, row, toCol, toRow)
                    t += d; col = toCol; row = toRow; lastKind = BeatKind.WALK
                }
                token.startsWith("scan:") || token.startsWith("look:") -> {
                    gapIfNeeded(BeatKind.SCAN)
                    val isScan = token.startsWith("scan:")
                    val d = scaled(if (isScan) PlaybackTiming.SCAN else PlaybackTiming.LOOK, s)
                    val value = if (isScan) token.substringAfter(":").toIntOrNull() ?: -1 else -1
                    beats += Beat(BeatKind.SCAN, t, d, col, row, col, row, value = value)
                    t += d; lastKind = BeatKind.SCAN
                }
                token == "collect_energy" || token == "recharge" -> {
                    t += gapBefore(lastKind, s)
                    val impact = scaled(PlaybackTiming.IMPACT, s)
                    val d = max(scaled(PlaybackTiming.INTERACT, s), impact + scaled(PlaybackTiming.COLLECT_FX, s) / 2)
                    val effect = if (token == "recharge") BeatEffect.RECHARGE else BeatEffect.COLLECT_ENERGY
                    beats += Beat(BeatKind.INTERACT, t, d, col, row, col, row, impact, effect)
                    t += d; lastKind = BeatKind.INTERACT
                }
                token == "open_exit" || token == "open_checkpoint" || token == "open_door" -> {
                    t += gapBefore(lastKind, s)
                    val impact = scaled(PlaybackTiming.IMPACT, s)
                    // the robot must not walk before the door has finished opening
                    val d = impact + scaled(PlaybackTiming.DOOR_OPEN, s)
                    beats += Beat(BeatKind.INTERACT, t, d, col, row, col, row, impact, BeatEffect.OPEN_DOOR)
                    t += d; lastKind = BeatKind.INTERACT
                }
                token.startsWith("interact:") -> {
                    t += gapBefore(lastKind, s)
                    val d = scaled(PlaybackTiming.INTERACT, s)
                    beats += Beat(BeatKind.INTERACT, t, d, col, row, col, row, scaled(PlaybackTiming.IMPACT, s))
                    t += d; lastKind = BeatKind.INTERACT
                }
                token.startsWith("fail:") -> {
                    t += gapBefore(lastKind, s)
                    val d = scaled(PlaybackTiming.FAIL, s)
                    beats += Beat(BeatKind.FAIL, t, d, col, row, col, row)
                    t += d; lastKind = BeatKind.FAIL
                }
                else -> Unit // door_open, unknown tokens
            }
        }
        if (completed && beats.none { it.kind == BeatKind.FAIL }) {
            t += gapBefore(lastKind, s)
            val d = scaled(PlaybackTiming.SUCCESS, s)
            beats += Beat(BeatKind.SUCCESS, t, d, col, row, col, row)
            t += d
        }
        return Choreography(beats, t, completed, failure, s)
    }

    private fun gapBefore(last: BeatKind?, speed: Float) = if (last == null) 0 else scaled(PlaybackTiming.GAP, speed)

    /** State of the world at [timeMs]. Pure function of time, so the replay can be paused, scrubbed or sped up. */
    fun stateAt(choreography: Choreography, timeMs: Int, startCol: Int, startRow: Int): PlaybackState {
        val s = choreography.speed
        var col = startCol.toFloat()
        var row = startRow.toFloat()
        var action = "idle"
        var progress = 0f
        var collected = false
        var door = 0f
        var scanReading = -1
        var scanProgress = 0f
        var effect = ""
        var effectProgress = 0f
        val doorMs = scaled(PlaybackTiming.DOOR_OPEN, s)
        val collectMs = scaled(PlaybackTiming.COLLECT_FX, s)
        val holdMs = scaled(PlaybackTiming.SCAN_READOUT_HOLD, s)
        val readoutAt = scaled(PlaybackTiming.SCAN_READOUT_AT, s)

        for (beat in choreography.beats) {
            col = beat.col.toFloat().let { if (timeMs >= beat.endMs) it else col }
            row = beat.row.toFloat().let { if (timeMs >= beat.endMs) it else row }
            val inside = timeMs >= beat.startMs && timeMs < beat.endMs
            val p = if (inside) (timeMs - beat.startMs).toFloat() / beat.durationMs else 0f
            if (inside) {
                progress = p
                when (beat.kind) {
                    BeatKind.WALK -> {
                        action = "move"
                        col = beat.fromCol + (beat.col - beat.fromCol) * p
                        row = beat.fromRow + (beat.row - beat.fromRow) * p
                    }
                    BeatKind.INTERACT -> action = "interact"
                    BeatKind.SCAN -> action = "scan"
                    BeatKind.FAIL -> action = "damaged"
                    BeatKind.SUCCESS -> action = "success"
                }
            }
            val impactAt = beat.startMs + beat.impactMs
            if (beat.kind == BeatKind.INTERACT && timeMs >= impactAt) {
                when (beat.effect) {
                    BeatEffect.COLLECT_ENERGY, BeatEffect.RECHARGE -> {
                        if (beat.effect == BeatEffect.COLLECT_ENERGY) collected = true
                        val fx = (timeMs - impactAt).toFloat() / collectMs
                        if (fx in 0f..1f) { effect = "collect"; effectProgress = fx }
                    }
                    BeatEffect.OPEN_DOOR -> door = max(door, min(1f, (timeMs - impactAt).toFloat() / doorMs))
                    BeatEffect.NONE -> Unit
                }
            }
            if (beat.kind == BeatKind.SCAN && beat.value >= 0 && timeMs >= beat.startMs + readoutAt) {
                val sp = (timeMs - (beat.startMs + readoutAt)).toFloat() / holdMs
                if (sp in 0f..1f) { scanReading = beat.value; scanProgress = sp }
            }
            if (beat.kind == BeatKind.SUCCESS && inside) { effect = "success"; effectProgress = p }
            if (beat.kind == BeatKind.FAIL && inside) { effect = "fail"; effectProgress = p }
        }
        return PlaybackState(
            col, row, action, progress, collected, door, scanReading, scanProgress,
            effect, effectProgress, timeMs >= choreography.totalMs
        )
    }
}
