package com.pulsarrm.nativeplayer

/**
 * Recuerda qué canciones no dieron carátula, pero no para siempre: se reintenta pasado un rato, y solo tras tres intentos
 * se da por hecho (hasta la siguiente vez que se abra la app) que no tiene.
 */
class RetryMemory(private val retryAfterMs: Long = 30_000L, private val maxAttempts: Int = 3) {
    private class Miss(val attempts: Int, val at: Long)
    private val misses = java.util.concurrent.ConcurrentHashMap<Long, Miss>()

    fun add(id: Long, now: Long) {
        misses[id] = Miss((misses[id]?.attempts ?: 0) + 1, now)
    }

    fun isMissing(id: Long, now: Long): Boolean {
        val miss = misses[id] ?: return false
        return miss.attempts >= maxAttempts || now - miss.at < retryAfterMs
    }

    fun forget(id: Long) {
        misses.remove(id)
    }
}
