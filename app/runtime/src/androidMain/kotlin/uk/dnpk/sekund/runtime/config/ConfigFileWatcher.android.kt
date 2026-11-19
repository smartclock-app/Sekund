package uk.dnpk.sekund.runtime.config

import android.os.FileObserver
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import uk.dnpk.sekund.runtime.AppPaths
import java.io.File

/**
 * The Android watcher, using one `FileObserver` per folder.
 *
 * The folder holding config.json is watched rather than the file itself, because saving replaces the
 * file with a new one (a temporary file renamed over it), and an observer on the old file would stop
 * hearing anything after the first save.
 */
actual class ConfigFileWatcher actual constructor(private val paths: AppPaths) {
    actual fun changes(): Flow<ConfigArea> = callbackFlow {
        val folders = mapOf(
            paths.configDir to ConfigArea.Config,
            paths.widgetsDir to ConfigArea.Widgets,
            paths.authProvidersDir to ConfigArea.AuthProviders,
        )
        val observers = folders.map { (folder, area) ->
            val javaFolder = File(folder.toString())
            javaFolder.mkdirs()
            // The String constructor is deprecated from API 29, but the File one needs 29 and we support 24.
            @Suppress("DEPRECATION")
            object : FileObserver(javaFolder.path, WATCHED_EVENTS) {
                override fun onEvent(event: Int, path: String?) {
                    // path is the file's name inside the folder.
                    val changed = if (path == null) area else ConfigArea.of(area, path)
                    if (changed != null) trySend(changed)
                }
            }
        }
        for (observer in observers) observer.startWatching()
        // Observers stop when the flow is no longer collected. Holding them here also keeps them from
        // being garbage collected, which would silently stop them.
        awaitClose {
            for (observer in observers) observer.stopWatching()
        }
    }

    private companion object {
        /** A file finished being written, was renamed into place, created or deleted. */
        const val WATCHED_EVENTS: Int = FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or
            FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM
    }
}
