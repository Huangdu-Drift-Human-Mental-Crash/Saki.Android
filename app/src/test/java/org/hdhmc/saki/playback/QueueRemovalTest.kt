package org.hdhmc.saki.playback

import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.hdhmc.saki.domain.model.PlaybackSessionState
import org.hdhmc.saki.domain.model.QueueRevision
import org.hdhmc.saki.domain.repository.QueueRemoval
import org.hdhmc.saki.domain.repository.SavedShuffleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class QueueRemovalTest {
    private data class Track(val id: String)

    private val tracks = listOf(Track("same"), Track("next"), Track("same"), Track("current"), Track("last"))

    private fun target(remaining: List<Track>, order: List<Int>? = null) = QueueUndoTarget(
        revision = 7L,
        snapshot = ShuffleQueueSnapshot(
            itemCount = remaining.size,
            identity = shuffleQueueIdentity(remaining.map { ShuffleQueueItemIdentity(1L, it.id) }),
            generation = 42L,
        ),
        displayOrder = order,
        shuffleEnabled = order != null,
        libraryAttached = false,
    )

    @Test
    fun concreteUndoRestoresTheExactOccurrenceOnEitherSideOfPlayback() = runTest {
        for (index in listOf(0, 2, 4)) {
            val plan = requireNotNull(planQueueRemoval(tracks.size, 3, index, 3))
            val remaining = plan.remaining(tracks).toMutableList()
            assertSame(tracks[3], remaining[plan.remainingCurrentIndex])
            val undo = QueueReinsertion(index, tracks[index], target(remaining))
            assertTrue(undo.restore(target(remaining), remaining::add))
            tracks.indices.forEach { assertSame(tracks[it], remaining[it]) }
            assertFalse(undo.restore(target(remaining), remaining::add))
        }
    }

    @Test
    fun currentAndOutOfBoundsRemovalsAreRejected() {
        assertNull(planQueueRemoval(1, 0, 0, 0))
        assertNull(planQueueRemoval(5, 3, 3, 0))
        assertNull(planQueueRemoval(5, -1, 3, 0))
        assertNull(planQueueRemoval(5, 3, -1, 0))
        assertNull(planQueueRemoval(5, 3, 5, 0))
        assertNull(planQueueRemoval(5, 3, 2, 0, listOf(0, 1, 2)))
    }

    @Test
    fun removalCarriesPhysicalOccurrenceAcrossPublicationButNotReplacement() {
        val revision = QueueRevision(7L, 5)
        val pending = PlaybackSessionState(queueRevision = revision)
        val tapped = pending.queueOccurrence(2)
        val shuffled = pending.copy(shuffleOrder = listOf(3, 1, 0, 4, 2))
        assertEquals(tapped, shuffled.queueOccurrence(4))
        assertNotEquals(tapped, shuffled.queueOccurrence(2))
        assertEquals(tracks[tapped.playerIndex].id, tracks[shuffled.queueOccurrence(2).playerIndex].id)
        assertSame(tracks[2], tracks[tapped.playerIndex])
        assertNotEquals(tapped, pending.copy(queueRevision = revision.copy(generation = 8L)).queueOccurrence(2))
        assertNotEquals(tapped, pending.copy(queueRevision = revision.copy(libraryStart = 80)).queueOccurrence(2))
    }

    @Test
    fun shuffledUndoMatchesServiceTraversalEvenAfterPreviousRemovals() = runTest {
        val seed = 312L
        val shuffled = SakiShuffleOrder(6, seed, 1).cloneAndRemove(4, 5) as SakiShuffleOrder
        val order = shuffled.toDisplayOrder()
        val current = order[2]
        for ((displayIndex, playerIndex) in order.withIndex()) {
            if (current == playerIndex) continue
            val plan = requireNotNull(planQueueRemoval(5, current, playerIndex, order.first(), order))
            val shortened = shuffled.cloneAndRemove(playerIndex, playerIndex + 1) as SakiShuffleOrder
            assertEquals(shortened.toDisplayOrder(), plan.remainingOrder)
            assertEquals(shortened.firstIndex, plan.remainingAnchor)
            val remaining = plan.remaining(tracks).toMutableList()
            assertSame(tracks[current], remaining[plan.remainingCurrentIndex])
            val state = target(remaining, plan.remainingOrder)
            val undo = QueueReinsertion(playerIndex, tracks[playerIndex], state)
            assertTrue(undo.restore(state, remaining::add))
            val restored = requireNotNull(SakiShuffleOrder.fromTraversal(order, remaining.size, seed))
            assertEquals(order, restored.toDisplayOrder())
            assertSame(tracks[playerIndex], remaining[restored.toDisplayOrder()[displayIndex]])
            assertEquals(shuffled.getNextIndex(current), restored.getNextIndex(current))
        }
    }

    @Test
    fun shuffleCanBeRestoredAfterShrinkingToOneItem() {
        val original = SakiShuffleOrder(2, 7L, 1)
        val plan = requireNotNull(planQueueRemoval(2, 0, 1, 1, original.toDisplayOrder()))
        assertNull(plan.remainingOrder)
        assertEquals(0, plan.remainingCurrentIndex)
        assertEquals(0, plan.remainingAnchor)
        val inserted = original.cloneAndRemove(1, 2).cloneAndInsert(1, 1) as SakiShuffleOrder
        assertEquals(listOf(0, 1), inserted.toDisplayOrder())
        val restored = requireNotNull(SakiShuffleOrder.fromTraversal(original.toDisplayOrder(), inserted.length, 7L))
        assertEquals(listOf(1, 0), restored.toDisplayOrder())
        assertEquals(1, restored.getPreviousIndex(0))
    }

    @Test
    fun identicalPreEditQueueCannotAcknowledgeReinsertionBeforeTheTaggedItemArrives() {
        val snapshot = ShuffleQueueSnapshot(6, "same", 42L)
        val target = ShuffleQueueTarget(6, "same", 42L, insertionIndex = 0, insertionToken = "undo")
        val original = SakiShuffleOrder(6, 312L, 1)
        val inserted = original.cloneAndRemove(0, 1).cloneAndInsert(0, 1) as SakiShuffleOrder
        assertEquals(4, inserted.getNextIndex(1))
        assertFalse(target.matches(snapshot))
        assertFalse(target.matches(snapshot) { "previous-undo" })
        assertFalse(target.matches(snapshot.copy(itemCount = 5)) { "undo" })
        assertTrue(target.matches(snapshot) { index -> "undo".takeIf { index == 0 } })
        val restored = requireNotNull(SakiShuffleOrder.fromTraversal(original.toDisplayOrder(), inserted.length, 312L))
        assertEquals(0, restored.getNextIndex(1))
        assertEquals(1, restored.getPreviousIndex(0))
    }

    @Test
    fun editedTraversalSurvivesRebuildOnlyOnTheMatchingQueue() {
        val edited = SakiShuffleOrder(6, 312L, 1).cloneAndRemove(4, 5) as SakiShuffleOrder
        val snapshot = target(tracks).snapshot
        val saved = SavedShuffleState(312L, 1, snapshot.identity, edited.toDisplayOrder())
        assertEquals(listOf(1, 0, 2, 4, 3), edited.toDisplayOrder())
        assertEquals(4, SavedShuffleState(312L, 1).restoreOrder(snapshot)?.getNextIndex(1))
        val restored = requireNotNull(saved.restoreOrder(snapshot.copy(generation = 99L)))
        assertEquals(edited.toDisplayOrder(), restored.toDisplayOrder())
        assertEquals(0, restored.getNextIndex(1))
        assertNull(saved.restoreOrder(target(tracks.reversed()).snapshot))
        assertNull(saved.restoreOrder(snapshot.copy(itemCount = 4)))
        assertNull(saved.copy(order = listOf(1, 0, 0, 4, 3)).restoreOrder(snapshot))
        assertNull(saved.copy(order = listOf(1, 0, 2, 4, 5)).restoreOrder(snapshot))
        assertNull(saved.copy(anchorIndex = 0).restoreOrder(snapshot))
    }

    @Test
    fun deferredEditsUseOriginalBuildIndicesAndAdjustCurrentAndShuffleAnchor() = runTest {
        val first = requireNotNull(planQueueRemoval(5, 3, 0, 2))
        val retained = first.remaining(tracks.indices.toList())
        assertEquals(listOf(1, 2, 3, 4), retained)
        assertEquals(2, first.remainingCurrentIndex)
        assertEquals(1, first.remainingAnchor)
        for (index in listOf(1, 3)) {
            val second = requireNotNull(planQueueRemoval(4, first.remainingCurrentIndex, index, first.remainingAnchor))
            val removal = PendingRemoval(index, retained[index], first.remainingAnchor)
            val remaining = second.remaining(retained).map(tracks::get).toMutableList()
            assertSame(tracks[3], remaining[second.remainingCurrentIndex])
            if (index == 1) assertEquals(second.remainingCurrentIndex, second.remainingAnchor)
            val built = removal.resolvedItem(tracks.take(3), tracks.drop(4))
            assertSame(tracks[retained[index]], built)
            val undo = QueueReinsertion(removal.playerIndex, built, target(remaining))
            assertTrue(undo.restore(target(remaining), remaining::add))
            retained.forEachIndexed { position, original -> assertSame(tracks[original], remaining[position]) }
        }
    }

    @Test
    fun pendingUndoFollowsNavigationAndRejectsSupersededEdits() = runTest {
        val removal = PendingRemoval(1, 2, 3)
        val newer = PendingRemoval(1, 2, 3)
        var restored = false
        val restore = { restored = true }
        assertFalse(removal.undo(newer, true, restore) { error("Stale edit must not wait") })
        assertFalse(removal.undo(null, false, restore) { error("Expansion already failed") })
        assertFalse(restored)
        removal.select(2, isFailureRecovery = false)
        assertEquals(3, removal.restoredAnchor)
        removal.select(0, isFailureRecovery = false)
        assertEquals(0, removal.restoredAnchor)
        removal.select(2, isFailureRecovery = true)
        assertEquals(0, removal.restoredAnchor)
        assertEquals(3, removal.restoredIndex(2))
        assertTrue(removal.undo(removal, true, restore) { error("The placeholder is still active") })
        assertTrue(restored)
    }

    @Test
    fun overlappingUndoWaitsForExpansionAndCancellationDoesNotConsumeIt() = runTest {
        val expanding = PendingRemoval(0, 0, 1)
        val remaining = tracks.drop(1).toMutableList()
        val undo = QueueReinsertion(0, tracks.first(), target(remaining))
        val gate = CompletableDeferred<Unit>()
        val expansion = launch {
            gate.await()
            expanding.expandedUndo = QueueRemoval { undo.restore(target(remaining), remaining::add) }
        }
        fun request() = async(start = CoroutineStart.UNDISPATCHED) {
            expanding.undo(expanding, false, { error("Already inserted") }, expansion::join)
        }
        val cancelled = request()
        val waiting = request()
        assertFalse(waiting.isCompleted)
        cancelled.cancelAndJoin()
        assertEquals(tracks.drop(1), remaining)
        gate.complete(Unit)
        assertTrue(waiting.await())
        assertEquals(tracks, remaining)
        assertFalse(expanding.undo(null, false, { error("Already expanded") }) { error("Already expanded") })
    }

    @Test
    fun replacementCancelsExpansionWhileUndoIsWaiting() = runTest {
        val removal = PendingRemoval(0, 0, 1)
        val gate = CompletableDeferred<Unit>()
        val expansion = launch(start = CoroutineStart.UNDISPATCHED) {
            gate.await()
            removal.expandedUndo = QueueRemoval { error("Must not insert into replacement") }
        }
        val waiting = async(start = CoroutineStart.UNDISPATCHED) {
            removal.undo(removal, false, { error("Already expanded") }, expansion::join)
        }
        assertFalse(waiting.isCompleted)
        expansion.cancelAndJoin()
        gate.complete(Unit)
        assertFalse(waiting.await())
    }

    @Test
    fun failedOrCancelledAcknowledgementRollsBackOnlyTheNewInsertion() = runTest {
        val expected = tracks.drop(1)
        val state = target(expected, listOf(1, 0, 3, 2))
        for (cancelled in listOf(false, true)) {
            val remaining = expected.toMutableList()
            val ack = CompletableDeferred<Boolean>()
            val undo = async(start = CoroutineStart.UNDISPATCHED) {
                QueueReinsertion(0, tracks.first(), state).restore(
                    current = state,
                    insert = remaining::add,
                    confirm = ack::await,
                    rollback = { remaining.removeAt(it) },
                )
            }
            assertFalse(undo.isCompleted)
            assertSame(tracks.first(), remaining.first())
            if (cancelled) {
                undo.cancelAndJoin()
            } else {
                ack.complete(false)
                assertFalse(undo.await())
            }
            expected.forEachIndexed { index, track -> assertSame(track, remaining[index]) }
            assertEquals(expected.size, remaining.size)
        }
    }

    @Test
    fun detachedLibraryUndoRequiresTheSameConcreteWindowAndGeneration() = runTest {
        val remaining = tracks.drop(1).toMutableList()
        val detached = target(remaining)
        val undo = QueueReinsertion(0, tracks.first(), detached)
        assertFalse(undo.restore(detached.copy(libraryAttached = true), remaining::add))
        assertFalse(undo.restore(detached.copy(snapshot = detached.snapshot.copy(generation = 43L)), remaining::add))
        assertTrue(undo.restore(detached, remaining::add))
        assertEquals(tracks, remaining)
    }

    @Test
    fun changedContentsRevisionOrShuffleCannotInsertEvenForAnIdenticalReplacement() = runTest {
        val remaining = tracks.dropLast(1)
        val original = target(remaining, listOf(2, 1, 0, 3))
        val undo = QueueReinsertion(4, tracks.last(), original)
        val changed = listOf(
            original.copy(revision = 8L),
            original.copy(snapshot = target(remaining.reversed()).snapshot),
            original.copy(snapshot = target(remaining.drop(1)).snapshot),
            original.copy(displayOrder = listOf(1, 2, 0, 3)),
            original.copy(shuffleEnabled = false),
        )
        changed.forEach { state -> assertFalse(undo.restore(state, insert = { _, _ -> error("Stale insertion") })) }
    }
}
