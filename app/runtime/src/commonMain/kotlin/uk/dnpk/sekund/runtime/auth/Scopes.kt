package uk.dnpk.sekund.runtime.auth

/**
 * Small helpers for OAuth scopes: what an account was granted, and what to ask for when it signs in again.
 */
internal object Scopes {
    /**
     * Some services answer with a longer name for a scope than the one asked for. Google, for example,
     * grants `email` as `https://www.googleapis.com/auth/userinfo.email`. Either name counts as granted.
     */
    private val sameAs = mapOf(
        "email" to "https://www.googleapis.com/auth/userinfo.email",
        "profile" to "https://www.googleapis.com/auth/userinfo.profile",
    )

    /**
     * The scopes a sign-in was granted. A token answer without a `scope` field means "exactly what you
     * asked for" (RFC 6749 section 5.1), so [requested] is used then.
     */
    fun granted(answeredScope: String?, requested: List<String>, separator: String): List<String> {
        if (answeredScope.isNullOrBlank()) return requested
        // Split on the provider's separator, and on spaces too (some answer with spaces whatever they were sent).
        return answeredScope.split(separator, " ").map { scope -> scope.trim() }.filter { scope -> scope.isNotEmpty() }.distinct()
    }

    /** The scopes in [wanted] that [granted] doesn't cover. */
    fun missing(wanted: Collection<String>, granted: Collection<String>): Set<String> =
        wanted.filter { scope -> !isGranted(scope, granted) }.toSet()

    private fun isGranted(scope: String, granted: Collection<String>): Boolean {
        if (granted.contains(scope)) return true
        val longName = sameAs[scope] ?: return false
        return granted.contains(longName)
    }

    /** Every scope of [lists], each once, in the order first seen. */
    fun union(vararg lists: Collection<String>): List<String> {
        val all = LinkedHashSet<String>()
        for (list in lists) all.addAll(list)
        return all.toList()
    }
}
