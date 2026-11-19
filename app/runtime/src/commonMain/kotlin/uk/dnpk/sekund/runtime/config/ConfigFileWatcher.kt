package uk.dnpk.sekund.runtime.config

import kotlinx.coroutines.flow.Flow
import uk.dnpk.sekund.runtime.AppPaths

/**
 * Tells Sekund when someone changes its files by hand (in a text editor, over a network share, with
 * `adb push`...), so the changes apply straight away without a restart.
 *
 * It watches three places in the config folder:
 * - `config.json` itself,
 * - `widgets/` (declarative widget and photo source definitions),
 * - `auth-providers/` (the user's own sign-in definitions).
 *
 * Each platform watches files its own way, so this is an `expect` class: the desktop version uses Java's
 * `WatchService`, the Android version uses `FileObserver`.
 *
 * The watcher only reports *that* something changed. It doesn't debounce or read anything; that's
 * [LiveConfigReload]'s job. It also reports Sekund's own writes; those are recognised later, by
 * comparing what's on disk with what Sekund last wrote.
 */
expect class ConfigFileWatcher(paths: AppPaths) {
    /**
     * Emits the area of each change, for as long as it's collected. Missing folders are created first,
     * because a folder that doesn't exist can't be watched.
     */
    fun changes(): Flow<ConfigArea>
}

/** The parts of the config folder that [ConfigFileWatcher] reports changes in. */
enum class ConfigArea {
    /** `config.json`. */
    Config,

    /** A `*.json` file in `widgets/`. */
    Widgets,

    /** A `*.auth.json` file in `auth-providers/`. */
    AuthProviders,
    ;

    companion object {
        /**
         * Whether a change to the file called [fileName] matters, for a watcher of [folderArea]'s folder.
         * Temporary files (`config.json.tmp`, written while saving) and anything else in the folder,
         * such as `config.schema.json` and backups, are ignored.
         *
         * @return [folderArea] if the change matters, otherwise null.
         */
        fun of(folderArea: ConfigArea, fileName: String): ConfigArea? {
            val matters = when (folderArea) {
                Config -> fileName == "config.json"
                Widgets -> fileName.endsWith(".json")
                AuthProviders -> fileName.endsWith(".auth.json")
            }
            return if (matters) folderArea else null
        }
    }
}
