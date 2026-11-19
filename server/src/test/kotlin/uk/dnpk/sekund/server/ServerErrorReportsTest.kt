package uk.dnpk.sekund.server

import io.sentry.SentryEvent
import io.sentry.protocol.Request
import io.sentry.protocol.SentryException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ServerErrorReportsTest {
    @Test
    fun `query strings and sign-in headers are scrubbed`() {
        val event = SentryEvent()
        event.request = Request().apply {
            url = "https://sekund.example.org/oauth/google/callback?code=secret"
            queryString = "code=secret"
            headers = mapOf("Authorization" to "Bearer abc", "Cookie" to "s=1", "User-Agent" to "test")
        }
        event.exceptions = listOf(SentryException().apply { value = "POST https://oauth2.example.com/token?client_secret=x failed" })

        ServerErrorReports.scrub(event)

        assertEquals("https://sekund.example.org/oauth/google/callback?[removed]", event.request!!.url)
        assertNull(event.request!!.queryString)
        assertEquals(mapOf("User-Agent" to "test"), event.request!!.headers)
        assertEquals("POST https://oauth2.example.com/token?[removed] failed", event.exceptions!!.single().value)
    }
}
