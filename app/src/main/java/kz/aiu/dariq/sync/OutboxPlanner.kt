package kz.aiu.dariq.sync

import kz.aiu.dariq.data.OutboxOperation
import kz.aiu.dariq.data.OutboxState

/**
 * Chooses which queued operations go into the next POST /api/v1/sync. Pure, so ordering rules are
 * unit-tested:
 * - queue order is kept, so a medicine is created before its favourite or schedule, and a schedule
 *   before its dose logs;
 * - at most one operation per entity per batch: the next one needs the version the first returns;
 * - an entity with an unresolved conflict or rejection is held back until the user decides.
 */
object OutboxPlanner {
    const val MAX_BATCH = 50

    fun nextBatch(queue: List<OutboxOperation>, limit: Int = MAX_BATCH): List<OutboxOperation> {
        val blocked = queue.filter { it.state != OutboxState.PENDING }.mapTo(HashSet()) { it.entityId }
        val inBatch = HashSet<String>()
        val batch = mutableListOf<OutboxOperation>()
        for (operation in queue.sortedBy { it.seq }) {
            if (batch.size == limit) break
            if (operation.state != OutboxState.PENDING || operation.entityId in blocked) continue
            if (!inBatch.add(operation.entityId)) {
                // A later change of an entity already in this batch waits for the next round.
                blocked += operation.entityId
                continue
            }
            batch += operation
        }
        return batch
    }
}
