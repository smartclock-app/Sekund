package uk.dnpk.sekund.protocol.api

import kotlin.test.Test
import kotlin.test.assertEquals

class CompanionLinksTest {
    @Test
    fun authLinkCarriesDeviceAndFlow() {
        assertEquals("sekundcompanion://auth?device=dev_1&flow=Ab-c_9", CompanionLinks.auth("dev_1", "Ab-c_9"))
    }

    @Test
    fun claimLinkEncodesTheServerAddress() {
        assertEquals(
            "sekundcompanion://claim?server=https%3A%2F%2Fsekund.example.org%3A8443&code=K7QM-3XRP",
            CompanionLinks.claim("https://sekund.example.org:8443", "K7QM-3XRP"),
        )
    }

    @Test
    fun claimLinkWithoutAServerHasOnlyTheCode() {
        assertEquals("sekundcompanion://claim?code=K7QM-3XRP", CompanionLinks.claim("", "K7QM-3XRP"))
    }

    @Test
    fun nonAsciiIsEncodedAsUtf8() {
        assertEquals("sekundcompanion://claim?code=%C3%A9%20x", CompanionLinks.claim("", "é x"))
    }
}
