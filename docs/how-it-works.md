# How Keap Works

This document explains what the keap-based [`PriorityQueue`](../src/main/kotlin/com/github/penemue/keap/PriorityQueue.kt)
stores, how each operation works, and why it needs fewer comparisons than a binary heap. One small queue of eight
elements runs through the whole text, so every step can be checked by hand.

## The idea

A binary heap keeps its elements in a single array and keeps moving them around to maintain the heap order. Keap
leaves the elements almost where they arrived. They live in one array, `queue`, in arrival order. On top of it, keap
maintains a separate *tournament tree*, `heap`. Each node of the tree remembers the winner of its subtree, that is,
its least element. The root remembers the winner of the whole queue.

The tree pays off because results of past matches are kept. When an element arrives or leaves, only the matches on
its path to the root are replayed, and many of them are decided without comparing anything.

## A queue of eight elements

Let us create a queue with capacity 8 and offer it eight numbers:

```kotlin
val q = PriorityQueue<Int>(capacity = 8)
listOf(5, 3, 8, 1, 7, 2, 6, 4).forEach { q.offer(it) }
```

This is what the queue looks like afterwards:

```
                         heap[0] = 2  →  queue[2] = 1
                   /                         \
        heap[1] = 2  →  1                 heap[2] = 4  →  2
          /         \                       /         \
    leaf 3          leaf 4            leaf 5          leaf 6       virtual, not stored
    pair 0          pair 1            pair 2          pair 3
   [ 3 | 5 ]       [ 1 | 8 ]         [ 2 | 7 ]       [ 4 | 6 ]     queue
     0   1           2   3             4   5           6   7       slot indices
```

Read it from the bottom up:

- **`queue = [3, 5, 1, 8, 2, 7, 4, 6]`.** The eight slots form four pairs. In every pair, the lesser element sits in
  the even slot. In this example, every pair was swapped on arrival, because each second element was less than the
  first.
- **The pairs are the leaves of the tree.** The winner of a pair is always in its even slot, so there is nothing to
  store for a leaf. Leaves exist only as numbers in index arithmetic.
- **`heap = [2, 2, 4]`.** The three stored nodes hold slot indices, not elements. An arrow in the picture shows the
  element in that slot.
  - `heap[1]` is the match between pairs 0 and 1: 3 against 1, so it holds slot 2.
  - `heap[2]` is the match between pairs 2 and 3: 2 against 4, so it holds slot 4.
  - `heap[0]` is the final: 1 against 2, so it holds slot 2.
- **`peek()` returns 1**, the element in slot `heap[0]`.

The rest of the document explains each part of the picture and how the operations change it.

## The `queue` array

`queue` is an array of elements whose size, the capacity, is always a power of two between 4 and 2<sup>30</sup>.
Its slots are grouped into pairs: pair *p* consists of slots 2*p* and 2*p* + 1.

Every pair follows one rule. It is either empty, or it holds one element in its even slot, or it holds two elements
with the lesser one in the even slot. If the two elements are equal, the one that arrived first takes the even slot.

A new element always goes into slot `nextFree`, which lies past every occupied slot. Elements therefore stand
in arrival order, except for swaps inside a pair. Removals leave holes behind. Keap does not fill them right away;
they disappear during *compaction*, described below.

## The `heap` array: a tournament tree

With capacity *c*, the queue has *c* / 2 pairs. A complete binary tree with *c* / 2 leaves has *c* / 2 − 1 internal
nodes in log<sub>2</sub> *c* − 1 levels, and these are exactly what `heap` stores. The example has two levels:
`heap[0]` and `heap[1..2]`. The nodes are laid out the same way as in a binary heap: the root is `heap[0]`, and the
children of node *j* are 2*j* + 1 and 2*j* + 2.

Each node holds the slot index of the least element in its subtree, or `NIL` (−1) if the subtree is empty. Winners
of pairs are always in even slots, so every index stored in the tree is even.

The number of stored nodes is called `heapSize`. If the leaves were stored, they would continue the numbering of the
nodes from `heapSize` on. In the example, `heapSize = 3`, so the leaves are 3 to 6. Leaf `heapSize + p` stands for
pair *p*, whose winner is in slot 2*p*. A few formulas connect the two arrays:

| From                                     | To                          | Formula                                |
|------------------------------------------|-----------------------------|----------------------------------------|
| node *j*                                 | its children                | 2*j* + 1, 2*j* + 2                     |
| node *j*                                 | its parent                  | (*j* − 1) / 2                          |
| node *j* on the lowest stored level      | even slots of its two pairs | (2*j* + 1 − `heapSize`) × 2 and (2*j* + 2 − `heapSize`) × 2 |
| slot *i*                                 | node above its pair         | (*i* / 2 + `heapSize` − 1) / 2         |

All divisions round down. In the code, these formulas are `leftChild`, `rightChild`, `parent`, `queueLeftChild`,
`queueRightChild` and `queueParent`.

When two winners in a match are equal, the left one wins. The left subtree covers lower slots, and among equal
elements a lower slot means an earlier arrival, so this rule is what makes keap stable (see [Stability](#stability)).

Besides the two arrays, the queue caches the element in slot `heap[0]` in the field `least`.

## `peek`

`peek()` returns `least`. It performs no comparisons and does not even touch the arrays, unless a comparator failure
has left the tree stale (see [When the comparator throws](#when-the-comparator-throws)).

## `offer`

The new element goes into slot `nextFree`. What happens next depends on whether the slot is odd or even.

**The second element of a pair (odd slot).** The newcomer is compared with its neighbour in the even slot.

- If the newcomer is not less, it simply takes the odd slot. The winner of the pair has not changed, so the tree is
  not touched. That is the whole `offer`, with one comparison.
- If the newcomer is less, the two swap places. The pair now has a new winner, smaller than the old one, and the
  newcomer walks up the tree.

**The first element of a pair (even slot).** The newcomer is alone in its pair and therefore its winner. It walks up
the tree.

**Walking up.** The pair's winner has become smaller, or the pair was empty before, so the newcomer may win matches
higher up. At every node on its path to the root, the newcomer either wins for free or plays one match:

1. **It wins without a comparison** if the node's winner came from the newcomer's side, or if the node was empty.
   The old winner from that side beat everything on the other side, and the newcomer has displaced it.
2. **Otherwise, it plays the winner of the other side.** If it wins, it moves on to the parent. If it loses, the node
   keeps its winner, and so do all nodes above it, so the walk stops.

On random input, the newcomer usually loses within a level or two, so `offer` needs a constant number of comparisons
on average. The worst case is a newcomer that beats everything while the winner of every node on its path came from
the other side. It then plays one match inside its pair and one at every level of the tree: log<sub>2</sub> *c*
comparisons in total.

Here is how the example queue was built:

| Offer | Slot | What happens                                                                         | Comparisons |
|:-----:|:----:|--------------------------------------------------------------------------------------|:-----------:|
|   5   |  0   | Pair 0 and the whole tree were empty: 5 wins everywhere for free                     |      0      |
|   3   |  1   | 3 < 5, swap. 5 was the winner all the way up, so 3 takes its place for free          |      1      |
|   8   |  2   | Pair 1 was empty. At `heap[1]`, 8 loses to 3: stop                                   |      1      |
|   1   |  3   | 1 < 8, swap. At `heap[1]`, 1 beats 3. The winner of `heap[0]` came from `heap[1]`, so 1 wins there for free | 2 |
|   7   |  4   | `heap[2]` was empty: 7 wins it for free. At `heap[0]`, 7 loses to 1: stop            |      1      |
|   2   |  5   | 2 < 7, swap. 7 was the winner of `heap[2]`, so 2 wins it for free. At `heap[0]`, 2 loses to 1: stop | 2 |
|   6   |  6   | Pair 3 was empty. At `heap[2]`, 6 loses to 2: stop                                   |      1      |
|   4   |  7   | 4 < 6, swap. At `heap[2]`, 4 loses to 2: stop                                        |      2      |

Eight offers have cost ten comparisons.

## `poll`

The least element is in slot `heap[0]`. That slot is even, the start of some pair. `poll()` works in two steps:

1. **Take the element out.** The neighbour from the odd slot, if there is one, moves into the even slot. The
   neighbour was not less than the removed element, so the pair stays valid without a comparison.
2. **Walk up.** The winner of the pair has become larger, or the pair has become empty. The removed element was the
   overall winner, so every node on the path to the root held it, and each of them replays its match between the
   winners of its two children. A match costs one comparison, or none if one side is empty.

That costs at most one comparison per level of the tree, log<sub>2</sub> *c* − 1 in total. A binary heap moves its
last element to the root and sifts it down, at two comparisons per level: one between the children and one against
the sifted element. Keap needs only one: there is no element to sift down, so each node on the path simply takes the
lesser of its children's winners.

Let us poll the example queue. The 1 leaves slot 2, and the 8 moves from slot 3 into slot 2. `heap[1]` replays pairs
0 and 1: 3 against 8, slot 0 wins. `heap[0]` replays its children: 3 against 2, slot 4 wins. Two comparisons, and the
queue looks like this:

```
                         heap[0] = 4  →  queue[4] = 2
                   /                         \
        heap[1] = 0  →  3                 heap[2] = 4  →  2
          /         \                       /         \
    pair 0          pair 1            pair 2          pair 3
   [ 3 | 5 ]       [ 8 | · ]         [ 2 | 7 ]       [ 4 | 6 ]
     0   1           2   3             4   5           6   7
```

Slot 3 is now a hole.

## Holes, compaction and growth

`poll()` and `remove()` leave holes, and `offer()` only ever appends at `nextFree`. Sooner or later, `nextFree`
reaches the end of the array, and the next `offer()` has to make room first. It computes a capacity: the elements
already in the queue plus the new one, plus a reserve of one third of that sum, rounded up to a power of two. If
this does not exceed the current capacity, the queue is compacted in place. Otherwise, it moves to a larger array,
compacting the elements if there are holes and copying them as they are if there are none.

**Compaction** moves all elements to the beginning of an array, the same one or a new one, keeping their order, and
then rebuilds the tree from scratch. Elements end up in different pairs, so the rebuild also puts each pair in order
again. A rebuild of *n* elements costs exactly *n* − 1 comparisons, see the next section. Compaction in `offer()`
leaves room for at least *n* / 3 more offers, so its rebuild adds fewer than three comparisons per offer on average.

**Growth without holes** needs no compaction and costs no comparisons at all. The elements are copied as they are,
and the old tree is reused. Capacities are powers of two, so the old tree becomes the leftmost subtree of the new one.
Its nodes are copied level by level, the new nodes above the old root receive the old root's winner, and the right
part of the new tree is empty.

**Shrinking** happens in `poll()`. If the queue would become less than one third full, `poll()` first compacts the
elements into the smallest array that fits them, and only then takes out the least element. The smaller array gets
no reserve, so an `offer()` soon after shrinking may have to compact again.

Continuing the example, let us poll once more and then offer 9. The second poll takes out the 2 from slot 4, the 7
moves into its place, and slot 5 becomes another hole:

```
[ 3 | 5 ]  [ 8 | · ]  [ 7 | · ]  [ 4 | 6 ]
```

Now `nextFree` is 8, the end of the array. Six elements, the new one and a reserve of two do not fit into eight
slots, so the queue moves into a new array of 16 slots. Because of the holes, the old tree cannot be reused. The six
elements are copied compactly, the 8 and the 7 meet in pair 1 and swap, and the tree is rebuilt with five comparisons.
The 9 then lands in slot 6 and loses its first match to the 4. Six comparisons in total:

```
[ 3 | 5 ]  [ 7 | 8 ]  [ 4 | 6 ]  [ 9 | · ]  [ · | · ]  [ · | · ]  [ · | · ]  [ · | · ]
```

## Building the tree from scratch

The tree is built from scratch by the constructor that takes a collection, after deserialization and after every
compaction, whether in place, into a larger array or into a smaller one. In all these cases, the elements occupy the
beginning of the array without holes. The build goes bottom up:

1. Put every pair in order: if the element in the odd slot is strictly less than its neighbour, swap them. That is one
   comparison per full pair.
2. Fill the lowest stored level of the tree by matching neighbouring pairs, then every level above it by matching the
   winners of the children. Whoever plays against an empty pair or subtree wins without a comparison.

Each comparison is one match, and each match eliminates one element from the contest. With *n* elements, there are
exactly *n* − 1 eliminations before a single winner remains, so building the tree costs exactly *n* − 1 comparisons
for any input, random or sorted. A binary heap gets by with that few only on favourable input, such as sorted input;
on random input, it needs about 1.9 times as many.

## Removing an arbitrary element, and the iterator

`remove(element)` and `contains(element)` scan `queue` slot by slot, just like `java.util.PriorityQueue` does.

- **An element in an odd slot** is simply cleared. The winner of its pair does not change, so the tree is not touched
  and no comparisons are needed.
- **An element in an even slot** is removed the same way as in `poll()`: the neighbour moves in, and the walk up
  replays the matches. The walk stops at the first node whose winner is someone else, because that winner is not
  affected. This usually happens long before the root.

The iterator walks `queue` slot by slot and skips holes, so it returns the elements in no particular order. When
`Iterator.remove()` removes an element from an even slot, the neighbour moves into that slot, so the iterator visits
the slot once more to avoid skipping the neighbour. As usual, the iterator fails fast if the queue is modified
behind its back.

## Stability

Equal elements leave the queue in the order they entered it. Three facts make this work:

1. **Among equal elements, slot order is arrival order.** New elements are appended at the end, elements in a pair
   swap only if the newcomer is strictly less, and compaction keeps the order of elements. The rebuild that follows
   compaction swaps a pair only if the odd element is strictly less.
2. **In a match between equal winners, the lower slot wins.**
3. Therefore, whenever equal elements meet in a match, the one that arrived first wins, and it leaves the queue
   first.

## When the comparator throws

If the comparator throws an exception, the operation that called it leaves the elements of the queue unchanged.

- **`offer`** performs all comparisons on the path first and writes the new winners into the tree only after all of
  them have succeeded. If a comparison fails, the swap in the pair, if there was one, is undone, and the newcomer is
  removed.
- **`poll`** shrinks the array before it takes out the element, so a failure during shrinking loses nothing. If the
  walk up fails, the removed element and its neighbour are put back.
- **A failed rebuild** keeps every element, but some pairs may be out of order and the tree is inconsistent. The
  queue marks the tree as stale, and the next operation that needs the tree rebuilds it.

## Summary

| Operation                 | Comparisons                                                              |
|---------------------------|--------------------------------------------------------------------------|
| Build from *n* elements   | exactly *n* − 1                                                          |
| `peek`                    | none, unless the tree is stale                                           |
| `offer`                   | constant on average, log<sub>2</sub> *c* at worst, plus a rebuild after compaction |
| `poll`                    | log<sub>2</sub> *c* − 1 at most, plus a rebuild when it shrinks the array |
| `remove(element)`         | a linear scan without comparisons, then one per tree level at most       |
| `contains(element)`       | a linear scan without comparisons                                        |

Memory consists of the `queue` array of *c* references and the `heap` array of *c* / 2 − 1 integers, where the
capacity *c* is a power of two no less than the number of elements. The [readme](../readme.md) compares the memory
footprint and the number of comparisons with `java.util.PriorityQueue`.
