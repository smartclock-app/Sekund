package uk.dnpk.sekund.protocol.api

/**
 * The `sekundcompanion://` deep links the device shows as QR codes, for the companion app to open.
 *
 * - `sekundcompanion://auth?device=<id>&flow=<flowId>`: finish a browser sign-in the device started.
 *   The companion fetches `GET /v1/accounts/flows/{flowId}`, opens its `authorizeUrl`, and sends the
 *   answer to `POST /v1/accounts/flows/{flowId}/code`.
 * - `sekundcompanion://claim?server=<url>&code=<code>`: claim the device on a Sekund server.
 */
object CompanionLinks {
    const val SCHEME = "sekundcompanion"

    /** Finish the authorization-code sign-in [flowId] on the device [deviceId]. */
    fun auth(deviceId: String, flowId: String): String =
        link("auth", "device" to deviceId, "flow" to flowId)

    /** Claim a device with [code] on the server at [serverUrl] (empty if the device doesn't know it). */
    fun claim(serverUrl: String, code: String): String =
        if (serverUrl.isEmpty()) link("claim", "code" to code) else link("claim", "server" to serverUrl, "code" to code)

    private fun link(action: String, vararg params: Pair<String, String>): String =
        "$SCHEME://$action?" + params.joinToString("&") { (name, value) -> "$name=${encode(value)}" }

    /** Percent-encodes everything except the characters that are always safe in a query value. */
    private fun encode(value: String): String {
        val out = StringBuilder()
        for (byte in value.encodeToByteArray()) {
            val char = byte.toInt().toChar()
            // Negative bytes are parts of non-ASCII characters: always encoded.
            val safe = byte >= 0 && (char.isLetterOrDigit() || char in "-._~")
            if (safe) {
                out.append(char)
            } else {
                val code = byte.toInt() and 0xFF
                out.append('%').append(HEX[code shr 4]).append(HEX[code and 0x0F])
            }
        }
        return out.toString()
    }

    private const val HEX = "0123456789ABCDEF"
}
