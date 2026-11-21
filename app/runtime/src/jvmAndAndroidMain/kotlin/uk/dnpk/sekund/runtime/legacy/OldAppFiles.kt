package uk.dnpk.sekund.runtime.legacy

import java.io.File

/**
 * Brings the old Tauri app's files into the config folder after the old Android app updates itself to this one.
 *
 * The old app kept `config.json` and `variables.css` in private storage (`/data/data/uk.dnpk.sekund/`),
 * but this app reads them from the config folder on shared storage. Copying them across lets the usual
 * legacy import ([LegacyImport.importFileIfLegacy]) turn the old config into instances on first start.
 *
 * Only runs when the config folder has no `config.json` yet, so it never overwrites anything and does
 * nothing after the first start. The old files are left where they are.
 */
object OldAppFiles {
    private val FILES = listOf("config.json", "variables.css")

    /** Copies the old files from [oldDir] into [configDir]. Returns true if the old config was copied. */
    fun copyIfNeeded(oldDir: File, configDir: File): Boolean {
        val oldConfig = File(oldDir, "config.json")
        if (!oldConfig.isFile || File(configDir, "config.json").exists()) return false
        configDir.mkdirs()
        for (name in FILES) {
            val oldFile = File(oldDir, name)
            val newFile = File(configDir, name)
            if (oldFile.isFile && !newFile.exists()) oldFile.copyTo(newFile)
        }
        return true
    }
}
