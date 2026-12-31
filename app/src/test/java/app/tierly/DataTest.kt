package app.tierly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DataTest {
    private fun item(id: String, path: String = id) = Item(id, "", 0, path)
    private fun board(vararg ids: String) = Board("b", "Games", listOf(Tier("S", 0xFFFF6B5A)), ids.map { item(it) })

    @Test fun deletedPicturesGoToTheTrash() {
        val gone = removed(listOf(board("1", "2")), listOf(board("2")))
        assertEquals(listOf("1"), gone.single().items.map { it.id })
    }

    @Test fun deletedBoardIsKeptWhole() {
        assertEquals(2, removed(listOf(board("1", "2")), emptyList()).single().items.size)
        assertTrue(removed(listOf(board("1")), listOf(board("1"))).isEmpty())
    }

    @Test fun sameFileIsNotAddedTwice() {
        fun file(text: String) = File.createTempFile("t", "img").apply { writeText(text); deleteOnExit() }.path
        val added = unseen(listOf(item("1", file("a"))), listOf(item("2", file("a")), item("3", file("b"))))
        assertEquals(listOf("3"), added.map { it.id })
    }

    @Test fun numbersAreNotCaptions() {
        assertFalse(caption("438768"))
        assertTrue(caption("GTA 6"))
    }
}
