package com.example.data.network

import java.util.concurrent.ConcurrentHashMap

class TtlCache(
    private val ttlMillis: Long = 20L * 60L * 1000L // 20-minute TTL
) {
    private data class CacheEntry<T>(
        val value: T,
        val storedAtMs: Long
    )

    private val store = ConcurrentHashMap<String, CacheEntry<Any>>()

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(key: String, forceRefresh: Boolean = false): T? {
        if (forceRefresh) return null
        val entry = store[key] ?: return null
        val age = System.currentTimeMillis() - entry.storedAtMs
        return if (age <= ttlMillis) {
            entry.value as? T
        } else {
            store.remove(key)
            null
        }
    }

    fun <T : Any> put(key: String, value: T) {
        store[key] = CacheEntry(value = value, storedAtMs = System.currentTimeMillis())
    }

    fun clearAll() {
        store.clear()
    }
}
