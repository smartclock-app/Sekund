package uk.dnpk.sekund.runtime.diagnostics

import io.sentry.Breadcrumb
import io.sentry.SentryEvent
import io.sentry.protocol.Message
import io.sentry.protocol.Request
import io.sentry.protocol.SentryException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SentryScrubberTest {
    @Test
    fun `query strings and sign-in headers never leave the device`() {
        val event = SentryEvent()
        event.request = Request().apply {
            url = "https://api.example.com/data?key=secret"
            queryString = "key=secret"
            cookies = "session=abc"
            headers = mapOf("Authorization" to "Bearer abc", "Cookie" to "session=abc", "Accept" to "application/json")
        }
        event.message = Message().apply { formatted = "GET https://api.example.com/data?key=secret failed" }
        event.exceptions = listOf(SentryException().apply { value = "Client request(GET https://host/p?token=t) invalid" })
        event.breadcrumbs = listOf(Breadcrumb("Fetching https://host/q?apikey=k").apply { setData("url", "https://host/q?apikey=k") })
        event.setExtra("message", "Polling wss://ha.local/api?access_token=t")

        SentryScrubber.scrub(event)

        val request = event.request!!
        assertEquals("https://api.example.com/data?[removed]", request.url)
        assertNull(request.queryString)
        assertNull(request.cookies)
        assertEquals(mapOf("Accept" to "application/json"), request.headers)
        assertEquals("GET https://api.example.com/data?[removed] failed", event.message!!.formatted)
        assertEquals("Client request(GET https://host/p?[removed]) invalid", event.exceptions!!.single().value)
        assertEquals("Fetching https://host/q?[removed]", event.breadcrumbs!!.single().message)
        assertEquals("https://host/q?[removed]", event.breadcrumbs!!.single().getData("url"))
        assertEquals("Polling wss://ha.local/api?[removed]", event.getExtra("message"))
    }
}
