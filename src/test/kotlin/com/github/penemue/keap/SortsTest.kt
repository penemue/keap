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

import com.github.penemue.keap.RandomStrings.randomStringListOfSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

inline fun <reified T> Collection<T>.jvmSort(cmp: Comparator<in T>): Array<T> {
    return toTypedArray().apply { sortWith(cmp) }
}

/**
 * Pivot selection of [quickSort].
 */
enum class QuickSortPivot {
    /**
     * A random element of the range.
     */
    RANDOM,

    /**
     * The median of the first, the middle and the last elements of the range. Ranges of at most
     * [INSERTION_SORT_THRESHOLD] elements are sorted by insertion sort.
     */
    MEDIAN_OF_THREE,
}

private const val INSERTION_SORT_THRESHOLD = 16

/**
 * Sorts this array by Quicksort with Hoare partitioning. The random pivot generator is seeded with the array size.
 */
fun <T> Array<T>.quickSort(cmp: Comparator<in T>, pivot: QuickSortPivot) {
    val random = Random(size)
    fun sort(from: Int, to: Int) {
        var lo = from
        var hi = to
        while (lo < hi) {
            if (pivot == QuickSortPivot.MEDIAN_OF_THREE && hi - lo < INSERTION_SORT_THRESHOLD) {
                insertionSort(lo, hi, cmp)
                return
            }
            val p = this[
                when (pivot) {
                    QuickSortPivot.RANDOM -> random.nextInt(lo, hi + 1)
                    QuickSortPivot.MEDIAN_OF_THREE -> medianOfThree(lo, (lo + hi) ushr 1, hi, cmp)
                }
            ]
            var i = lo
            var j = hi
            while (i <= j) {
                while (cmp.compare(this[i], p) < 0) ++i
                while (cmp.compare(this[j], p) > 0) --j
                if (i <= j) swap(i++, j--)
            }
            // recursion into the smaller part bounds the stack depth by log2(size)
            if (j - lo < hi - i) {
                sort(lo, j)
                lo = i
            } else {
                sort(i, hi)
                hi = j
            }
        }
    }
    sort(0, lastIndex)
}

private fun <T> Array<T>.insertionSort(from: Int, to: Int, cmp: Comparator<in T>) {
    for (i in from + 1..to) {
        var j = i
        while (j > from && cmp.compare(this[j - 1], this[j]) > 0) {
            swap(j, j - 1)
            --j
        }
    }
}

private fun <T> Array<T>.medianOfThree(a: Int, b: Int, c: Int, cmp: Comparator<in T>): Int =
    if (cmp.compare(this[a], this[b]) < 0) {
        when {
            cmp.compare(this[b], this[c]) < 0 -> b
            cmp.compare(this[a], this[c]) < 0 -> c
            else -> a
        }
    } else {
        when {
            cmp.compare(this[b], this[c]) > 0 -> b
            cmp.compare(this[a], this[c]) > 0 -> c
            else -> a
        }
    }

private fun <T> Array<T>.swap(i: Int, j: Int) {
    val t = this[i]
    this[i] = this[j]
    this[j] = t
}

inline fun <reified T> Iterable<T>.keapSortIterable(cmp: Comparator<in T>): Array<T> {
    val heap = PriorityQueue(1000000, cmp)
    forEach { heap.offer(it) }
    val result = arrayOfNulls<T>(heap.size)
    repeat(heap.size) { result[it] = heap.poll() }
    @Suppress("UNCHECKED_CAST")
    return result as Array<T>
}

class SortsTest {

    @Test
    fun `keapSort of empty input returns an empty array`() {
        assertEquals(0, emptyList<String>().keapSort().size)
        assertEquals(0, arrayOf<String>().keapSort().size)
        assertEquals(0, emptyList<String>().keapSort(Comparator.reverseOrder()).size)
        assertFalse(emptyList<String>().keapSorted().iterator().hasNext())
    }

    @Test
    fun `exhausted keapSorted iterator throws NoSuchElementException`() {
        val iterator = listOf(2, 1).keapSorted().iterator()
        assertEquals(listOf(1, 2), listOf(iterator.next(), iterator.next()))
        assertFalse(iterator.hasNext())
        assertThrows(NoSuchElementException::class.java) { iterator.next() }
    }

    @Test
    fun `keapSort sorts random strings`() {
        testSort("keapSort", 1000) { collection, cmp -> collection.keapSort(cmp) }
        testSort("keapSort", 10000) { collection, cmp -> collection.keapSort(cmp) }
        testSort("keapSort", 100000) { collection, cmp -> collection.keapSort(cmp) }
        testSort("keapSort", 1000000) { collection, cmp -> collection.keapSort(cmp) }
        testSort("keapSort", 2000000) { collection, cmp -> collection.keapSort(cmp) }
    }

    @Test
    fun `offering to a queue and polling sorts random strings`() {
        testSort("keapSortIterable", 1000) { collection, cmp -> collection.keapSortIterable(cmp) }
        testSort("keapSortIterable", 10000) { collection, cmp -> collection.keapSortIterable(cmp) }
        testSort("keapSortIterable", 100000) { collection, cmp -> collection.keapSortIterable(cmp) }
        testSort("keapSortIterable", 1000000) { collection, cmp -> collection.keapSortIterable(cmp) }
        testSort("keapSortIterable", 2000000) { collection, cmp -> collection.keapSortIterable(cmp) }
    }

    @Test
    fun `java#util#Arrays sorts random strings as a baseline`() {
        val sortName = if (java.lang.Boolean.getBoolean("java.util.Arrays.useLegacyMergeSort")) "mergeSort" else "timSort"
        testSort(sortName, 1000) { collection, cmp -> collection.jvmSort(cmp) }
        testSort(sortName, 10000) { collection, cmp -> collection.jvmSort(cmp) }
        testSort(sortName, 100000) { collection, cmp -> collection.jvmSort(cmp) }
        testSort(sortName, 1000000) { collection, cmp -> collection.jvmSort(cmp) }
        testSort(sortName, 2000000) { collection, cmp -> collection.jvmSort(cmp) }
    }

    @Test
    fun `quickSort sorts random strings as a baseline`() {
        for (pivot in QuickSortPivot.entries) {
            val sortName = "quickSort (${pivot.name.lowercase().replace('_', ' ')} pivot)"
            for (size in listOf(1000, 10000, 100000, 1000000, 2000000)) {
                testSort(sortName, size) { collection, cmp -> collection.toTypedArray().apply { quickSort(cmp, pivot) } }
            }
        }
    }

    companion object {

        private fun testSort(sortName: String, inputSize: Int, sort: (Collection<String>, Comparator<String>) -> Array<String>) {
            val cmp = CountingComparator<String>(Comparator(String::compareTo))
            val sorted = sort(randomStringListOfSize(inputSize), cmp)
            repeat(inputSize - 1) { assertTrue(sorted[it] <= sorted[it + 1]) }
            println("$sortName: input size = $inputSize, number of comparisons = ${cmp.count}")
        }
    }
}