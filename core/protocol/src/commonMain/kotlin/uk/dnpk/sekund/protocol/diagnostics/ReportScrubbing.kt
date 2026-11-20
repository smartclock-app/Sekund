package uk.dnpk.sekund.protocol.diagnostics

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What error reports (Sentry, see docs/diagnostics.md) must never carry, shared by the app and the server.
 *
 * - **Query strings**: API keys and tokens often travel in them (`?key=...`, `?access_token=...`), and
 *   they turn up in error messages, e.g. "Client request(GET https://host/path?key=abc) invalid".
 * - **The file excerpt in JSON errors**: kotlinx.serialization ends its error messages with
 *   `JSON input: <part of the file>`, which can be a definition's client secret or an API key.
 * - **The `Authorization` and `Cookie` headers** (and `Set-Cookie`), which carry sign-ins.
 * - **Secret-looking JSON values** in files that leave the device (the diagnostics zip): any text or
 *   number whose key mentions a secret, password, token or API key, e.g. a fixed OAuth client's `secret`.
 */
object ReportScrubbing {
    /** What a removed query string is replaced with, so the report still shows there was one. */
    const val REMOVED: String = "[removed]"

    // A URL with a query string: scheme://anything-without-spaces-or-?, then ?query up to a space, quote or #.
    private val urlWithQuery = Regex("""([a-zA-Z][a-zA-Z0-9+.-]*://[^\s?#"'<>]+)\?[^\s#"'<>)]*""")

    // Keys whose values are removed by scrubJson: "secret", "clientSecret", "password", "accessToken", "apiKey", "api_key"...
    private val secretKey = Regex("secret|password|passwd|token|api_?key", RegexOption.IGNORE_CASE)

    // kotlinx.serialization's "JSON input: ..." excerpt, which runs to the end of the message.
    private val jsonInput = Regex("""JSON input: [\s\S]*""")

    private val secretHeaders = setOf("authorization", "proxy-authorization", "cookie", "set-cookie")

    /**
     * [text] with the query string of every URL in it, and any `JSON input: ...` excerpt (to the end of
     * the text), replaced by [REMOVED]. Scrub one message at a time: the excerpt runs to the end.
     */
    fun scrubText(text: String): String {
        val withoutExcerpt = jsonInput.replace(text, "JSON input: $REMOVED")
        return urlWithQuery.replace(withoutExcerpt) { match -> "${match.groupValues[1]}?$REMOVED" }
    }

    /** True for headers whose value must never be sent: `Authorization`, `Cookie`... (any case). */
    fun isSecretHeader(name: String): Boolean = name.lowercase() in secretHeaders

    /** True for JSON keys whose value is never shared: `secret`, `clientSecret`, `password`, `accessToken`, `apiKey`... */
    fun isSecretKey(name: String): Boolean = secretKey.containsMatchIn(name)

    /**
     * [element] with every secret-looking value (see [isSecretKey]) replaced by [REMOVED], and URL query
     * strings removed from every text value. Objects and lists under a secret-looking key are kept and
     * scrubbed in turn (e.g. a theme's `tokens` holds colours, not secrets).
     */
    fun scrubJson(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(element.mapValues { (key, value) -> scrubValue(key, value) })
        is JsonArray -> JsonArray(element.map { item -> scrubJson(item) })
        is JsonPrimitive -> if (element.isString) JsonPrimitive(scrubText(element.content)) else element
    }

    private fun scrubValue(key: String, value: JsonElement): JsonElement {
        val isText = value is JsonPrimitive && value !is JsonNull
        if (isText && isSecretKey(key)) return JsonPrimitive(REMOVED)
        return scrubJson(value)
    }
}
