# Keap

[![Build](https://github.com/penemue/keap/actions/workflows/build.yml/badge.svg)](https://github.com/penemue/keap/actions/workflows/build.yml)
[![JitPack](https://jitpack.io/v/penemue/keap.svg)](https://jitpack.io/#penemue/keap)
[![Last Release](https://img.shields.io/github/release-date/penemue/keap.svg?logo=github)](https://github.com/penemue/keap/releases/latest)
[![Apache License 2.0](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](http://www.apache.org/licenses/LICENSE-2.0.html)
[![Pure Kotlin](https://img.shields.io/badge/100%25-kotlin-orange.svg)](https://kotlinlang.org)

Keap is a heap data structure written in [Kotlin](http://kotlinlang.org), similar to a
[binary heap](https://en.wikipedia.org/wiki/Binary_heap). It separately maintains the queue of elements and a
[tournament tree](http://www.geeksforgeeks.org/tournament-tree-and-binary-heap) atop the queue.

Keap is stable, that is, it keeps initial order of equal elements.

It is faster than binary heap in terms of the number of comparisons. For any kind of input (random or ordered) of
size `n`, the *heapify* procedure requires exactly `n - 1` comparisons. Binary heap reaches this number of
comparisons only for favourable input, such as ordered input. For random input, compared to binary heap, keap does
approximately 1.9 times fewer comparisons to *heapify*, 1.5 times fewer to *offer*, and 1.9 times fewer to *poll*.
However, an array-backed keap consumes 1.5 to 3 times more memory than an array-backed binary heap, about 2 times on
average.

Performance summary of keap and binary heap (both array-backed) is as follows:

|             | Keap average    | Keap worst case | Binary heap average | Binary heap worst case |
|-------------|-----------------|-----------------|---------------------|------------------------|
| Heapify     | exactly *n - 1* | exactly *n - 1* | *Θ*(*n*)            | *Θ*(*n*)               |
| Peek        | *Θ*(1)          | *Θ*(1)          | *Θ*(1)              | *Θ*(1)                 |
| Poll        | *Θ*(log *n*)    | *Θ*(log *n*)    | *Θ*(log *n*)        | *Θ*(log *n*)           |
| Offer       | *Θ*(1)          | *Θ*(log *n*)    | *Θ*(1)              | *Θ*(log *n*)           |
| Memory used | *Θ*(*n*)        | *Θ*(*n*)        | exactly *n*         | exactly *n*            |

To learn how keap works under the hood, see [How Keap Works](docs/how-it-works.md).

Here are two applications: a keap-based `PriorityQueue` as a replacement for `java.util.PriorityQueue` and the
*Keapsort* sorting algorithm. Both might be useful in two cases:

1. stability is a must;
1. comparing elements is a rather heavyweight operation (e.g., it requires a database access).

## PriorityQueue
PriorityQueue is a keap-based stable replacement of `java.util.PriorityQueue`.

## Keapsort
Keapsort is a [Heapsort](https://en.wikipedia.org/wiki/Heapsort) with a keap used instead of a binary heap. It is a
comparison-based sorting algorithm with a worst-case [O](https://en.wikipedia.org/wiki/Big_O_notation)(*n* log *n*)
runtime. Since keap is a stable priority queue, Keapsort is stable as well. Unlike Heapsort, Keapsort does not have
an in-place version.

Like Heapsort, Keapsort produces its first output after [Θ](https://en.wikipedia.org/wiki/Big_O_notation)(*n*)
comparisons. For Keapsort, the least element is known after exactly `n - 1` comparisons. To sort random input
completely, Keapsort does about half as many comparisons as Heapsort, and about as many as
[Mergesort](https://en.wikipedia.org/wiki/Merge_sort) and [Timsort](https://en.wikipedia.org/wiki/Timsort): within 3%
of either, depending on the input size. [Quicksort](https://en.wikipedia.org/wiki/Quicksort) does 25% to 60% more
comparisons than Keapsort on random input, depending on how it chooses pivots, and 1.5 to 2 times more on ordered
input.

Like Heapsort, Keapsort is not a modern-CPU-friendly algorithm because it has poor data-cache performance.

Like Heapsort, Keapsort does not seem to parallelize well.


## Benchmarks
The [JMH Gradle Plugin](https://github.com/melix/jmh-gradle-plugin) (plugin id `me.champeau.jmh`) is used to build
and run benchmarks. The benchmark scores below were captured on an Apple M4 Pro CPU running macOS 15.8 with
OpenJDK 26.0.2.1 and java parameters `-Xms1g -Xmx1g`. To get results in your environment, run:

    ./gradlew clean jar jmh

For both `java.util.PriorityQueue` and the keap-based PriorityQueue, there are three types of benchmarks. The queue
elements are strings about 30 characters long with a constant 10-character prefix, and the queue size is 10000.

 1. Benchmarks measuring operations on random elements: *heapify* (building the queue from a collection), *offer*,
 and *poll*. Each batch of 1000 *offer* or *poll* calls starts with a copy of a queue of random elements.
 1. Benchmarks measuring offering of ordered elements: *offerIncreasing* (successively increasing elements) and
 *offerDecreasing* (successively decreasing elements). Each batch of 1000 calls starts with a new queue, and the
 offered elements are greater or less, respectively, than its elements.
 1. The *peek* benchmark measuring the latency of *peek*. It follows a chain of 32 queues in which the least element
 of each queue names the next queue to peek, so the calls do not overlap.

Before the measurement, every benchmark runs a random mix of *offer*, *poll*, and *peek* calls, so the JIT compiler
profiles a mixed workload rather than the measured operation alone.

Results grouped for easy review are as follows. Building the queue from collections of random elements:
```
Benchmark                                   Mode  Cnt    Score   Error   Units
JavaQueueRandomBenchmark.heapify           thrpt   20    6.747 ± 0.058  ops/ms
KeapQueueRandomBenchmark.heapify           thrpt   20   14.762 ± 0.502  ops/ms
```
Offering and polling random elements:
```
Benchmark                                   Mode  Cnt    Score   Error   Units
JavaQueueRandomBenchmark.offer                ss  800   24.677 ± 0.806   ns/op
JavaQueueRandomBenchmark.poll                 ss  800  162.552 ± 2.361   ns/op
KeapQueueRandomBenchmark.offer                ss  800   22.578 ± 0.913   ns/op
KeapQueueRandomBenchmark.poll                 ss  800  141.829 ± 1.979   ns/op
```
Peeking at the least element:
```
Benchmark                                   Mode  Cnt    Score   Error   Units
JavaQueuePeekBenchmark.peek                thrpt   20  114.353 ± 3.907  ops/us
KeapQueuePeekBenchmark.peek                thrpt   20  168.725 ± 2.535  ops/us
```
Offering ordered elements:
```
Benchmark                                   Mode  Cnt    Score   Error   Units
JavaQueueOrderedBenchmark.offerDecreasing     ss  800   42.826 ± 1.381   ns/op
JavaQueueOrderedBenchmark.offerIncreasing     ss  800    5.091 ± 0.216   ns/op
KeapQueueOrderedBenchmark.offerDecreasing     ss  800   25.425 ± 0.514   ns/op
KeapQueueOrderedBenchmark.offerIncreasing     ss  800    6.929 ± 0.234   ns/op
```
The *heapify* and *peek* scores are operations per millisecond and per microsecond, respectively, so higher is better.
All other scores are nanoseconds per call, so lower is better.

## Download

### JitPack
[![JitPack](https://jitpack.io/v/penemue/keap.svg)](https://jitpack.io/#penemue/keap)

Any commit, branch, or tag of this repository can be consumed as a Maven artifact via
[JitPack](https://jitpack.io/#penemue/keap).

```kotlin
// in Gradle project (Kotlin DSL)
repositories {
    maven(url = "https://jitpack.io")
}
dependencies {
    implementation("com.github.penemue:keap:0.5.0")
}
```
```xml
<!-- in Maven project -->
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>
<dependency>
    <groupId>com.github.penemue</groupId>
    <artifactId>keap</artifactId>
    <version>0.5.0</version>
</dependency>
```

### Maven Central
Versions up to and including `0.3.0` are available from
[Maven Central](https://central.sonatype.com/artifact/com.github.penemue/keap). Newer releases are published via
JitPack (see above).

```xml
<!-- in Maven project -->
<dependency>
    <groupId>com.github.penemue</groupId>
    <artifactId>keap</artifactId>
    <version>0.3.0</version>
</dependency>
```
```kotlin
// in Gradle project (Kotlin DSL)
dependencies {
    implementation("com.github.penemue:keap:0.3.0")
}
```

## Building from Source
[Gradle](https://gradle.org) is used to build, test, and run benchmarks. The library requires JDK 8+ and can be used
from [Kotlin](https://kotlinlang.org) 2.1+. The project itself is built with Kotlin 2.4.0; running Gradle requires
JDK 17+, and JDK 8 for the tests is downloaded automatically. To build the project, run:


    ./gradlew

## ToDo

- A tree-backed version of keap could be exposed as an immutable/persistent/lock-free heap data structure.
In addition, it could support a heap-merge operation in
[Θ](https://en.wikipedia.org/wiki/Big_O_notation)(*1*) time.
