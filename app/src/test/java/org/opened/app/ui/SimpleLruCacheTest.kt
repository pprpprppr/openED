package org.opened.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.opened.app.ui.components.SimpleLruCache

class SimpleLruCacheTest {

    @Test
    fun testEvictionPolicy() {
        val cache = SimpleLruCache<String, String>(2)
        cache.put("a", "1")
        cache.put("b", "2")

        assertEquals("1", cache.get("a"))
        // Adding "c" should evict "b" because "a" was accessed most recently
        cache.put("c", "3")

        assertEquals("1", cache.get("a"))
        assertNull(cache.get("b"))
        assertEquals("3", cache.get("c"))
    }

    @Test
    fun testGetOrPut() {
        val cache = SimpleLruCache<String, Int>(3)
        var computeCount = 0

        val val1 = cache.getOrPut("key") {
            computeCount++
            42
        }
        val val2 = cache.getOrPut("key") {
            computeCount++
            99
        }

        assertEquals(42, val1)
        assertEquals(42, val2)
        assertEquals(1, computeCount)
    }

    @Test
    fun testWeightBudgetEviction() {
        val cache = SimpleLruCache<String, String>(
            maxSize = 10,
            maxWeight = 10,
            weightOf = { k, _ -> k.length }
        )
        cache.put("12345", "a")
        cache.put("67890", "b")
        assertEquals(2, cache.size())
        assertEquals(10, cache.weight())

        // Adding 3-char key exceeds maxWeight=10, evicting eldest ("12345")
        cache.put("abc", "c")
        assertNull(cache.get("12345"))
        assertEquals("b", cache.get("67890"))
        assertEquals("c", cache.get("abc"))
        assertEquals(8, cache.weight())

        cache.remove("abc")
        assertEquals(5, cache.weight())
        cache.clear()
        assertEquals(0, cache.weight())
    }
}
