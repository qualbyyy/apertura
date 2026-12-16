package dev.qualbyy.drdlauncher

import dev.qualbyy.drdlauncher.data.ChecklistLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecklistLogicTest {

    @Test
    fun parsesTogglesAddsAndClearsChecklistItems() {
        val raw = """
            [x] сдать макет
            [ ] купить плёнку
            созвон в 19:00
            - [X] отправить бэкап
        """.trimIndent()

        val parsed = ChecklistLogic.parse(raw)
        assertEquals(4, parsed.size)
        assertTrue(parsed[0].done)
        assertEquals("сдать макет", parsed[0].text)
        assertFalse(parsed[1].done)
        assertFalse(parsed[2].done)
        assertTrue(parsed[3].done)

        val toggled = ChecklistLogic.toggleAt(raw, 1)
        val afterToggle = ChecklistLogic.parse(toggled)
        assertTrue(afterToggle[1].done)

        val added = ChecklistLogic.addItem(toggled, "купить кофе")
        assertEquals(5, ChecklistLogic.parse(added).size)

        val cleared = ChecklistLogic.clearCompleted(added)
        val remaining = ChecklistLogic.parse(cleared)
        assertEquals(2, remaining.size)
        assertEquals(listOf("созвон в 19:00", "купить кофе"), remaining.map { it.text })
    }
}
