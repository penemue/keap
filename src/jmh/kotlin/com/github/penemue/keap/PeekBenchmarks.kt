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

open class KeapQueuePeekBenchmark : PeekBenchmarkBase() {

    override fun <E> createQueue(c: Collection<E>): Queue<E> = PriorityQueue(c)
}

open class JavaQueuePeekBenchmark : PeekBenchmarkBase() {

    override fun <E> createQueue(c: Collection<E>): Queue<E> = java.util.PriorityQueue(c)
}

// an element of the peek chain: the least element of each queue holds the index of the next queue to peek
private class Link(private val key: String, val next: Int) : Comparable<Link> {

    override fun compareTo(other: Link) = key.compareTo(other.key)
}

@State(Scope.Thread)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
abstract class PeekBenchmarkBase {

    private companion object {
        private const val PRIORITY_QUEUE_SIZE = 10000
        private const val QUEUE_COUNT = 32
    }

    private lateinit var chain: Array<Queue<Link>>
    private var link = 0

    @Setup
    fun setupBenchmark() {
        warmUp(createQueue(emptyList<String>()))
        val r = Random(1)
        // the chain visits every queue once per round, in random order
        val order = (0 until QUEUE_COUNT).shuffled(r)
        val successor = IntArray(QUEUE_COUNT)
        order.forEachIndexed { j, k -> successor[k] = order[(j + 1) % QUEUE_COUNT] }
        chain = Array(QUEUE_COUNT) { k ->
            val keys = List(PRIORITY_QUEUE_SIZE) { "0000000000${abs(r.nextLong())}" }
            val least = keys.min()
            createQueue(keys.map { Link(it, if (it === least) successor[k] else 0) })
        }
    }

    // each peek() finds the queue for the next one, so the calls do not overlap and the score is their latency
    @Benchmark
    @Warmup(iterations = 5, time = 1)
    @Measurement(iterations = 5, time = 1)
    @Fork(4)
    fun peek(): Int {
        link = chain[link].peek().next
        return link
    }

    abstract fun <E> createQueue(c: Collection<E>): Queue<E>
}
