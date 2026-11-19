package uk.dnpk.sekund.protocol.diagnostics

/**
 * What error reports (Sentry, see docs/diagnostics.md) must never carry, shared by the app and the server.
 *
 * - **Query strings**: API keys and tokens often travel in them (`?key=...`, `?access_token=...`), and
 *   they turn up in error messages, e.g. "Client request(GET https://host/path?key=abc) invalid".
 * - **The `Authorization` and `Cookie` headers** (and `Set-Cookie`), which carry sign-ins.
 */
object ReportScrubbing {
    /** What a removed query string is replaced with, so the report still shows there was one. */
    const val REMOVED: String = "[removed]"

    // A URL with a query string: scheme://anything-without-spaces-or-?, then ?query up to a space, quote or #.
    private val urlWithQuery = Regex("""([a-zA-Z][a-zA-Z0-9+.-]*://[^\s?#"'<>]+)\?[^\s#"'<>)]*""")

    private val secretHeaders = setOf("authorization", "proxy-authorization", "cookie", "set-cookie")

    /** [text] with the query string of every URL in it replaced by [REMOVED]. */
    fun scrubText(text: String): String = urlWithQuery.replace(text) { match -> "${match.groupValues[1]}?$REMOVED" }

    /** True for headers whose value must never be sent: `Authorization`, `Cookie`... (any case). */
    fun isSecretHeader(name: String): Boolean = name.lowercase() in secretHeaders
}
