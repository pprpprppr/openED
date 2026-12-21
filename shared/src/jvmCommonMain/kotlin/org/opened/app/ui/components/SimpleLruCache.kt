package org.opened.app.ui.components

/**
 * Thread-safe, lightweight, pure-Kotlin LRU Cache with zero Android framework dependencies.
 * Ensures fast lookups and low memory footprint in both Android ART runtime and JVM unit test environments.
 */
class SimpleLruCache<K : Any, V : Any>(
    private val maxSize: Int,
    private val maxWeight: Int = Int.MAX_VALUE,
    private val weightOf: (K, V) -> Int = { _, _ -> 1 }
) {
    init {
        require(maxSize > 0) { "maxSize must be > 0" }
        require(maxWeight > 0) { "maxWeight must be > 0" }
    }

    private val lock = Any()
    private var currentWeight = 0
    private val map = LinkedHashMap<K, V>(maxSize, 0.75f, true)

    private fun trimLocked() {
        val it = map.entries.iterator()
        while ((map.size > maxSize || currentWeight > maxWeight) && it.hasNext()) {
            val eldest = it.next()
            currentWeight = (currentWeight - weightOf(eldest.key, eldest.value).coerceAtLeast(1)).coerceAtLeast(0)
            it.remove()
        }
    }

    fun get(key: K): V? = synchronized(lock) {
        map[key]
    }

    fun put(key: K, value: V): V? = synchronized(lock) {
        val previous = map.put(key, value)
        if (previous != null) {
            currentWeight = (currentWeight - weightOf(key, previous).coerceAtLeast(1)).coerceAtLeast(0)
        }
        currentWeight += weightOf(key, value).coerceAtLeast(1)
        trimLocked()
        previous
    }

    inline fun getOrPut(key: K, defaultValue: () -> V): V {
        get(key)?.let { return it }
        val value = defaultValue()
        put(key, value)
        return value
    }

    fun remove(key: K): V? = synchronized(lock) {
        val removed = map.remove(key)
        if (removed != null) {
            currentWeight = (currentWeight - weightOf(key, removed).coerceAtLeast(1)).coerceAtLeast(0)
        }
        removed
    }

    fun clear() = synchronized(lock) {
        map.clear()
        currentWeight = 0
    }

    fun size(): Int = synchronized(lock) {
        map.size
    }

    fun weight(): Int = synchronized(lock) {
        currentWeight
    }
}
