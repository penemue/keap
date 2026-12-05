/**
 * Copyright 2016 - 2026 Vyacheslav Lukianov (https://github.com/penemue)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.github.penemue.keap

import com.github.penemue.keap.PriorityQueue.Companion.MAX_CAPACITY
import com.github.penemue.keap.PriorityQueue.Companion.MIN_CAPACITY
import com.github.penemue.keap.PriorityQueue.Companion.grownCapacity
import com.github.penemue.keap.PriorityQueue.Companion.toCapacity
import com.github.penemue.keap.RandomStrings.randomStringListOfSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.util.*

class PriorityQueueAuxTests {

    @Test
    fun `keapify of random input takes n - 1 comparisons`() {
        testKeapify(randomStringListOfSize(100000))
    }

    @Test
    fun `keapify of ascending input takes n - 1 comparisons`() {
        testKeapify(randomStringListOfSize(100000).keapSort().asList())
    }

    @Test
    fun `keapify of descending input takes n - 1 comparisons`() {
        testKeapify(randomStringListOfSize(100000).keapSort().asList().asReversed())
    }

    @Test
    fun `keapify of an empty iterable gives an empty queue of minimum capacity`() {
        assertTrue(emptyList<String>().keapify().isEmpty())
        assertTrue(emptySequence<String>().asIterable().keapify().isEmpty())
        assertEquals(MIN_CAPACITY, emptyList<String>().keapify().capacity)
    }

    @Test
    fun `keapify of a non-collection iterable uses the specified comparator`() {
        val keap = (1..6).keapify(reverseOrder())
        assertEquals(listOf(6, 5, 4, 3, 2, 1), generateSequence { keap.poll() }.toList())
        assertEquals(listOf(6, 5, 4, 3, 2, 1), (1..6).keapSorted(reverseOrder()).toList())
    }

    @Test
    fun `keapify of a non-collection iterable accepts non-comparable elements with a comparator`() {
        class Item(val key: Int)

        val keap = sequenceOf(3, 1, 2).map { Item(it) }.asIterable().keapify(compareBy { it.key })
        assertEquals(listOf(1, 2, 3), generateSequence { keap.poll() }.map { it.key }.toList())
    }

    @Test
    fun `queue created from a priority queue passed as a collection inherits its comparator`() {
        val source: Collection<Int> = PriorityQueue(listOf(1, 2, 3), reverseOrder())
        val keap = PriorityQueue(source)
        assertEquals(reverseOrder<Int>(), keap.comparator())
        assertEquals(listOf(3, 2, 1), generateSequence { keap.poll() }.toList())
    }

    @Test
    fun `queue created from a priority queue passed as a collection uses the specified comparator`() {
        val source: Collection<Int> = PriorityQueue(listOf(1, 2, 3), reverseOrder())
        val keap = PriorityQueue(source, naturalOrder())
        assertEquals(listOf(1, 2, 3), generateSequence { keap.poll() }.toList())
    }

    @Test
    fun `keapSorted of a priority queue uses the specified comparator`() {
        val source = PriorityQueue(listOf(3, 1, 2))
        assertEquals(listOf(3, 2, 1), source.keapSorted(reverseOrder()).toList())
        assertEquals(listOf(1, 2, 3), source.keapSorted().toList())
    }

    @Test
    fun `keapSorted of a priority queue without a comparator keeps the order of the queue`() {
        val source = PriorityQueue(listOf(1, 2, 3), reverseOrder())
        assertEquals(listOf(3, 2, 1), source.keapSorted().toList())
    }

    @Test
    fun `clear makes no comparisons and keeps the queue usable`() {
        val cmp = CountingComparator<Int>(naturalOrder())
        val keap = PriorityQueue(cmp)
        (1..100000).shuffled(Random(1)).forEach { keap.offer(it) }
        val comparisons = cmp.count
        val capacity = keap.capacity

        keap.clear()
        assertEquals(comparisons, cmp.count)
        assertTrue(keap.isEmpty())
        assertNull(keap.peek())
        assertEquals(capacity, keap.capacity)

        listOf(3, 1, 2).forEach { keap.offer(it) }
        assertEquals(listOf(1, 2, 3), generateSequence { keap.poll() }.toList())
    }

    @Test
    fun `queue operations do not call methods that a subclass can override`() {
        val keap = InstrumentedQueue()
        repeat(100) { keap.offer(100 - it) }
        keap.peek()
        keap.poll()
        keap.pollRaw()
        ObjectOutputStream(ByteArrayOutputStream()).use { it.writeObject(keap) }

        assertEquals(100, keap.offers)
        assertEquals(0, keap.emptinessChecks)
        assertEquals(0, keap.iterations)
    }

    @Test
    fun `growing the queue without gaps makes no comparisons`() {
        val input = (1..100000).shuffled(Random(1))
        val growingCmp = CountingComparator<Int>(naturalOrder())
        val growing = PriorityQueue(growingCmp)
        val presizedCmp = CountingComparator<Int>(naturalOrder())
        val presized = PriorityQueue(input.size, presizedCmp)
        input.forEach {
            growing.offer(it)
            presized.offer(it)
        }
        assertEquals(presized.capacity, growing.capacity)
        assertEquals(presizedCmp.count, growingCmp.count)
        assertEquals((1..100000).toList(), generateSequence { growing.poll() }.toList())
    }

    @Test
    fun `growing the queue with gaps keeps it ordered`() {
        val rnd = Random(1)
        val keap = PriorityQueue<Int>()
        val expected = java.util.PriorityQueue<Int>()
        repeat(100000) {
            val e = rnd.nextInt(1000)
            keap.offer(e)
            expected.offer(e)
            if (rnd.nextInt(3) == 0) assertEquals(expected.poll(), keap.poll())
        }
        assertEquals(generateSequence { expected.poll() }.toList(), generateSequence { keap.poll() }.toList())
    }

    @Test
    fun `offer makes no comparisons above the node whose minimum is unchanged`() {
        val cmp = CountingComparator<Int>(naturalOrder())
        val keap = PriorityQueue(8, cmp)
        (1..6).forEach { keap.offer(it) }
        val comparisons = cmp.count
        // 7 starts the last pair and loses to 5 in their common parent, which is not the root
        keap.offer(7)
        assertEquals(comparisons + 1, cmp.count)
        assertEquals((1..7).toList(), generateSequence { keap.poll() }.toList())
    }

    @Test
    fun `offering decreasing elements makes one comparison per offer`() {
        val cmp = CountingComparator<Int>(naturalOrder())
        val keap = PriorityQueue(cmp)
        // the first offer to the empty queue makes no comparisons
        (100000 downTo 1).forEach { keap.offer(it) }
        assertEquals(100000 - 1, cmp.count)
        assertEquals((1..100000).toList(), generateSequence { keap.poll() }.toList())
    }

    @Test
    fun `removing an element that is not the minimum of its node makes no comparisons`() {
        val cmp = CountingComparator<Int>(naturalOrder())
        val keap = PriorityQueue(8, cmp)
        (1..8).forEach { keap.offer(it) }
        val comparisons = cmp.count
        // the pair of 7 and 8 shares its parent with the pair of 5 and 6, which holds the minimum of the parent
        keap.remove(7)
        assertEquals(comparisons, cmp.count)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 8), generateSequence { keap.poll() }.toList())
    }

    @Test
    fun `peek returns the least element after every operation`() {
        val rnd = Random(1)
        val keap = PriorityQueue<Int>()
        val expected = java.util.PriorityQueue<Int>()
        repeat(100000) {
            when (rnd.nextInt(20)) {
                in 0..10 -> rnd.nextInt(1000).let {
                    keap.offer(it)
                    expected.offer(it)
                }
                in 11..15 -> assertEquals(expected.poll(), keap.poll())
                in 16..18 -> rnd.nextInt(1000).let { assertEquals(expected.remove(it), keap.remove(it)) }
                else -> if (rnd.nextInt(100) == 0) {
                    keap.clear()
                    expected.clear()
                }
            }
            assertEquals(expected.peek(), keap.peek())
        }
    }

    @Test
    fun `peek returns the least element of a queue built at once`() {
        val keap = PriorityQueue((1..1000).shuffled(Random(1)))
        assertEquals(1, keap.peek())
        assertEquals(1, keap.copyOf().peek())
        val bytes = ByteArrayOutputStream().also { out -> ObjectOutputStream(out).use { it.writeObject(keap) } }
        @Suppress("UNCHECKED_CAST")
        val restored = ObjectInputStream(bytes.toByteArray().inputStream()).use { it.readObject() } as PriorityQueue<Int>
        assertEquals(1, restored.peek())
    }

    @Test
    fun `capacity is never less than the minimum`() {
        assertEquals(MIN_CAPACITY, PriorityQueue<Int>().capacity)
        repeat(MIN_CAPACITY - 1) {
            assertEquals(MIN_CAPACITY, PriorityQueue<Int>(it + 1).capacity)
        }
    }

    @Test
    fun `capacity is rounded up to a power of two not exceeding the maximum`() {
        assertEquals(1 shl 29, (1 shl 29).toCapacity)
        assertEquals(MAX_CAPACITY, ((1 shl 29) + 1).toCapacity)
        assertEquals(MAX_CAPACITY, MAX_CAPACITY.toCapacity)
        assertThrows(OutOfMemoryError::class.java) { (MAX_CAPACITY + 1).toCapacity }
        assertThrows(OutOfMemoryError::class.java) { PriorityQueue<Int>(Int.MAX_VALUE) }
    }

    @Test
    fun `grown capacity leaves free space and does not exceed the maximum`() {
        assertEquals(MIN_CAPACITY, 0.grownCapacity)
        assertEquals(8, 3.grownCapacity)
        assertEquals(MAX_CAPACITY, (1 shl 29).grownCapacity)
        assertEquals(MAX_CAPACITY, (MAX_CAPACITY - 1).grownCapacity)
        assertThrows(OutOfMemoryError::class.java) { MAX_CAPACITY.grownCapacity }
    }

    @Test
    fun `queue filled by offer keeps equal elements in insertion order`() {
        val q = PriorityQueue<StableComparable>()
        val rnd = Random(1)
        repeat(100000) { q.offer(StableComparable(rnd.nextInt(100))) }
        testStability(100000, q)
    }

    @Test
    fun `keapified queue keeps equal elements in insertion order`() {
        val rnd = Random(1)
        val rndList = ArrayList<StableComparable>()
        repeat(100000) { rndList.add(StableComparable(rnd.nextInt(100))) }
        testStability(100000, rndList.keapify())
    }

    @Test
    fun `random mix of offers and polls returns the same elements as java#util#PriorityQueue`() {
        val randomStrings = randomStringListOfSize(1000000)
        val expected = java.util.PriorityQueue<String>()
        val keap = PriorityQueue<String>()
        fun offer(e: String) {
            expected.offer(e)
            keap.offer(e)
        }

        val initialSize = 10000
        repeat(initialSize) { offer(randomStrings[it]) }
        var i = initialSize
        while (i < randomStrings.size) {
            repeat((i % 10) + 1) {
                if (i < randomStrings.size) offer(randomStrings[i++])
            }
            repeat((i % 10) + 1) { assertEquals(expected.poll(), keap.poll()) }
        }
        assertEquals(expected.size, keap.size)
        assertEquals(generateSequence { expected.poll() }.toList(), generateSequence { keap.poll() }.toList())
        assertTrue(keap.isEmpty())
    }

    companion object {

        private class StableComparable(var value: Int) : Comparable<StableComparable> {

            val index = counter++

            override fun compareTo(other: StableComparable): Int {
                return other.value.compareTo(value)
            }

            companion object {
                var counter = 0
            }
        }

        private fun testKeapify(input: List<String>) {
            val cmp = CountingComparator<String>(Comparator(String::compareTo))
            input.keapify(cmp)
            assertEquals(input.size - 1, cmp.count)
        }

        private fun testStability(expectedSize: Int, q: PriorityQueue<StableComparable>) {
            assertEquals(expectedSize, q.size)
            var prev = q.poll()
            var current = q.poll()
            while (current != null) {
                if (current.compareTo(prev ?: throw NullPointerException()) == 0) {
                    assertTrue(prev.index < current.index)
                }
                prev = current
                current = q.poll()
            }
        }
    }
}

private class InstrumentedQueue : PriorityQueue<Int>() {

    var offers = 0
    var emptinessChecks = 0
    var iterations = 0

    override fun offer(e: Int?): Boolean {
        ++offers
        return super.offer(e)
    }

    override fun isEmpty(): Boolean {
        ++emptinessChecks
        return super.isEmpty()
    }

    override fun iterator(): MutableIterator<Int> {
        ++iterations
        return super.iterator()
    }
}
