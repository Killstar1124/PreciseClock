package com.eta.preciseclock.time

/** 同步样本的稳定度：同一轮样本的偏移与 RTT 波动范围。 */
internal data class SampleStability(
    val offsetRangeMs: Long,
    val rttRangeMs: Long,
    val count: Int
)

