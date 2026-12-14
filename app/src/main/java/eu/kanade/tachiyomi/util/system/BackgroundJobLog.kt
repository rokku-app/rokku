package eu.kanade.tachiyomi.util.system

import co.touchlab.kermit.Logger

inline fun <T> logBackgroundJob(name: String, details: String = "", block: () -> T): T {
    val startedAt = System.currentTimeMillis()
    Logger.i { "$name started $details heap=${usedHeapMb()}MB" }
    try {
        return block()
    } finally {
        Logger.i { "$name finished after ${(System.currentTimeMillis() - startedAt) / 1000}s heap=${usedHeapMb()}MB" }
    }
}

fun usedHeapMb(): Long = Runtime.getRuntime().let { (it.totalMemory() - it.freeMemory()) shr 20 }
