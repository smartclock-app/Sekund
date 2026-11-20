package uk.dnpk.sekund.runtime.links

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import uk.dnpk.sekund.protocol.SekundJson
import uk.dnpk.sekund.protocol.auth.AuthDefinitionParser
import uk.dnpk.sekund.protocol.auth.AuthMethodDefinition
import uk.dnpk.sekund.protocol.auth.AuthProviderDefinition
import uk.dnpk.sekund.protocol.auth.DefinitionIssue
import uk.dnpk.sekund.protocol.declarative.DeclarativeDefinition
import uk.dnpk.sekund.protocol.declarative.DeclarativeParser
import uk.dnpk.sekund.protocol.declarative.DefinitionKind
import uk.dnpk.sekund.runtime.legacy.LegacyImporter

/**
 * What a fetched file will do if it's installed, in words for the confirmation screen.
 *
 * @property what e.g. "Widget" or "Sign-in provider".
 * @property name the definition's name, e.g. "Bin day".
 * @property hosts the addresses it will contact (empty for an old config).
 * @property notes anything else worth knowing before allowing it, e.g. "Replaces an installed widget".
 */
data class ImportSummary(
    val what: String,
    val name: String,
    val hosts: List<String>,
    val notes: List<String> = emptyList(),
)

/** A fetched file, recognised (or not) by [ImportDetector]. */
sealed class DetectedImport {
    /** An old Sekund config.json: replaces the whole config (after a backup). */
    data class LegacyConfig(val text: String, val summary: ImportSummary) : DetectedImport()

    /** A declarative widget or photo source, installed as `<config>/widgets/<id>.*.json`. */
    data class Widget(val id: String, val text: String, val summary: ImportSummary) : DetectedImport()

    /** A sign-in provider, installed as `<config>/auth-providers/<id>.auth.json`. */
    data class AuthProvider(val id: String, val text: String, val summary: ImportSummary) : DetectedImport()

    /** Not something Sekund can install, or a broken definition. */
    data class Unusable(val reason: String) : DetectedImport()
}

/**
 * Works out what a file fetched for `sekund://import` (or `definitions.installFromUrl`) is.
 *
 * The file name decides first (`*.auth.json`, `*.widget.json`, `*.photos.json`), so a broken definition
 * gets its own parser's error messages. Otherwise the content decides: an old config has `widgets` and
 * no `instances`, a declarative definition has a `manifest`, an auth provider has `methods` and `baseUrls`.
 */
object ImportDetector {
    /** Same leniency as the definition parsers: comments and trailing commas are fine. */
    @OptIn(ExperimentalSerializationApi::class)
    private val json: Json = Json(from = SekundJson) {
        allowComments = true
        allowTrailingComma = true
    }

    fun detect(url: String, text: String): DetectedImport {
        val fileName = url.substringBefore('?').substringBefore('#').substringAfterLast('/').lowercase()
        return when {
            fileName.endsWith(".auth.json") -> authProvider(text)
            isDefinitionFile(fileName) -> widget(text)
            else -> byContent(text)
        }
    }

    private fun byContent(text: String): DetectedImport {
        val parsed = parseObject(text) ?: return DetectedImport.Unusable("That file isn't JSON")
        return when {
            LegacyImporter.isLegacy(parsed) -> legacyConfig(parsed, text)
            parsed.containsKey("manifest") -> widget(text)
            parsed.containsKey("methods") && parsed.containsKey("baseUrls") -> authProvider(text)
            else -> DetectedImport.Unusable(
                "Sekund doesn't know what this file is. It can install an old Sekund config.json, a widget " +
                    "(*.widget.json, *.photos.json, *.calendar.json) or a sign-in provider (*.auth.json).",
            )
        }
    }

    private fun legacyConfig(old: JsonObject, text: String): DetectedImport {
        val plan = LegacyImporter.plan(old)
        val notes = mutableListOf("Replaces the whole current setup (a backup of config.json is kept)")
        notes.add("${plan.config.instances.size} widgets, ${plan.accounts.size} connected accounts")
        val summary = ImportSummary(what = "Settings from the old Sekund app", name = "config.json", hosts = emptyList(), notes = notes)
        return DetectedImport.LegacyConfig(text, summary)
    }

    /** A declarative definition's usual file name: widget, photo source or calendar source. */
    private fun isDefinitionFile(fileName: String): Boolean =
        fileName.endsWith(".widget.json") || fileName.endsWith(".photos.json") || fileName.endsWith(".calendar.json")

    private fun widget(text: String): DetectedImport {
        val parsed = DeclarativeParser.parse(text)
        val definition = parsed.definition ?: return DetectedImport.Unusable(problemsIn("widget", parsed.issues))
        return DetectedImport.Widget(definition.manifest.id, text, widgetSummary(definition))
    }

    private fun authProvider(text: String): DetectedImport {
        val parsed = AuthDefinitionParser.parse(text)
        val definition = parsed.definition ?: return DetectedImport.Unusable(problemsIn("sign-in provider", parsed.issues))
        return DetectedImport.AuthProvider(definition.id, text, authSummary(definition))
    }

    private fun widgetSummary(definition: DeclarativeDefinition): ImportSummary {
        val what = when (definition.kind) {
            DefinitionKind.Widget -> "Widget"
            DefinitionKind.PhotoSource -> "Photo source"
            DefinitionKind.CalendarSource -> "Calendar source"
        }
        val notes = mutableListOf<String>()
        val providers = definition.manifest.requires.auth.map { requirement -> requirement.provider }
        if (providers.isNotEmpty()) notes.add("Signs in with: ${providers.joinToString(", ")}")
        return ImportSummary(what, definition.manifest.name, hostsOf(definition.hosts), notes)
    }

    private fun authSummary(definition: AuthProviderDefinition): ImportSummary {
        val urls = definition.baseUrls.toMutableList()
        for (method in definition.methods) {
            when (method) {
                is AuthMethodDefinition.OAuthDeviceCode -> urls.addAll(listOf(method.deviceCodeUrl, method.tokenUrl))
                is AuthMethodDefinition.OAuthAuthorizationCode -> urls.addAll(listOf(method.authorizeUrl, method.tokenUrl))
                else -> {}
            }
        }
        val notes = mutableListOf<String>()
        if (definition.connectionToken) notes.add("Lets widgets use the account's token for live connections")
        return ImportSummary("Sign-in provider", definition.name, hostsOf(urls), notes)
    }

    /**
     * The host of each address (`https://api.example.com/v1/` → `api.example.com`), without repeats.
     * An address that's filled in from settings (`{settings.server}`) is shown as "an address you enter".
     */
    fun hostsOf(urls: List<String>): List<String> {
        val hosts = linkedSetOf<String>()
        for (url in urls) {
            val withoutScheme = url.substringAfter("://", missingDelimiterValue = url)
            val host = withoutScheme.substringBefore('/').substringBefore('?')
            hosts.add(if (host.isEmpty() || host.contains('{')) "an address you enter" else host)
        }
        return hosts.toList()
    }

    private fun problemsIn(what: String, issues: List<DefinitionIssue>): String {
        val lines = issues.take(3).map { issue -> if (issue.path.isEmpty()) issue.message else "${issue.path}: ${issue.message}" }
        return "That $what can't be installed: ${lines.joinToString("; ")}"
    }

    private fun parseObject(text: String): JsonObject? {
        val element: JsonElement = try {
            json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            return null
        }
        return element as? JsonObject
    }
}
