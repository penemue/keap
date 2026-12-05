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
@file:Suppress("unused")

package com.github.penemue.keap

import org.openjdk.jmh.annotations.*
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.math.abs

open class KeapQueueRandomBenchmark : RandomBenchmarkBase() {

    override fun <E> createQueue(c: Collection<E>): Queue<E> = PriorityQueue(c)

    override fun <E> createQueue(capacity: Int): Queue<E> = PriorityQueue(capacity)
}

open class JavaQueueRandomBenchmark : RandomBenchmarkBase() {

    override fun <E> createQueue(c: Collection<E>): Queue<E> = java.util.PriorityQueue(c)

    override fun <E> createQueue(capacity: Int): Queue<E> = java.util.PriorityQueue(capacity)
}

// an element of the peek chain: the least element of each queue holds the index of the next queue to peek
private class Link(private val key: String, val next: Int) : Comparable<Link> {

    override fun compareTo(other: Link) = key.compareTo(other.key)
}

@State(Scope.Thread)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
abstract class RandomBenchmarkBase {

    private companion object {
        private const val PRIORITY_QUEUE_SIZE = 10000
        private const val BATCH_SIZE = 1000
        private const val PEEK_QUEUE_COUNT = 32
        // powers of two, so the indices below wrap around by masking
        private const val RANDOM_STRING_COUNT = 1 shl 20
        private const val INPUT_COUNT = 16
        // offered elements come from the second half of randomStrings, inputs and peek queues from the first one
        private const val OFFERED_BASE = RANDOM_STRING_COUNT / 2
        private const val OFFERED_MASK = RANDOM_STRING_COUNT / 2 - 1
        private val randomStrings: Array<String>

        init {
            val r = Random(1)
            randomStrings = Array(RANDOM_STRING_COUNT) { "0000000000${abs(r.nextLong())}" }
        }

        private fun slice(k: Int) =
            randomStrings.asList().subList(k * PRIORITY_QUEUE_SIZE, (k + 1) * PRIORITY_QUEUE_SIZE)
    }

    private lateinit var inputs: Array<List<String>>
    private lateinit var templates: Array<Queue<String>>
    private lateinit var chain: Array<Queue<Link>>
    private lateinit var queue: Queue<String>
    private var heapifyCount = 0
    private var iterationCount = 0
    private var link = 0
    private var next = 0

    @Setup
    fun setupBenchmark() {
        inputs = Array(INPUT_COUNT) { ArrayList(slice(it)) }
        templates = Array(INPUT_COUNT) { createQueue(inputs[it]) }
        // the chain visits every peek queue once per round, in random order
        val order = (0 until PEEK_QUEUE_COUNT).shuffled(Random(1))
        val successor = IntArray(PEEK_QUEUE_COUNT)
        order.forEachIndexed { j, k -> successor[k] = order[(j + 1) % PEEK_QUEUE_COUNT] }
        chain = Array(PEEK_QUEUE_COUNT) { k ->
            val keys = slice(k)
            val least = keys.min()
            createQueue(keys.map { Link(it, if (it === least) successor[k] else 0) })
        }
    }

    // a batch of poll() or offer() calls starts with a copy of a queue of PRIORITY_QUEUE_SIZE random elements
    // that has room for the batch
    @Setup(Level.Iteration)
    fun setupIteration() {
        val template = templates[iterationCount++ and (INPUT_COUNT - 1)]
        queue = createQueue<String>(PRIORITY_QUEUE_SIZE + BATCH_SIZE).apply { addAll(template) }
    }

    @Benchmark
    @Warmup(iterations = 5, time = 1)
    @Measurement(iterations = 5, time = 1)
    @OutputTimeUnit(TimeUnit.MILLISECONDS)
    @Fork(4)
    fun heapify() = createQueue(inputs[heapifyCount++ and (INPUT_COUNT - 1)])

    // each peek() finds the queue for the next one, so the calls do not overlap and the score is their latency
    @Benchmark
    @Warmup(iterations = 5, time = 1)
    @Measurement(iterations = 5, time = 1)
    @Fork(4)
    fun peek(): Int {
        link = chain[link].peek().next
        return link
    }

    @Benchmark
    @BenchmarkMode(Mode.SingleShotTime)
    @Warmup(iterations = 200, batchSize = BATCH_SIZE)
    @Measurement(iterations = 200, batchSize = BATCH_SIZE)
    @OperationsPerInvocation(BATCH_SIZE)
    @OutputTimeUnit(TimeUnit.NANOSECONDS)
    @Fork(4)
    fun poll(): String? = queue.poll()

    @Benchmark
    @BenchmarkMode(Mode.SingleShotTime)
    @Warmup(iterations = 200, batchSize = BATCH_SIZE)
    @Measurement(iterations = 200, batchSize = BATCH_SIZE)
    @OperationsPerInvocation(BATCH_SIZE)
    @OutputTimeUnit(TimeUnit.NANOSECONDS)
    @Fork(4)
    fun offer() = queue.offer(randomStrings[OFFERED_BASE + (next++ and OFFERED_MASK)])

    abstract fun <E> createQueue(c: Collection<E>): Queue<E>

    abstract fun <E> createQueue(capacity: Int): Queue<E>
}
