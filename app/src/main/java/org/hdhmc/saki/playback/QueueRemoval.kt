package org.hdhmc.saki.playback

import org.hdhmc.saki.domain.repository.QueueRemoval

internal data class QueueRemovalPlan(
    val playerIndex: Int,
    val remainingCurrentIndex: Int,
    val remainingAnchor: Int,
    val remainingOrder: List<Int>?,
) {
    fun <Item> remaining(items: List<Item>): List<Item> = items.filterIndexed { index, _ -> index != playerIndex }
}

internal fun planQueueRemoval(
    itemCount: Int,
    currentIndex: Int,
    playerIndex: Int,
    anchor: Int,
    order: List<Int>? = null,
): QueueRemovalPlan? {
    val indices = 0 until itemCount
    if (currentIndex !in indices || playerIndex !in indices || playerIndex == currentIndex) return null
    if (order != null && (order.size != itemCount || playerIndex !in order)) return null
    fun shifted(index: Int) = if (index > playerIndex) index - 1 else index
    val current = shifted(currentIndex)
    val remainingOrder = order?.takeIf { itemCount > 2 }?.filterNot { it == playerIndex }?.map(::shifted)
    return QueueRemovalPlan(
        playerIndex = playerIndex,
        remainingCurrentIndex = current,
        remainingAnchor = remainingOrder?.first() ?: if (anchor == playerIndex) current else shifted(anchor),
        remainingOrder = remainingOrder,
    )
}

internal class PendingRemoval(val playerIndex: Int, val buildIndex: Int, originalAnchor: Int) {
    var restoredAnchor = originalAnchor
        private set
    var expandedUndo: QueueRemoval? = null

    fun restoredIndex(index: Int): Int = if (index >= playerIndex) index + 1 else index

    fun select(index: Int, isFailureRecovery: Boolean) {
        if (!isFailureRecovery) restoredAnchor = restoredIndex(index)
    }

    fun <Item> resolvedItem(before: List<Item>, after: List<Item>): Item =
        if (buildIndex < before.size) before[buildIndex] else after[buildIndex - before.size - 1]

    suspend fun undo(
        active: PendingRemoval?,
        placeholder: Boolean,
        restorePending: () -> Unit,
        awaitExpansion: suspend () -> Unit,
    ): Boolean {
        if (active != null && active !== this) return false
        if (active === this && placeholder) {
            restorePending()
            return true
        }
        if (active === this) awaitExpansion()
        return expandedUndo?.undo() == true
    }
}

internal data class QueueUndoTarget(
    val revision: Long,
    val snapshot: ShuffleQueueSnapshot,
    val displayOrder: List<Int>?,
    val shuffleEnabled: Boolean,
    val libraryAttached: Boolean,
)

internal class QueueReinsertion<Item>(
    private val index: Int,
    private val item: Item,
    private val target: QueueUndoTarget,
) {
    suspend fun restore(
        current: QueueUndoTarget,
        insert: (Int, Item) -> Unit,
        confirm: suspend () -> Boolean = { true },
        rollback: (Int) -> Unit = {},
    ): Boolean {
        if (current != target || current.libraryAttached || index !in 0..current.snapshot.itemCount) return false
        if (current.shuffleEnabled != (current.displayOrder != null)) return false
        if (current.displayOrder != null && current.displayOrder.size != current.snapshot.itemCount) return false
        var committed = false
        try {
            insert(index, item)
            committed = confirm()
            return committed
        } finally {
            if (!committed) rollback(index)
        }
    }
}
