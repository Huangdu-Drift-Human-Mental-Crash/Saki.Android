package org.hdhmc.saki.data.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryOrderWritesTest {
    @Test
    fun revisionsProtectOverlappingPagesAndEmptyEndsWithoutBlockingOtherRanges() = runTest {
        val writes = LibraryOrderWrites()
        val persisted = mutableListOf<String>()
        val release = CompletableDeferred<Unit>()
        val late = launch {
            release.await()
            writes.write(1, 1, 0, 121) { persisted += "late page" }
            writes.write(1, 1, 0) { persisted += "late prune" }
            writes.write(1, 1, 140, 200) { persisted += "late tail" }
            writes.write(1, 1, 0, 100) { persisted += "other range" }
            writes.write(2, 1) { persisted += "other server" }
        }
        writes.write(1, 2, 100, 130) { persisted += "page" }
        writes.write(1, 3, 130) { persisted += "end" }
        release.complete(Unit)
        late.join()
        writes.write(1, 4) { persisted += "new sync" }
        writes.write(1, 3, 0, 1) { persisted += "late refill" }
        assertEquals(listOf("page", "end", "other range", "other server", "new sync"), persisted)
    }
}
