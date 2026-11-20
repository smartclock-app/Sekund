package uk.dnpk.sekund.runtime.diagnostics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.FileSystem
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.write
import kotlinx.serialization.SerializationException
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import uk.dnpk.sekund.protocol.SekundJson
import uk.dnpk.sekund.protocol.SekundPrettyJson
import uk.dnpk.sekund.protocol.api.DeviceInfo
import uk.dnpk.sekund.protocol.diagnostics.ReportScrubbing
import uk.dnpk.sekund.runtime.AppPaths
import kotlin.time.Clock

/**
 * Packs what's needed to help with a problem into one zip file (docs/diagnostics.md):
 *
 * - `config.json`, the `widgets/` and `auth-providers/` definitions;
 * - the logs (`sekund.log` and the previous one);
 * - `device.json`: what `GET /v1/device` answers (version, platform, capabilities, folders).
 *
 * Never the secrets folder, the connected accounts, the paired companions or plugin storage. On top of
 * that, everything that goes in is scrubbed with [ReportScrubbing]: secret-looking JSON values (e.g. a
 * fixed OAuth client's `secret`) and URL query strings are replaced by `[removed]`.
 *
 * @param deviceInfo what `GET /v1/device` answers (`DeviceApi.deviceInfo`).
 */
class DiagnosticsExporter(
    private val paths: AppPaths,
    private val deviceInfo: () -> DeviceInfo,
    private val clock: Clock = Clock.System,
    private val fileSystem: FileSystem = SystemFileSystem,
) {
    /** Where [export] puts the zips: `<data>/exports`. */
    val exportDir: Path
        get() = Path(paths.dataDir, "exports")

    /** The zip's contents, as bytes (for `GET /v1/diagnostics.zip`). */
    suspend fun zip(): ByteArray = withContext(Dispatchers.IO) { zipOf(entries()) }

    /**
     * Writes the zip to [exportDir] as `sekund-diagnostics-<time>.zip` and returns where. Keeps only the
     * newest [keep] exports, so pressing the button often doesn't fill the disk.
     */
    suspend fun export(keep: Int = 5): Path = withContext(Dispatchers.IO) {
        val bytes = zipOf(entries())
        fileSystem.createDirectories(exportDir)
        // Colons aren't allowed in Windows file names, so use dashes in the timestamp.
        val timestamp = clock.now().toString().replace(':', '-')
        val file = Path(exportDir, "$FILE_PREFIX$timestamp.zip")
        fileSystem.sink(file).buffered().use { sink -> sink.write(bytes) }
        deleteOldExports(keep)
        file
    }

    /** Every file in the zip: its name inside the zip, and its (scrubbed) contents. */
    internal fun entries(): List<ZipFileEntry> {
        val entries = mutableListOf<ZipFileEntry>()
        addJsonFile(entries, "config.json", paths.configFile)
        for (file in filesIn(paths.widgetsDir)) addJsonFile(entries, "widgets/${file.name}", file)
        for (file in filesIn(paths.authProvidersDir)) addJsonFile(entries, "auth-providers/${file.name}", file)
        for (name in LOG_FILES) {
            val text = readOrNull(Path(paths.logDir, name)) ?: continue
            entries.add(ZipFileEntry("logs/$name", scrubLog(text).encodeToByteArray()))
        }
        val device = SekundJson.encodeToJsonElement(DeviceInfo.serializer(), deviceInfo())
        entries.add(ZipFileEntry("device.json", pretty(ReportScrubbing.scrubJson(device)).encodeToByteArray()))
        return entries
    }

    /**
     * Adds a JSON file, scrubbed (and without its comments). A file that isn't valid JSON (e.g. a broken
     * hand edit) can't be scrubbed, so only the reason goes in: its text could hold a secret.
     */
    private fun addJsonFile(entries: MutableList<ZipFileEntry>, name: String, file: Path) {
        val text = readOrNull(file) ?: return
        try {
            val scrubbed = pretty(ReportScrubbing.scrubJson(DefinitionJson.parseToJsonElement(text)))
            entries.add(ZipFileEntry(name, scrubbed.encodeToByteArray()))
        } catch (error: SerializationException) {
            val note = "Left out: $name isn't valid JSON, so it couldn't be checked for secrets.\n${error.message}\n"
            entries.add(ZipFileEntry("$name.txt", ReportScrubbing.scrubText(note).encodeToByteArray()))
        }
    }

    /**
     * Scrubs a log file one record at a time ([ReportScrubbing.scrubText] removes a JSON error's excerpt
     * up to the end of its text, so it mustn't see the records after it). A record starts with its
     * timestamp (see LogFile); the lines after it, up to the next timestamp, belong to it.
     */
    private fun scrubLog(text: String): String {
        val records = mutableListOf<String>()
        for (line in text.lines()) {
            if (records.isEmpty() || RECORD_START.containsMatchIn(line)) {
                records.add(line)
            } else {
                records[records.lastIndex] = records.last() + "\n" + line
            }
        }
        return records.joinToString("\n") { record -> ReportScrubbing.scrubText(record) }
    }

    private fun pretty(json: JsonElement): String = SekundPrettyJson.encodeToString(JsonElement.serializer(), json)

    /** The JSON files directly in [folder] (definitions are always `.json`), sorted by name; none if it doesn't exist. */
    private fun filesIn(folder: Path): List<Path> {
        if (!fileSystem.exists(folder)) return emptyList()
        return fileSystem.list(folder)
            .filter { file -> file.name.endsWith(".json") && fileSystem.metadataOrNull(file)?.isRegularFile == true }
            .sortedBy { file -> file.name }
    }

    private fun readOrNull(file: Path): String? {
        if (!fileSystem.exists(file)) return null
        return try {
            fileSystem.source(file).buffered().use { source -> source.readString() }
        } catch (_: IOException) {
            null
        }
    }

    private fun deleteOldExports(keep: Int) {
        // Export names contain an ISO timestamp, so sorting by name sorts by age.
        val exports = fileSystem.list(exportDir)
            .filter { file -> file.name.startsWith(FILE_PREFIX) && file.name.endsWith(".zip") }
            .sortedBy { file -> file.name }
        for (file in exports.dropLast(keep)) {
            fileSystem.delete(file, mustExist = false)
        }
    }

    private companion object {
        /** Definition files may have comments and trailing commas (like AuthDefinitionParser allows). */
        @OptIn(ExperimentalSerializationApi::class)
        val DefinitionJson: Json = Json(from = SekundJson) {
            allowComments = true
            allowTrailingComma = true
        }

        /** The start of a log record: an ISO timestamp, e.g. `2026-11-20T11:41:23.2Z`. */
        val RECORD_START = Regex("""^\d{4}-\d{2}-\d{2}T""")

        const val FILE_PREFIX = "sekund-diagnostics-"

        /** The current log and the one before it (see LogFile). */
        val LOG_FILES = listOf("sekund.log", "sekund.log.1")
    }
}
