package com.bedrock.addonsmanager.data.source

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Runs directory work concurrently without flooding storage/root I/O with one task per entry. */
internal suspend fun <T, R> Iterable<T>.mapConcurrently(
    maxConcurrency: Int,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    transform: suspend (T) -> R
): List<R> {
    require(maxConcurrency > 0) { "maxConcurrency must be positive" }
    val semaphore = Semaphore(maxConcurrency)
    return coroutineScope {
        map { value ->
            async(dispatcher) {
                semaphore.withPermit { transform(value) }
            }
        }.awaitAll()
    }
}
