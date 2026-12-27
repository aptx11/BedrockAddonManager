package com.bedrock.addonsmanager

import com.bedrock.addonsmanager.data.source.mapConcurrently
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ConcurrentMapTest {
    @Test
    fun mapConcurrentlyLimitsActiveWorkAndPreservesInputOrder() = runBlocking {
        val active = AtomicInteger()
        val peakActive = AtomicInteger()

        val results = (0 until 24).mapConcurrently(maxConcurrency = 4, dispatcher = Dispatchers.IO) { value ->
            val nowActive = active.incrementAndGet()
            peakActive.updateAndGet { maxOf(it, nowActive) }
            try {
                delay(10)
                value * 2
            } finally {
                active.decrementAndGet()
            }
        }

        assertEquals((0 until 24).map { it * 2 }, results)
        assertTrue("Expected multiple operations in flight", peakActive.get() > 1)
        assertTrue("Concurrency exceeded limit: ${peakActive.get()}", peakActive.get() <= 4)
    }
}
