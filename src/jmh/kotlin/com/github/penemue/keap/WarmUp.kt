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

import java.util.*
import kotlin.math.abs

private const val WARM_UP_QUEUE_SIZE = 10000
private const val WARM_UP_OPERATIONS = 400000
// a power of two, so the indices into warmUpStrings wrap around by masking
private const val WARM_UP_STRING_COUNT = 1 shl 16

private val warmUpStrings = Random(2).let { r -> Array(WARM_UP_STRING_COUNT) { "0000000000${abs(r.nextLong())}" } }

// runs a random mix of offer(), poll() and peek() on a queue of about WARM_UP_QUEUE_SIZE elements, so that
// every benchmark measures the queue compiled with the profile of a mixed workload rather than of its own operation
internal fun warmUp(queue: Queue<String>) {
    val r = Random(3)
    repeat(WARM_UP_OPERATIONS) {
        if (queue.size < WARM_UP_QUEUE_SIZE || r.nextBoolean()) {
            queue.offer(warmUpStrings[it and (WARM_UP_STRING_COUNT - 1)])
        } else {
            queue.poll()
        }
        queue.peek()
    }
}
