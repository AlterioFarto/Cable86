package com.example.tvsim

import kotlin.math.max

class Scheduler {

    fun resolve(channel: Channel, nowMs: Long): ProgramPosition {
        val scheduleDurationMs = channel.scheduleDurationMs
        require(scheduleDurationMs > 0) { "Channel schedule must not be empty" }

        val elapsed = max(0, nowMs - channel.broadcastEpochMs)
        var positionInCycle = elapsed % scheduleDurationMs

        for (program in channel.schedule) {
            if (positionInCycle < program.durationMs) {
                return ProgramPosition(program = program, offsetMs = positionInCycle)
            }
            positionInCycle -= program.durationMs
        }

        val last = channel.schedule.last()
        return ProgramPosition(program = last, offsetMs = last.durationMs - 1)
    }
}