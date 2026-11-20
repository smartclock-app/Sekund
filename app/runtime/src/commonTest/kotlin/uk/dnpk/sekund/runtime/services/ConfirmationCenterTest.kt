package uk.dnpk.sekund.runtime.services

import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ConfirmationCenterTest {
    private val overlays = OverlayCenter()
    private val center = ConfirmationCenter(overlays)

    @Test
    fun `allow answers true and removes the overlay`() = runTest {
        val answer = async { center.ask("Install?", listOf("Contacts: example.com")) }
        runCurrent()

        val pending = center.pending.value.single()
        assertEquals("Install?", pending.title)
        assertEquals(ConfirmationCenter.PRIORITY, OverlayCenter.top(overlays.entries.value)?.overlay?.priority)

        assertTrue(center.answer(pending.id, allow = true))
        assertTrue(answer.await())
        assertTrue(center.pending.value.isEmpty())
        assertTrue(overlays.entries.value.isEmpty())
    }

    @Test
    fun `deny answers false`() = runTest {
        val answer = async { center.ask("Install?", emptyList()) }
        runCurrent()
        center.pending.value.single().answer(allow = false)
        assertFalse(answer.await())
    }

    @Test
    fun `no answer within two minutes counts as deny`() = runTest {
        val answer = async { center.ask("Install?", emptyList()) }
        advanceTimeBy(1.minutes + 59.seconds)
        assertEquals(1, center.pending.value.size)

        advanceTimeBy(2.seconds)
        assertFalse(answer.await())
        assertTrue(overlays.entries.value.isEmpty())
    }

    @Test
    fun `answering an unknown question does nothing`() {
        assertFalse(center.answer("nope", allow = true))
    }
}
