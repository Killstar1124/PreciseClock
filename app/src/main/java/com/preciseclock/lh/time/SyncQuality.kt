package com.preciseclock.lh.time

/** 最近一次校时的可解释质量摘要。 */
enum class SyncQuality {
    Unknown,
    Stable,
    Fair,
    Unstable,
    FewSamples
}

