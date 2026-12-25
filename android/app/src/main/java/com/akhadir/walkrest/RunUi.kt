package com.akhadir.walkrest

data class RunUi(
    val id: Long,
    val startedAt: Long,
    val durationMs: Long,
    val phase: String?,
    val dateKey: String
)
