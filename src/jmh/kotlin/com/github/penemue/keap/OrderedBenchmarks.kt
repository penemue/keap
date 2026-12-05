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

open class KeapQueueOrderedBenchmark : OrderedBenchmarkBase() {

    override fun createQueue(capacity: Int): Queue<String> = PriorityQueue(capacity)
}

open class JavaQueueOrderedBenchmark : OrderedBenchmarkBase() {

    override fun createQueue(capacity: Int): Queue<String> = java.util.PriorityQueue(capacity)
}

@State(Scope.Thread)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
abstract class OrderedBenchmarkBase {

    private companion object {
        private const val PRIORITY_QUEUE_SIZE = 10000
        private const val BATCH_SIZE = 1000
        // all the values have 18 digits, so the strings are ordered as the values
        private const val MIDDLE = 500000000000000000L

        private fun element(value: Long) = "0000000000$value"
    }

    // increasing elements are greater, and decreasing ones are less, than the middle ones
    private val middleElements = List(PRIORITY_QUEUE_SIZE) { element(MIDDLE + it) }
    private val increasingElements = Array(BATCH_SIZE) { element(MIDDLE + PRIORITY_QUEUE_SIZE + it) }
    private val decreasingElements = Array(BATCH_SIZE) { element(MIDDLE - 1 - it) }
    private lateinit var queue: Queue<String>
    private var next = 0

    @Setup
    fun setupBenchmark() {
        warmUp(createQueue(PRIORITY_QUEUE_SIZE))
    }

    // a batch of offer() calls starts with a new queue of the middle elements that has room for the batch
    @Setup(Level.Iteration)
    fun setupIteration() {
        queue = createQueue(PRIORITY_QUEUE_SIZE + BATCH_SIZE).apply { addAll(middleElements) }
        next = 0
    }

    @Benchmark
    @BenchmarkMode(Mode.SingleShotTime)
    @Warmup(iterations = 200, batchSize = BATCH_SIZE)
    @Measurement(iterations = 200, batchSize = BATCH_SIZE)
    @OperationsPerInvocation(BATCH_SIZE)
    @OutputTimeUnit(TimeUnit.NANOSECONDS)
    @Fork(4)
    fun offerIncreasing() = queue.offer(increasingElements[next++])

    @Benchmark
    @BenchmarkMode(Mode.SingleShotTime)
    @Warmup(iterations = 200, batchSize = BATCH_SIZE)
    @Measurement(iterations = 200, batchSize = BATCH_SIZE)
    @OperationsPerInvocation(BATCH_SIZE)
    @OutputTimeUnit(TimeUnit.NANOSECONDS)
    @Fork(4)
    fun offerDecreasing() = queue.offer(decreasingElements[next++])

    abstract fun createQueue(capacity: Int): Queue<String>
}
