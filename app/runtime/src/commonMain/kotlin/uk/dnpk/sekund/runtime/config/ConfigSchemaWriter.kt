package uk.dnpk.sekund.runtime.config

import co.touchlab.kermit.Logger
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.FileSystem
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.json.JsonObject
import uk.dnpk.sekund.protocol.SekundPrettyJson
import uk.dnpk.sekund.protocol.api.Catalog
import uk.dnpk.sekund.runtime.AppPaths

/**
 * Keeps `config.schema.json` next to config.json up to date with what's installed (see [ConfigSchema]).
 * The app calls [write] at startup and whenever the plugins change (a declarative widget added or
 * removed). The file is only rewritten when its content would change.
 */
class ConfigSchemaWriter(
    private val paths: AppPaths,
    private val fileSystem: FileSystem = SystemFileSystem,
) {
    private val log = Logger.withTag("ConfigSchema")

    /** Writes the schema for [catalog]. A failure is only logged: the schema is a help, not essential. */
    fun write(catalog: Catalog) {
        val text = SekundPrettyJson.encodeToString(JsonObject.serializer(), ConfigSchema.build(catalog)) + "\n"
        val file = paths.configSchemaFile
        try {
            if (fileSystem.exists(file) && read(file) == text) return
            val temporary = Path(paths.configDir, file.name + ".tmp")
            fileSystem.createDirectories(paths.configDir)
            fileSystem.sink(temporary).buffered().use { sink -> sink.writeString(text) }
            fileSystem.atomicMove(temporary, file)
            log.i { "Updated ${file.name}" }
        } catch (error: IOException) {
            log.w(error) { "Couldn't write ${file.name}" }
        }
    }

    private fun read(file: Path): String = fileSystem.source(file).buffered().use { source -> source.readString() }
}
