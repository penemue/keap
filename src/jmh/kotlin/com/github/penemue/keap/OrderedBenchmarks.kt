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
import org.openjdk.jmh.infra.Blackhole
import java.util.*
import java.util.concurrent.TimeUnit

open class KeapQueueOrderedBenchmark : OrderedBenchmarkBase() {

    override fun createQueue(): Queue<String> {
        return PriorityQueue()
    }
}

open class JavaQueueOrderedBenchmark : OrderedBenchmarkBase() {

    override fun createQueue(): Queue<String> {
        return java.util.PriorityQueue()
    }
}

@State(Scope.Thread)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
abstract class OrderedBenchmarkBase {

    private companion object {
        private const val PRIORITY_QUEUE_SIZE = 10000
        private const val BATCH_SIZE = 1000
        // all the values have 18 digits, so the strings are ordered as the values
        private const val MIDDLE = 500000000000000000L
    }

    private lateinit var queue: Queue<String>
    private var increasingCounter = MIDDLE + PRIORITY_QUEUE_SIZE / 2
    private var decreasingCounter = MIDDLE - PRIORITY_QUEUE_SIZE / 2
    private lateinit var increasingElements: Array<String>
    private lateinit var decreasingElements: Array<String>
    private var next = 0

    @Setup
    fun setupBenchmark() {
        queue = createQueue()
        // increasing elements are greater, and decreasing ones are less, than these
        for (value in decreasingCounter until increasingCounter) {
            queue.offer("0000000000$value")
        }
    }

    // a batch of offer() calls starts with a queue of PRIORITY_QUEUE_SIZE elements
    @Setup(Level.Iteration)
    fun setupIteration() {
        while (queue.size > PRIORITY_QUEUE_SIZE) {
            queue.poll()
        }
        increasingElements = Array(BATCH_SIZE) { "0000000000${++increasingCounter}" }
        decreasingElements = Array(BATCH_SIZE) { "0000000000${--decreasingCounter}" }
        next = 0
    }

    @Benchmark
    @BenchmarkMode(Mode.SingleShotTime)
    @Warmup(iterations = 200, batchSize = BATCH_SIZE)
    @Measurement(iterations = 200, batchSize = BATCH_SIZE)
    @OperationsPerInvocation(BATCH_SIZE)
    @OutputTimeUnit(TimeUnit.NANOSECONDS)
    @Fork(4)
    fun offerIncreasing(bh: Blackhole) {
        bh.consume(queue.offer(increasingElements[next++]))
    }

    @Benchmark
    @BenchmarkMode(Mode.SingleShotTime)
    @Warmup(iterations = 200, batchSize = BATCH_SIZE)
    @Measurement(iterations = 200, batchSize = BATCH_SIZE)
    @OperationsPerInvocation(BATCH_SIZE)
    @OutputTimeUnit(TimeUnit.NANOSECONDS)
    @Fork(4)
    fun offerDecreasing(bh: Blackhole) {
        bh.consume(queue.offer(decreasingElements[next++]))
    }

    abstract fun createQueue(): Queue<String>
}
