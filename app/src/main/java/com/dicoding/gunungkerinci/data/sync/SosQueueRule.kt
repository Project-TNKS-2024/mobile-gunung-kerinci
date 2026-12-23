package com.dicoding.gunungkerinci.data.sync

internal object SosQueueRule {
    // Stub tahap Red TDD (rekonstruksi siklus Red -> Green)
    fun simpanOffline(error: Throwable): Boolean = false
    fun harusKirimUlang(code: Int?, error: Throwable?): Boolean = false
}
