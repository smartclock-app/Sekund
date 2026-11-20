package uk.dnpk.sekund.runtime.links

import io.ktor.http.parseQueryString

/**
 * A `sekund://` link, already checked. Opening one never changes anything by itself: [DeepLinkHandler]
 * always asks the person in front of the screen first (see docs/deep-links.md).
 */
sealed class DeepLink {
    /**
     * `sekund://import?url=<address>`: fetch a file and install it, once allowed on screen. The file can
     * be an old Sekund config.json, a declarative widget (`*.widget.json`, `*.photos.json`) or an auth
     * provider (`*.auth.json`); see [ImportDetector].
     */
    data class Import(val url: String) : DeepLink()

    /**
     * `sekund://pair?client=<name>&id=<pairing id>`: show a pairing PIN for the companion called
     * [clientName]. The companion picks [pairingId] itself, so it can then confirm the PIN with
     * `POST /v1/pair/confirm` without having called `POST /v1/pair` first.
     */
    data class Pair(val clientName: String, val pairingId: String) : DeepLink()
}

/** The answer from [DeepLinks.parse]: the link, or why it can't be used. */
sealed class ParsedLink {
    data class Valid(val link: DeepLink) : ParsedLink()

    data class Invalid(val reason: String) : ParsedLink()
}

/** Reads `sekund://` links. */
object DeepLinks {
    const val SCHEME = "sekund"

    /** True if [text] looks like a Sekund link at all (used to pick it out of command-line arguments). */
    fun isSekundLink(text: String): Boolean = text.startsWith("$SCHEME:", ignoreCase = true)

    fun parse(text: String): ParsedLink {
        val trimmed = text.trim()
        if (!isSekundLink(trimmed)) return ParsedLink.Invalid("Not a sekund:// link")

        // "sekund://import?url=..." → action "import", query "url=..." (a trailing slash is allowed).
        val rest = trimmed.substring(SCHEME.length + 1).removePrefix("//")
        val action = rest.substringBefore('?').trimEnd('/').lowercase()
        val query = parseQueryString(rest.substringAfter('?', missingDelimiterValue = ""))

        return when (action) {
            "import" -> parseImport(query["url"])
            "pair" -> parsePair(query["client"], query["id"])
            "" -> ParsedLink.Invalid("The link doesn't say what to do")
            else -> ParsedLink.Invalid("Sekund doesn't know what '$action' links are")
        }
    }

    private fun parseImport(url: String?): ParsedLink {
        if (url.isNullOrBlank()) return ParsedLink.Invalid("The link has no url=… to import from")
        if (!isWebAddress(url)) return ParsedLink.Invalid("Only http:// and https:// addresses can be imported")
        return ParsedLink.Valid(DeepLink.Import(url))
    }

    private fun parsePair(client: String?, id: String?): ParsedLink {
        val name = client?.trim().orEmpty()
        if (name.isEmpty()) return ParsedLink.Invalid("The link has no client=… name")
        if (id == null || !isPairingId(id)) {
            return ParsedLink.Invalid("The link needs an id=… of 16 to 64 letters, digits, '-' or '_'")
        }
        return ParsedLink.Valid(DeepLink.Pair(clientName = name.take(60), pairingId = id))
    }

    /** True for an absolute http(s) address with a host, e.g. `https://example.com/bins.widget.json`. */
    fun isWebAddress(url: String): Boolean {
        val lower = url.lowercase()
        val afterScheme = when {
            lower.startsWith("https://") -> url.substring(8)
            lower.startsWith("http://") -> url.substring(7)
            else -> return false
        }
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        return host.isNotEmpty() && host.none { char -> char.isWhitespace() }
    }

    private fun isPairingId(id: String): Boolean =
        id.length in 16..64 && id.all { char -> char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char == '-' || char == '_' }
}
