package org.hdhmc.saki.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder
import org.hdhmc.saki.domain.repository.SavedShuffleState

/**
 * A [ShuffleOrder] that places [anchorIndex] first, then shuffles the rest
 * deterministically using [seed]. Same seed + count + anchor always produces
 * the same order.
 */
@UnstableApi
class SakiShuffleOrder(
    private val shuffled: IntArray,
    private val indexInShuffled: IntArray,
    private val seed: Long,
) : ShuffleOrder {

    constructor(length: Int, seed: Long, anchorIndex: Int) : this(
        shuffled = buildShuffledArray(
            length,
            seed,
            anchorIndex.coerceIn(0, (length - 1).coerceAtLeast(0)),
        ),
        seed = seed,
    )

    private constructor(shuffled: IntArray, seed: Long) : this(
        shuffled = shuffled,
        indexInShuffled = IntArray(shuffled.size).also { inv ->
            for (i in shuffled.indices) inv[shuffled[i]] = i
        },
        seed = seed,
    )

    override fun getLength(): Int = shuffled.size

    override fun getFirstIndex(): Int =
        if (shuffled.isEmpty()) C.INDEX_UNSET else shuffled[0]

    override fun getLastIndex(): Int =
        if (shuffled.isEmpty()) C.INDEX_UNSET else shuffled[shuffled.lastIndex]

    override fun getNextIndex(index: Int): Int {
        val pos = indexInShuffled.getOrElse(index) { return C.INDEX_UNSET }
        return if (pos + 1 < shuffled.size) shuffled[pos + 1] else C.INDEX_UNSET
    }

    override fun getPreviousIndex(index: Int): Int {
        val pos = indexInShuffled.getOrElse(index) { return C.INDEX_UNSET }
        return if (pos > 0) shuffled[pos - 1] else C.INDEX_UNSET
    }

    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder {
        val newLength = shuffled.size + insertionCount
        val newShuffled = IntArray(newLength)
        var destPos = 0
        // Copy existing, shifting indices >= insertionIndex
        for (originalIndex in shuffled) {
            newShuffled[destPos++] = if (originalIndex >= insertionIndex) originalIndex + insertionCount else originalIndex
        }
        // Append new indices at the end of shuffle order
        for (i in 0 until insertionCount) {
            newShuffled[destPos++] = insertionIndex + i
        }
        return SakiShuffleOrder(newShuffled, seed)
    }

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder {
        val removeCount = indexToExclusive - indexFrom
        val newShuffled = shuffled
            .filter { it < indexFrom || it >= indexToExclusive }
            .map { if (it >= indexToExclusive) it - removeCount else it }
            .toIntArray()
        return SakiShuffleOrder(newShuffled, seed)
    }

    override fun cloneAndClear(): ShuffleOrder = SakiShuffleOrder(IntArray(0), seed)

    override fun cloneAndSet(insertionCount: Int, startIndex: Int): ShuffleOrder {
        if (insertionCount == 0) return cloneAndClear()

        // Media3 supplies the new start index for a whole-playlist replacement. Rebuild the same
        // deterministic permutation family around that item instead of using the interface's
        // default clear + linear insert implementation.
        val anchor = startIndex
            .takeIf { it in 0 until insertionCount }
            ?: getFirstIndex().takeIf { it in 0 until insertionCount }
            ?: 0
        return SakiShuffleOrder(insertionCount, seed, anchor)
    }

    /** Traverses the shuffle order and returns the list of player indices in display order. */
    fun toDisplayOrder(): List<Int> {
        return shuffled.toList()
    }

    companion object {
        internal fun fromTraversal(order: List<Int>, count: Int, seed: Long): SakiShuffleOrder? {
            if (order.size != count) return null
            val seen = BooleanArray(count)
            for (index in order) {
                if (index !in seen.indices || seen[index]) return null
                seen[index] = true
            }
            return SakiShuffleOrder(order.toIntArray(), seed)
        }

        private fun buildShuffledArray(length: Int, seed: Long, anchorIndex: Int): IntArray {
            if (length == 0) return IntArray(0)
            val rest = (0 until length).filter { it != anchorIndex }
                .shuffled(kotlin.random.Random(seed))
            return IntArray(length) { i ->
                if (i == 0) anchorIndex else rest[i - 1]
            }
        }
    }
}

@UnstableApi
internal fun SavedShuffleState.restoreOrder(queue: ShuffleQueueSnapshot): SakiShuffleOrder? {
    if (queue.itemCount <= 1) return null
    if (queueIdentity == null && order == null) return SakiShuffleOrder(queue.itemCount, seed, anchorIndex)
    if (queueIdentity != queue.identity || order == null || order.firstOrNull() != anchorIndex) return null
    return SakiShuffleOrder.fromTraversal(order, queue.itemCount, seed)
}
