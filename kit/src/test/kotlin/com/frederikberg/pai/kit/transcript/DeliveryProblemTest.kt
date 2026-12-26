package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.kit.composer.SentMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class DeliveryProblemTest {
    private val sent = SentMessage("Wie lange kocht Reis?", atMs = 100_000, sessionId = "s1")

    private fun header(
        error: String? = "The session did not start.",
        held: Int = 0,
    ) = SessionHeader(null, null, null, null, false, 0, 0, 0, null, error, held)

    private fun problem(
        header: SessionHeader = header(),
        sent: SentMessage? = this.sent,
        lastArrivedAt: Long? = null,
        onItsWay: Boolean = false,
    ) = DeliveryProblem.of(header, sent, "Hallo", lastArrivedAt?.let(Instant::ofEpochMilli), onItsWay)

    @Test
    fun aMessageGivenUpComesWithItsWords() {
        assertEquals("Wie lange kocht Reis?", problem(lastArrivedAt = 90_000)?.text)
        assertEquals("the first message of a session that never began", "Hallo", problem(sent = null)?.text)
        assertNull("sent from another device", problem(sent = null, lastArrivedAt = 90_000)!!.text)
    }

    @Test
    fun anOldFailureIsNoNewsOnceALaterMessageArrivedOrIsOnItsWay() {
        assertNull(problem(lastArrivedAt = 101_000))
        assertNull(problem(onItsWay = true))
        assertNull(problem(header(error = null)))
    }

    @Test
    fun whatTheServerStillHoldsIsTriedAgainByItself() {
        assertEquals(true, problem(header(held = 1), onItsWay = true)?.retries)
    }
}
