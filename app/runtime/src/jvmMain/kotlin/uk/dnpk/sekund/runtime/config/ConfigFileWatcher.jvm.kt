package uk.dnpk.sekund.runtime.config

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runInterruptible
import uk.dnpk.sekund.runtime.AppPaths
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_DELETE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY
import java.nio.file.StandardWatchEventKinds.OVERFLOW
import java.nio.file.WatchKey
import java.nio.file.Path as JavaPath

/**
 * The desktop watcher, using Java's `WatchService`. On Linux that's inotify, so changes arrive at once;
 * on macOS the JDK checks the folders every few seconds instead.
 *
 * Folders are watched rather than single files, because saving replaces config.json with a new file
 * (both Sekund and most editors write a temporary file and rename it).
 */
actual class ConfigFileWatcher actual constructor(private val paths: AppPaths) {
    actual fun changes(): Flow<ConfigArea> = flow {
        val folders = mapOf(
            paths.configDir to ConfigArea.Config,
            paths.widgetsDir to ConfigArea.Widgets,
            paths.authProvidersDir to ConfigArea.AuthProviders,
        )
        FileSystems.getDefault().newWatchService().use { service ->
            val areaByKey = mutableMapOf<WatchKey, ConfigArea>()
            for ((folder, area) in folders) {
                val javaFolder = JavaPath.of(folder.toString())
                Files.createDirectories(javaFolder)
                areaByKey[javaFolder.register(service, ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE)] = area
            }

            while (true) {
                // take() blocks until something happens; runInterruptible lets cancelling the flow stop it.
                val key = runInterruptible { service.take() }
                val folderArea = areaByKey[key]
                for (event in key.pollEvents()) {
                    if (folderArea == null) continue
                    // OVERFLOW means events were lost, so assume something relevant changed.
                    val fileName = (event.context() as? JavaPath)?.fileName?.toString()
                    val area = if (event.kind() == OVERFLOW || fileName == null) folderArea else ConfigArea.of(folderArea, fileName)
                    if (area != null) emit(area)
                }
                key.reset()
            }
        }
    }.flowOn(Dispatchers.IO)
}
