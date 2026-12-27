package kz.aiu.dariq.sync

import kz.aiu.dariq.data.OutboxOperation
import kz.aiu.dariq.data.OutboxState
import kz.aiu.dariq.data.SyncEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class OutboxPlannerTest {
    private fun op(seq: Long, entity: String, type: String = SyncEntity.SCHEDULE, state: String = OutboxState.PENDING) =
        OutboxOperation(seq = seq, operationId = "op-$seq", entityType = type, entityId = entity, state = state)

    @Test fun keepsQueueOrderSoParentsGoFirst() {
        val queue = listOf(op(3, "log", SyncEntity.DOSE_LOG), op(1, "med", SyncEntity.MEDICINE), op(2, "sched"))
        assertEquals(listOf(1L, 2L, 3L), OutboxPlanner.nextBatch(queue).map { it.seq })
    }

    @Test fun oneOperationPerEntityPerBatch() {
        val queue = listOf(op(1, "a"), op(2, "b"), op(3, "a"), op(4, "c"))
        assertEquals(listOf(1L, 2L, 4L), OutboxPlanner.nextBatch(queue).map { it.seq })
    }

    @Test fun conflictBlocksLaterChangesOfSameEntity() {
        val queue = listOf(op(1, "a", state = OutboxState.CONFLICT), op(2, "a"), op(3, "b"))
        assertEquals(listOf(3L), OutboxPlanner.nextBatch(queue).map { it.seq })
    }

    @Test fun rejectedOperationIsNotResent() {
        val queue = listOf(op(1, "a", state = OutboxState.REJECTED), op(2, "b"))
        assertEquals(listOf(2L), OutboxPlanner.nextBatch(queue).map { it.seq })
    }

    @Test fun respectsServerBatchLimit() {
        val queue = (1L..120L).map { op(it, "e$it") }
        assertEquals(50, OutboxPlanner.nextBatch(queue).size)
        assertEquals(10, OutboxPlanner.nextBatch(queue, 10).size)
    }

    @Test fun emptyQueueGivesEmptyBatch() {
        assertEquals(emptyList<OutboxOperation>(), OutboxPlanner.nextBatch(emptyList()))
    }
}
