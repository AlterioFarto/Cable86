package com.example.tvsim

data class Program(
    val id: String,
    val title: String,
    val videoPath: String,
    val durationMs: Long,
)

data class Channel(
    val number: Int,
    val name: String,
    val broadcastEpochMs: Long,
    val schedule: List<Program>,
    val logoPath: String? = null,
) {
    val scheduleDurationMs: Long
        get() = schedule.sumOf { it.durationMs }
}

data class ProgramPosition(
    val program: Program,
    val offsetMs: Long,
)