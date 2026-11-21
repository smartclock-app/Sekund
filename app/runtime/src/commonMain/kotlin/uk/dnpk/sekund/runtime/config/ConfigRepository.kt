package uk.dnpk.sekund.runtime.config

import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.Orientation
import co.touchlab.kermit.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.buffered
import kotlinx.io.files.FileSystem
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import uk.dnpk.sekund.protocol.SekundPrettyJson
import uk.dnpk.sekund.runtime.AppPaths
import uk.dnpk.sekund.runtime.auth.urlSafeBase64
import uk.dnpk.sekund.runtime.platform.sha256
import kotlin.time.Clock

/**
 * Loads, holds and saves config.json.
 *
 * - [config] is the current config as a `StateFlow` (think: a zustand store). The UI and the instance
 *   manager watch it, so a change applies immediately without restarting anything.
 * - [update] is the only way to change it. It saves the file straight away.
 * - If the file can't be read, Sekund runs on defaults but **never overwrites the broken file**, so
 *   nobody loses their config to a typo. The problem is reported in [loadProblem].
 * - People may also edit the file by hand while the app runs. [reload] picks that up (LiveConfigReload
 *   calls it when the file changes). A broken hand edit keeps the last good config running.
 */
class ConfigRepository(
    private val paths: AppPaths,
    private val fileSystem: FileSystem = SystemFileSystem,
    private val clock: Clock = Clock.System,
) {
    private val log = Logger.withTag("Config")
    private val writeLock = Mutex()

    private val currentConfig = MutableStateFlow(AppConfig())
    private val currentLoadProblem = MutableStateFlow<String?>(null)

    /** The current config. */
    val config: StateFlow<AppConfig> = currentConfig

    /** Why config.json couldn't be read, or null if it loaded fine. Shown in the UI. */
    val loadProblem: StateFlow<String?> = currentLoadProblem

    /** Saving is blocked while the file on disk couldn't be read, to protect it. */
    private var fileIsBroken = false

    /**
     * The [contentHash] of config.json as Sekund last read or wrote it. If the file on disk still has
     * this hash, nobody has edited it since, so a "file changed" event was just our own write.
     */
    private var lastKnownHash: String? = null

    /**
     * Reads config.json. If it doesn't exist yet, writes [createDefault]'s config to it.
     * Call once at startup.
     */
    suspend fun load(createDefault: () -> AppConfig) {
        writeLock.withLock {
            if (!fileSystem.exists(paths.configFile)) {
                log.i { "No config.json yet, creating one at ${paths.configFile}" }
                val defaults = createDefault()
                writeFile(defaults)
                currentConfig.value = defaults
                return
            }

            val text = readFile(paths.configFile)
            lastKnownHash = contentHash(text)
            val parsed = parse(text, "Sekund is using defaults until it's fixed")
            if (parsed == null) {
                fileIsBroken = true
                currentConfig.value = createDefault()
                return
            }

            fileIsBroken = false
            currentLoadProblem.value = null
            currentConfig.value = parsed
        }
    }

    /**
     * Reads config.json again after it changed on disk, e.g. after a hand edit.
     *
     * - If the content is what Sekund last read or wrote, nothing happens ([ReloadResult.Unchanged]).
     * - If it's valid, it becomes the current config and any earlier problem is cleared.
     * - If it's broken, the current config keeps running, the problem is reported in [loadProblem],
     *   and saving is blocked until the file is fixed (the file itself is never touched).
     */
    suspend fun reload(): ReloadResult {
        writeLock.withLock { return reloadLocked() }
    }

    private fun reloadLocked(): ReloadResult {
        // Deleted (or mid-way through being replaced): keep what we have. The next save recreates it.
        if (!fileSystem.exists(paths.configFile)) return ReloadResult.Unchanged

        val text = readFile(paths.configFile)
        val hash = contentHash(text)
        if (hash == lastKnownHash) return ReloadResult.Unchanged
        lastKnownHash = hash

        val parsed = parse(text, "Sekund keeps using the last working settings until it's fixed")
        if (parsed == null) {
            fileIsBroken = true
            return ReloadResult.Invalid
        }
        fileIsBroken = false
        currentLoadProblem.value = null
        currentConfig.value = parsed
        log.i { "config.json was edited, applied the changes" }
        return ReloadResult.Reloaded
    }

    /**
     * Changes the config and saves it. [change] gets the current config and returns the new one
     * (data classes make this easy: `update { it.copy(orientation = Orientation.Portrait) }`).
     *
     * @return false if nothing was saved because config.json on disk is broken (see [loadProblem]).
     */
    suspend fun update(change: (AppConfig) -> AppConfig): Boolean {
        writeLock.withLock {
            // A hand edit that hasn't been picked up yet must not be overwritten by this save.
            reloadLocked()
            if (fileIsBroken) {
                log.w { "Not saving: config.json couldn't be read, fix or delete it first" }
                return false
            }
            val newConfig = change(currentConfig.value)
            writeFile(newConfig)
            currentConfig.value = newConfig
            return true
        }
    }

    /** The current config's ETag (see [etagOf]). */
    val etag: String
        get() = etagOf(currentConfig.value)

    /**
     * Like [update], but only if the config is still the version the caller last saw. The device API
     * uses this for `If-Match`: if someone else changed the config in between, the change is refused
     * instead of silently overwriting theirs.
     *
     * @param ifMatch the ETag the caller last saw, or null to skip the check.
     */
    suspend fun updateIfMatch(ifMatch: String?, change: (AppConfig) -> AppConfig): ConditionalUpdate {
        writeLock.withLock {
            // Picking up a hand edit first also changes the ETag, so a caller who hadn't seen it gets a Conflict.
            reloadLocked()
            if (fileIsBroken) return ConditionalUpdate.FileBroken
            val currentEtag = etagOf(currentConfig.value)
            if (ifMatch != null && ifMatch != currentEtag) return ConditionalUpdate.Conflict(currentEtag)
            val newConfig = change(currentConfig.value)
            writeFile(newConfig)
            currentConfig.value = newConfig
            return ConditionalUpdate.Saved(newConfig, etagOf(newConfig))
        }
    }

    /**
     * Copies the current config.json into the backups folder. Keeps the newest [keep] backups.
     * Called on app upgrades and before remote changes.
     */
    suspend fun backup(keep: Int = 5) {
        writeLock.withLock {
            if (!fileSystem.exists(paths.configFile)) return

            fileSystem.createDirectories(paths.backupDir)
            // Colons aren't allowed in Windows file names, so use dashes in the timestamp.
            val timestamp = clock.now().toString().replace(':', '-')
            val backupFile = Path(paths.backupDir, "config-$timestamp.json")
            writeText(backupFile, readFile(paths.configFile))

            deleteOldBackups(keep)
        }
    }

    private fun deleteOldBackups(keep: Int) {
        // Backup names contain an ISO timestamp, so sorting by name sorts by age.
        val backups = fileSystem.list(paths.backupDir)
            .filter { file -> file.name.startsWith("config-") && file.name.endsWith(".json") }
            .sortedBy { file -> file.name }
        val tooOld = backups.dropLast(keep)
        for (file in tooOld) {
            fileSystem.delete(file)
        }
    }

    /** Parses config text, or records the problem and returns null. */
    private fun parse(text: String, whatHappensNow: String): AppConfig? {
        try {
            return ConfigJson.decodeFromString(AppConfig.serializer(), text)
        } catch (error: SerializationException) {
            // Invalid JSON, or valid JSON in the wrong shape.
            // The log gets the parser's whole message; the on-screen card gets only its first line.
            log.e { "config.json couldn't be read, so $whatHappensNow: ${error.message}" }
            currentLoadProblem.value = "config.json couldn't be read, so $whatHappensNow: ${shortParserMessage(error.message)}"
            return null
        }
    }

    private fun writeFile(config: AppConfig) {
        // "$schema" goes first, so editors find config.schema.json. Reading ignores it (unknown keys are skipped).
        val withSchema = buildJsonObject {
            put("\$schema", ConfigSchema.REFERENCE)
            for ((key, value) in ConfigJson.encodeToJsonElement(AppConfig.serializer(), config).jsonObject) {
                put(key, value)
            }
        }
        val text = ConfigJson.encodeToString(JsonObject.serializer(), withSchema) + "\n"
        writeText(paths.configFile, text)
        lastKnownHash = contentHash(text)
    }

    /**
     * Writes [text] to a temporary file first, then moves it into place. If the app crashes or loses
     * power halfway, the old file is still intact.
     */
    private fun writeText(file: Path, text: String) {
        val folder = file.parent ?: error("$file has no parent folder")
        fileSystem.createDirectories(folder)
        val temporary = Path(folder, file.name + ".tmp")
        fileSystem.sink(temporary).buffered().use { sink -> sink.writeString(text) }
        fileSystem.atomicMove(temporary, file)
    }

    private fun readFile(file: Path): String = fileSystem.source(file).buffered().use { source -> source.readString() }
}

/** The result of [ConfigRepository.updateIfMatch]. */
sealed class ConditionalUpdate {
    data class Saved(val config: AppConfig, val etag: String) : ConditionalUpdate()

    /** Someone else changed the config since the caller read it. [currentEtag] is the new version. */
    data class Conflict(val currentEtag: String) : ConditionalUpdate()

    /** config.json on disk couldn't be read, so nothing is saved until it's fixed. */
    data object FileBroken : ConditionalUpdate()
}

/**
 * A short fingerprint of [config]: the start of a SHA-256 hash of its JSON. Any change to the config
 * changes it, so it works as an HTTP ETag ("version tag").
 */
fun etagOf(config: AppConfig): String {
    val json = ConfigJson.encodeToString(AppConfig.serializer(), config)
    return urlSafeBase64.encode(sha256(json.encodeToByteArray())).take(16)
}

/**
 * JSON settings for config.json: indented for people, and forgiving. `coerceInputValues` means an
 * invalid value for a field with a default (e.g. `"orientation": "sideways"`) uses the default instead
 * of failing the whole file.
 */
private val ConfigJson: Json = Json(from = SekundPrettyJson) {
    coerceInputValues = true
}

/**
 * The first line of a parser error, which says what's wrong and where (e.g. "Unexpected JSON token at
 * offset 120: Trailing comma before the end of JSON object at path: $.clock").
 *
 * The lines after it are hints for programmers and a copy of the file ("JSON input: ..."), which would
 * make the error card very tall. Very long first lines are cut at [maxLength] characters.
 */
internal fun shortParserMessage(message: String?, maxLength: Int = 200): String {
    val firstLine = message?.lineSequence()?.firstOrNull { line -> line.isNotBlank() }?.trim()
    if (firstLine.isNullOrEmpty()) return "unknown error"
    return if (firstLine.length <= maxLength) firstLine else firstLine.take(maxLength - 1) + "…"
}
