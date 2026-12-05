package io.github.pulidovpe.sonoteca.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class QueueMovesTest {
    @Test
    fun playNextGoesRightAfterTheCurrentTrack() {
        // cola [A,B,C,D] con B sonando
        assertEquals(2, QueueMoves.playNextTarget(from = 3, current = 1, size = 4)) // D pasa a seguir a B: [A,B,D,C]
        assertEquals(1, QueueMoves.playNextTarget(from = 0, current = 1, size = 4)) // A pasa a seguir a B: [B,A,C,D]
    }

    @Test
    fun playNextDoesNothingForTheCurrentOrTheAlreadyNextTrack() {
        assertNull(QueueMoves.playNextTarget(from = 1, current = 1, size = 4))
        assertNull(QueueMoves.playNextTarget(from = 2, current = 1, size = 4))
        assertNull(QueueMoves.playNextTarget(from = 9, current = 1, size = 4))
        assertNull(QueueMoves.playNextTarget(from = 0, current = -1, size = 4))
    }

    @Test
    fun moveToEndIsNullOnlyForTheLastOrOutOfRange() {
        assertEquals(3, QueueMoves.endTarget(0, 4))
        assertEquals(3, QueueMoves.endTarget(2, 4))
        assertNull(QueueMoves.endTarget(3, 4))
        assertNull(QueueMoves.endTarget(-1, 4))
        assertNull(QueueMoves.endTarget(4, 4))
    }

    @Test
    fun moveMatchesPlayerSemanticsAndKeepsTheRest() {
        val queue = listOf("A", "B", "C", "D")
        assertEquals(listOf("A", "B", "D", "C"), QueueMoves.move(queue, 3, 2))
        assertEquals(listOf("B", "A", "C", "D"), QueueMoves.move(queue, 0, 1))
        assertEquals(listOf("B", "C", "D", "A"), QueueMoves.move(queue, 0, 3))
        assertEquals(listOf("D", "A", "B", "C"), QueueMoves.move(queue, 3, 0))
        assertSame(queue, QueueMoves.move(queue, 2, 2))
        assertSame(queue, QueueMoves.move(queue, 4, 0))
        assertSame(queue, QueueMoves.move(queue, 0, -1))
    }

    @Test
    fun theTargetsGiveTheExpectedQueueWhenApplied() {
        val queue = listOf("A", "B", "C", "D", "E")
        val current = 2 // suena C
        val afterC = QueueMoves.move(queue, 4, QueueMoves.playNextTarget(4, current, queue.size)!!)
        assertEquals(listOf("A", "B", "C", "E", "D"), afterC)
        val beforeC = QueueMoves.move(queue, 0, QueueMoves.playNextTarget(0, current, queue.size)!!)
        assertEquals(listOf("B", "C", "A", "D", "E"), beforeC) // C pasó a la posición 0 y A va justo después
    }
}
