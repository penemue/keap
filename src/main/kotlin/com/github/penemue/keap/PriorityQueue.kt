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

import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable
import java.util.*
import kotlin.math.max

/**
 * Creates a priority queue from this [Iterable] with an optionally specified [Comparator].
 */
fun <T> Iterable<T>.keapify(cmp: Comparator<in T>? = null): PriorityQueue<T> {
    if (this is Collection) {
        return PriorityQueue(this, cmp)
    }
    val result = PriorityQueue<T>(cmp = cmp)
    forEach { result.offer(it) }
    return result
}

/**
 * Creates a copy of this priority queue.
 */
fun <T> PriorityQueue<T>.copyOf() = PriorityQueue(this)

/**
 * A priority [queue][java.util.Queue] based on keap, a heap data structure similar to a binary heap.
 * It separately maintains the queue of elements and the tournament tree atop the queue.
 * The elements of the priority queue are ordered according to their [natural ordering][java.lang.Comparable],
 * or by a [Comparator] provided at queue construction time, depending on which constructor is
 * used. A priority queue does not permit `null` elements. A priority queue relying on natural ordering also
 * does not permit insertion of non-comparable objects (doing so results in `ClassCastException`).
 *
 * This priority queue is a full-featured replacement for [java.util.PriorityQueue] with two advantages:
 * better performance and stability.
 *
 * Better performance means that the priority queue almost always performs fewer comparisons of its elements.
 * For random input, compared to `java.util.PriorityQueue`, the priority queue performs approximately 1.9 times
 * fewer comparisons to [heapify][keapify], 1.5 times fewer comparisons to [offer], and 1.9 times fewer
 * comparisons to [poll]. However, it requires 1.5-3 times more memory than `java.util.PriorityQueue`,
 * about 2 times on average.
 *
 * Stability means that the priority queue preserves the initial order of equal elements added to the queue.
 * This feature enables [Keapsort][keapSorted], a sorting algorithm similar to
 * [Heapsort](https://en.wikipedia.org/wiki/Heapsort), but stable and faster in terms of the number of comparisons.
 *
 * This class and its iterator implement all of the *optional* methods of the [java.util.Collection] and
 * [java.util.Iterator] interfaces. The iterator provided by [iterator] is *not*
 * guaranteed to traverse the elements of the priority queue in any order. If you need ordered
 * traversal, consider using [SortedIterable].
 *
 * If the comparator throws an exception, the operation that invoked it leaves the elements of the priority queue
 * unchanged.
 *
 * The priority queue is not synchronized.
 *
 * @author Vyacheslav Lukianov (https://github.com/penemue)
 * @param T the type of elements held in this collection
 * @see SortedIterable
 * @see keapSorted
 * @see keapSort
 */
open class PriorityQueue<T>(
    capacity: Int = MIN_CAPACITY,
    private val cmp: Comparator<in T>? = null
) : AbstractQueue<T>(), Serializable {

    private var count = 0

    @Transient
    private var nextFree = 0

    @Transient
    private var modCount = 0

    @Suppress("UNCHECKED_CAST")
    @Transient
    private var queue: Array<T?> = arrayOfNulls<Any>(capacity.toCapacity) as Array<T?>

    @Transient
    private var heap = IntArray(queue.size / 2 - 1) { NIL }

    @Transient
    private var heapSize = heap.size

    // set while the heap does not match the queue because rebuilding it has failed or has not finished
    @Transient
    private var heapStale = false

    // the element at heap[0], or null if the queue is empty
    @Transient
    private var least: T? = null

    /**
     * Creates a `PriorityQueue` with the default initial capacity and whose elements
     * are ordered according to the specified comparator.
     *
     * @param  cmp the comparator that will be used to order this priority queue
     */
    constructor(cmp: Comparator<in T>) : this(MIN_CAPACITY, cmp)

    /**
     * Creates a `PriorityQueue` containing the elements of the specified collection, ordered according
     * to the specified comparator. If the comparator is not set (i.e., it's `null`), the priority queue
     * will be ordered in the same way as [c] if it's a `PriorityQueue`, or according to the
     * [natural ordering][java.lang.Comparable] of its elements otherwise.
     *
     * @param  c the collection whose elements are to be placed into this priority queue
     * @param  cmp the comparator that will be used to order this priority queue
     */
    constructor(c: Collection<T>, cmp: Comparator<in T>? = null) :
        this(max(c.size, 1), comparatorFor(c, cmp)) {
        count = c.size
        c.forEach {
            it ?: throw NullPointerException()
            verifyComparable(it)
            queue[nextFree++] = it
        }
        heapify()
    }

    /**
     * Copy constructor that creates a `PriorityQueue` equal to the specified priority queue.
     *
     * @param c the priority queue to copy from
     * @see copyOf
     */
    constructor(c: PriorityQueue<T>) : this(c.queue.size, c.cmp) {
        count = c.count
        nextFree = c.nextFree
        c.queue.copyInto(queue, endIndex = c.nextFree)
        heap copyFrom c.heap
        least = c.least
        heapStale = c.heapStale
    }

    /**
     * Returns the comparator used to order the elements in this queue, or `null` if this queue is
     * sorted according to the [natural ordering][java.lang.Comparable] of its elements.
     *
     * @return the comparator used to order this queue, or `null` if this queue is sorted according
     * to the natural ordering of its elements
     */
    fun comparator() = cmp

    override fun peek(): T? {
        if (count == 0) return null
        ensureHeap()
        return least
    }

    override fun poll(): T? {
        if (count == 0) return null
        compactIfNecessary()
        return pollRaw()
    }

    /**
     * Retrieves and removes the least element, if any, without compaction of this queue.
     * Used in [keapSort] to avoid unnecessary comparisons during compaction.
     */
    fun pollRaw(): T? {
        if (count == 0) return null
        ensureHeap()
        return removeAtEven(heap[0])
    }

    /**
     * Inserts the specified element into this priority queue.
     *
     * @return `true` (as specified by [Queue.offer][java.util.Queue.offer])
     * @throws ClassCastException if the specified element cannot be compared with the elements currently in this
     * priority queue according to the priority queue's ordering
     * @throws NullPointerException if the specified element is `null`
     */
    override fun offer(e: T?): Boolean {
        e ?: throw NullPointerException()
        verifyComparable(e)
        ensureHeap()
        if (nextFree == queue.size) makeRoom()
        val i = nextFree
        if (i.isOdd) {
            val neighbour = queue[i - 1] ?: throw NullPointerException()
            if (compare(e, neighbour) >= 0) {
                queue[i] = e
            } else {
                queue[i - 1] = e
                queue[i] = neighbour
                undoOnFailure({
                    queue[i - 1] = neighbour
                    queue[i] = null
                }) {
                    siftUpDecreased(i - 1, i - 1)
                }
            }
        } else {
            queue[i] = e
            undoOnFailure({ queue[i] = null }) { siftUpDecreased(i, NIL) }
        }
        nextFree = i + 1
        ++count
        ++modCount
        return true
    }

    // compacts the queue, or moves it to a larger array, so that it has a free slot at nextFree
    private fun makeRoom() {
        val q = queue
        val oldCapacity = q.size
        // do not allocate a new array for the queue if there is enough free space (at least ~25%)
        val newCapacity = max(oldCapacity, count.grownCapacity)
        if (newCapacity > oldCapacity) {
            val oldHeap = heap
            allocHeap(newCapacity)
            if (count == nextFree) {
                q.copyInto(queue)
                growHeap(oldHeap)
                return
            }
        }
        var j = 0
        q.forEach { it?.apply { queue[j++] = this } }
        if (q === queue) {
            q.fill(null, j, oldCapacity)
        }
        nextFree = j
        rebuildHeap()
    }

    override val size: Int get() = count

    override fun isEmpty() = count == 0

    override fun clear() {
        queue.fill(null, 0, nextFree)
        heap.fill(NIL)
        least = null
        heapStale = false
        nextFree = 0
        count = 0
        ++modCount
    }

    internal val capacity: Int get() = queue.size

    /**
     * Removes a single instance of the specified element from this queue, if it is present. More formally,
     * removes an element `e` such that `element.equals(e)`, if this queue contains one or more such elements.
     * Returns `true` if and only if this queue contained the specified `element` (or equivalently, if this
     * queue changed as a result of the call).
     *
     * @param element object to be removed from this queue, if present
     * @return `true` if this queue changed as a result of the call
     */
    override fun remove(element: T): Boolean {
        val i = indexOf(element)
        if (i < 0) return false
        removeAt(i)
        return true
    }

    /**
     * Returns `true` if this queue contains the specified `element`. More formally, returns `true`
     * if and only if this queue contains at least one element `e` such that `element.equals(e)`.
     *
     * @param element object to be checked for containment in this queue
     * @return `true` if this queue contains the specified element
     */
    override fun contains(element: T) = indexOf(element) >= 0

    /**
     * Returns an iterator over the elements in this queue. The iterator does not return the elements
     * in any particular order.
     *
     * @return an iterator over the elements in this queue
     * @see SortedIterable
     */
    override fun iterator(): MutableIterator<T> = object : MutableIterator<T> {

        private var expectedModCount = modCount
        private var nextElement: T? = null
        private var cursor = -1
        private var lastReturnedIndex = NIL

        override fun hasNext(): Boolean {
            checkUnmodified()
            var i = cursor
            while (nextElement == null && ++i < nextFree) {
                nextElement = queue[i]
            }
            cursor = i
            return nextElement != null
        }

        override fun next(): T {
            hasNext()
            val e = nextElement ?: throw NoSuchElementException()
            nextElement = null
            lastReturnedIndex = cursor
            return e
        }

        override fun remove() {
            checkUnmodified()
            val i = lastReturnedIndex
            check(i != NIL) { "next() has not been called, or remove() has already been called after it" }
            lastReturnedIndex = NIL
            removeAt(i)
            // removing at an even index moves the odd neighbour into it, so the scan resumes at that index
            cursor = if (i.isEven) i - 1 else i
            nextElement = null
            expectedModCount = modCount
        }

        private fun checkUnmodified() {
            if (expectedModCount != modCount) throw ConcurrentModificationException()
        }
    }

    private fun indexOf(element: T): Int {
        for (i in 0 until nextFree) {
            val e = queue[i]
            if (e != null && e == element) return i
        }
        return NIL
    }

    // every node is visited: removals while the heap is stale can leave empty pairs anywhere in the queue
    private fun heapify() {
        var i = heapSize
        for (j in i / 2 until i) {
            val minLeft = queueLeftChild(j)
            if (min(minLeft, minLeft + 1) == minLeft + 1) {
                swapNeighboursAt(minLeft)
            }
            val minRight = queueRightChild(j)
            if (min(minRight, minRight + 1) == minRight + 1) {
                swapNeighboursAt(minRight)
            }
            heap[j] = min(minLeft, minRight)
        }
        while (i > 1) {
            i /= 2
            for (j in i / 2 until i) {
                heap[j] = min(heap[j.leftChild], heap[j.rightChild])
            }
        }
        least = elementAt(heap[0])
    }

    private fun ensureHeap() {
        if (heapStale) rebuildHeap()
    }

    // if a comparison fails, the heap stays stale, and the next operation that needs it rebuilds it again
    private fun rebuildHeap() {
        heapStale = true
        ++modCount
        heapify()
        heapStale = false
    }

    // runs the sift, and undoes the change of the queue if a comparison fails
    private inline fun undoOnFailure(undo: () -> Unit, sift: () -> Unit) {
        try {
            sift()
        } catch (t: Throwable) {
            undo()
            throw t
        }
    }

    // sifts up the element at the even index, which has become the minimum of its pair and is less than the former
    // minimum of the pair at oldPairMin, or NIL if the pair was empty; if a comparison fails, the heap stays unchanged
    private fun siftUpDecreased(index: Int, oldPairMin: Int) {
        val start = queueParent(index)
        // a minimum of the node that came from the pair is greater than the element
        if (heap[start] != oldPairMin && min(queueLeftChild(start), queueRightChild(start)) != index) return
        // the element becomes the minimum of every node from start up to top, which is found before any write
        var top = start
        while (top > 0) {
            val parent = top.parent
            // a minimum of the parent that came from the node is greater than the element
            if (heap[parent] != heap[top]) {
                val parentMin = if (top == parent.leftChild) {
                    min(index, heap[parent.rightChild])
                } else {
                    min(heap[parent.leftChild], index)
                }
                if (parentMin != index) break
            }
            top = parent
        }
        fillPath(start, top, index)
        if (top == 0) least = queue[index]
    }

    // updates the minimums of the nodes above the pair at the even index after the minimum of the pair has been
    // removed; if a comparison fails, the heap stays unchanged
    private fun siftUpIncreased(index: Int) {
        val start = queueParent(index)
        // a minimum of the node that did not come from the pair stays the minimum
        if (heap[start] != index) return
        // the nodes from start up to top have been updated, and their former minimum was index
        var top = NIL
        undoOnFailure({ if (top != NIL) fillPath(start, top, index) }) {
            var i = start
            var newMin = min(queueLeftChild(i), queueRightChild(i))
            while (true) {
                heap[i] = newMin
                top = i
                if (i == 0) {
                    least = elementAt(newMin)
                    return
                }
                val parent = i.parent
                // a minimum of the parent that did not come from the pair stays the minimum
                if (heap[parent] != index) return
                newMin = if (i == parent.leftChild) {
                    min(newMin, heap[parent.rightChild])
                } else {
                    min(heap[parent.leftChild], newMin)
                }
                i = parent
            }
        }
    }

    // writes the minimum to every node on the path from the node at start up to its ancestor at top
    private fun fillPath(start: Int, top: Int, min: Int) {
        var i = start
        while (true) {
            heap[i] = min
            if (i == top) return
            i = i.parent
        }
    }

    // compaction precedes the removal of an element, so that a failed comparison does not lose the element
    private fun compactIfNecessary() {
        val newCount = count - 1
        if (newCount > 0 && newCount < queue.size / 3) {
            val oldQueue = queue
            allocHeap(count)
            var j = 0
            repeat(nextFree) { oldQueue[it]?.apply { queue[j++] = this } }
            nextFree = j
            rebuildHeap()
        }
    }

    private fun removeAt(i: Int): T? {
        if (i.isEven) return removeAtEven(i)
        return queue[i]?.apply {
            queue[i] = null
            if (i == nextFree - 1) {
                --nextFree
            }
            --count
            ++modCount
        }
    }

    // remove element at even index
    private fun removeAtEven(i: Int): T? {
        val removed = queue[i] ?: return null
        val neighbour = queue[i + 1]
        queue[i] = neighbour
        queue[i + 1] = null
        if (!heapStale) {
            undoOnFailure({
                queue[i] = removed
                queue[i + 1] = neighbour
            }) {
                siftUpIncreased(i)
            }
        }
        if (i == nextFree - 1) {
            var j = i
            while (j > 0 && queue[j - 1] == null) --j
            nextFree = j
        }
        --count
        ++modCount
        return removed
    }

    // even index is expected
    private fun swapNeighboursAt(i: Int): Int {
        val temp = queue[i]
        queue[i] = queue[i + 1]
        queue[i + 1] = temp
        return i
    }

    @Suppress("UNCHECKED_CAST")
    private fun allocHeap(capacity: Int) {
        val adjustedCapacity = capacity.toCapacity
        @Suppress("SENSELESS_COMPARISON") // queue can be null during deserialization
        require(queue == null || adjustedCapacity != queue.size) { "Allocating keap of the same size as existing" }
        queue = arrayOfNulls<Any?>(adjustedCapacity) as Array<T?>
        heap = IntArray(queue.size / 2 - 1)
        heapSize = heap.size
    }

    // with capacities being powers of two, the old tree becomes the leftmost subtree of the new one,
    // so the minimums are copied rather than recomputed
    private fun growHeap(oldHeap: IntArray) {
        heap.fill(NIL)
        val scale = (heap.size + 1) / (oldHeap.size + 1)
        var levelStart = 0
        var levelSize = 1
        while (levelStart < oldHeap.size) {
            oldHeap.copyInto(heap, (levelStart + 1) * scale - 1, levelStart, levelStart + levelSize)
            levelStart += levelSize
            levelSize *= 2
        }
        var i = scale - 1
        while (i > 0) {
            i = i.parent
            heap[i] = oldHeap[0]
        }
    }

    private fun elementAt(i: Int) = if (i == NIL) null else queue[i]

    private fun queueLeftChild(parent: Int) = (parent.leftChild - heapSize) * 2

    private fun queueRightChild(parent: Int) = (parent.rightChild - heapSize) * 2

    private fun queueParent(child: Int) = (child / 2 + heapSize).parent

    private fun min(i1: Int, i2: Int): Int {
        if (i2 == NIL) return i1
        if (i1 == NIL) return i2

        val value1 = queue[i1]
        val value2 = queue[i2]
        if (value1 == null && value2 == null) return NIL
        if (value2 == null) return i1
        if (value1 == null) return i2

        return if (compare(value1, value2) <= 0) i1 else i2
    }

    @Suppress("UNCHECKED_CAST")
    private fun compare(value1: T, value2: T) =
        cmp?.compare(value1, value2) ?: (value1 as Comparable<T>).compareTo(value2)

    // a lone element is never compared, so compare() alone would not reject it
    private fun verifyComparable(e: Any) {
        if (cmp == null && e !is Comparable<*>) {
            throw ClassCastException("${e.javaClass.name} cannot be cast to ${Comparable::class.java.name}")
        }
    }

    @Suppress("unused") // called via reflection by Java serialization
    private fun writeObject(output: ObjectOutputStream) {
        // write out element count
        output.defaultWriteObject()
        // write out all elements
        for (i in 0 until nextFree) queue[i]?.let(output::writeObject)
    }

    @Suppress("unused") // called via reflection by Java serialization
    private fun readObject(input: ObjectInputStream) {
        // read in element count
        input.defaultReadObject()
        // realloc keap (an empty queue still needs the minimum capacity)
        allocHeap(max(count, 1))
        // read in all elements
        repeat(count) {
            @Suppress("UNCHECKED_CAST")
            queue[it] = input.readObject() as T ?: throw NullPointerException()
        }
        // build the keap
        heapify()
        // the queue is compacted
        nextFree = count
    }

    internal companion object {

        @Suppress("unused") // read via reflection by Java serialization
        private const val serialVersionUID = 2808197179219145169L

        private const val NIL = -1
        const val MIN_CAPACITY = 4
        const val MAX_CAPACITY = 1 shl 30

        private fun <T> comparatorFor(c: Collection<T>, cmp: Comparator<in T>?): Comparator<in T>? =
            cmp ?: (c as? PriorityQueue<T>)?.cmp

        internal val Int.toCapacity: Int
            get() {
                require(this >= 1)
                if (this > MAX_CAPACITY) throw OutOfMemoryError("PriorityQueue capacity cannot exceed $MAX_CAPACITY")
                // capacity is always a power of 2
                return (2 * this - 1).takeHighestOneBit().coerceAtLeast(MIN_CAPACITY)
            }

        // the capacity for this count of elements plus one more, with at least ~25% of free space unless
        // the maximum capacity does not allow it
        internal val Int.grownCapacity: Int
            get() {
                val newCount = this + 1
                val withFreeSpace = newCount + newCount / 3
                return (if (withFreeSpace > MAX_CAPACITY) newCount else withFreeSpace).toCapacity
            }

        private val Int.leftChild: Int get() = this * 2 + 1

        private val Int.rightChild: Int get() = this * 2 + 2

        private val Int.parent: Int get() = (this - 1) / 2

        private val Int.isOdd: Boolean get() = and(1) == 1

        private val Int.isEven: Boolean get() = and(1) == 0

        private infix fun IntArray.copyFrom(src: IntArray) {
            src.copyInto(this)
        }
    }
}
