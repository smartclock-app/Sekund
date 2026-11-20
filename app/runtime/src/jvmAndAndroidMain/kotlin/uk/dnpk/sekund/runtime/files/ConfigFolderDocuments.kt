package uk.dnpk.sekund.runtime.files

import java.io.File

/**
 * The file rules behind Android's "Sekund" entry in the Files app (ConfigFolderProvider in the Android
 * app), kept here as plain Java-file code so they can be tested on a computer.
 *
 * Every file and folder gets a document id: [ROOT_ID] for [root] itself, `"sekund/widgets/bins.widget.json"`
 * for something inside it. An id can never reach outside [root]: `..` and symbolic links that lead out
 * are refused.
 *
 * @param root Sekund's config folder (on Android it also holds `data` and `logs`).
 * @param readOnlyFolders top-level folders that can be read and copied but not changed. `data` is the
 *   app's own state (accounts list, paired clients, plugin storage); editing it while Sekund runs would
 *   only cause trouble, but the diagnostics zips in `data/exports` are worth copying out.
 */
class ConfigFolderDocuments(
    root: File,
    private val readOnlyFolders: Set<String> = setOf("data"),
) {
    private val root: File = root.canonicalFile

    /** The file a document id points at, or null if the id is malformed or leads outside the folder. */
    fun fileOf(documentId: String): File? {
        if (documentId == ROOT_ID) return root
        if (!documentId.startsWith("$ROOT_ID/")) return null
        val relative = documentId.removePrefix("$ROOT_ID/")
        val file = File(root, relative).canonicalFile
        return if (isInside(file)) file else null
    }

    /** The document id of [file], which must be inside the folder. */
    fun idOf(file: File): String {
        val canonical = file.canonicalFile
        require(isInside(canonical)) { "Not in Sekund's folder: $file" }
        if (canonical == root) return ROOT_ID
        return "$ROOT_ID/" + canonical.relativeTo(root).invariantSeparatorsPath
    }

    /** What's in [folder], folders first, then by name. Half-written `.tmp` files are left out. */
    fun children(folder: File): List<File> {
        val files = folder.listFiles() ?: return emptyList()
        return files
            .filter { file -> !file.name.endsWith(".tmp") }
            .sortedWith(compareBy<File>({ file -> !file.isDirectory }, { file -> file.name.lowercase() }))
    }

    /** True if [file] may be changed, deleted or renamed (or, for a folder, have files added to it). */
    fun isWritable(file: File): Boolean {
        val canonical = file.canonicalFile
        if (!isInside(canonical)) return false
        if (canonical == root) return true
        val topLevel = canonical.relativeTo(root).invariantSeparatorsPath.substringBefore('/')
        return topLevel !in readOnlyFolders
    }

    /** True if [file] is [root] itself or anything below it. */
    fun isInside(file: File): Boolean {
        val canonical = file.canonicalFile
        return canonical == root || canonical.path.startsWith(root.path + File.separator)
    }

    /**
     * Makes a new file or (if [mimeType] is [FOLDER_MIME_TYPE]) folder called [displayName] in [folder].
     * If the name is taken, adds " (1)", " (2)"… before the extension, like the Files app does.
     *
     * @throws IllegalArgumentException if the name is unusable or the folder can't be changed.
     */
    fun create(folder: File, mimeType: String, displayName: String): File {
        require(isWritable(folder) && folder.isDirectory) { "Can't add files here" }
        val name = checkedName(displayName)
        val file = freeName(folder, name)
        val made = if (mimeType == FOLDER_MIME_TYPE) file.mkdir() else file.createNewFile()
        check(made) { "Couldn't create $name" }
        return file
    }

    /**
     * Renames [file] to [displayName] in the same folder and returns its new self.
     *
     * @throws IllegalArgumentException if the name is unusable or taken, or the file can't be changed.
     */
    fun rename(file: File, displayName: String): File {
        require(isWritable(file) && file.canonicalFile != root) { "Can't rename this" }
        val target = File(file.parentFile, checkedName(displayName))
        require(!target.exists()) { "Something called ${target.name} is already there" }
        check(file.renameTo(target)) { "Couldn't rename ${file.name}" }
        return target
    }

    /** Deletes [file], or a folder and everything in it. */
    fun delete(file: File) {
        require(isWritable(file) && file.canonicalFile != root) { "Can't delete this" }
        check(file.deleteRecursively()) { "Couldn't delete ${file.name}" }
    }

    private fun checkedName(displayName: String): String {
        val name = displayName.trim()
        require(name.isNotEmpty() && name != "." && name != ".." && '/' !in name && '\\' !in name) {
            "Not a usable file name: $displayName"
        }
        return name
    }

    private fun freeName(folder: File, name: String): File {
        val first = File(folder, name)
        if (!first.exists()) return first
        val base = name.substringBeforeLast('.', name)
        val extension = if ('.' in name) "." + name.substringAfterLast('.') else ""
        var number = 1
        while (true) {
            val candidate = File(folder, "$base ($number)$extension")
            if (!candidate.exists()) return candidate
            number++
        }
    }

    companion object {
        /** The document id of the folder itself (also used as the root's id). */
        const val ROOT_ID: String = "sekund"

        /** Android's type for folders (DocumentsContract.Document.MIME_TYPE_DIR). */
        const val FOLDER_MIME_TYPE: String = "vnd.android.document/directory"

        /** The type the Files app should treat [file] as. */
        fun mimeTypeOf(file: File): String {
            if (file.isDirectory) return FOLDER_MIME_TYPE
            return when (file.extension.lowercase()) {
                "json" -> "application/json"
                "log", "txt", "md" -> "text/plain"
                "css" -> "text/css"
                "zip" -> "application/zip"
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                else -> "application/octet-stream"
            }
        }
    }
}
