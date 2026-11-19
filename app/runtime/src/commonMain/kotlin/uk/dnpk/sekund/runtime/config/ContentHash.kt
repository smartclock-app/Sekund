package uk.dnpk.sekund.runtime.config

import kotlinx.io.buffered
import kotlinx.io.files.FileSystem
import kotlinx.io.files.Path
import kotlinx.io.readString
import uk.dnpk.sekund.runtime.auth.urlSafeBase64
import uk.dnpk.sekund.runtime.platform.sha256

/**
 * A fingerprint of [text] (its SHA-256 hash). Used to tell whether a file on disk is still what Sekund
 * last read or wrote, so its own writes don't count as hand edits.
 */
fun contentHash(text: String): String = urlSafeBase64.encode(sha256(text.encodeToByteArray()))

/**
 * One fingerprint for every file in [folder] whose name passes [include]: their names and contents.
 * Any added, removed, renamed or edited file changes it. An empty or missing folder gives the same
 * fingerprint as each other.
 */
fun folderHash(fileSystem: FileSystem, folder: Path, include: (String) -> Boolean): String {
    if (!fileSystem.exists(folder)) return contentHash("")
    val files = fileSystem.list(folder).filter { file -> include(file.name) }.sortedBy { file -> file.name }
    val combined = StringBuilder()
    for (file in files) {
        val text = fileSystem.source(file).buffered().use { source -> source.readString() }
        combined.append(file.name).append('\n').append(contentHash(text)).append('\n')
    }
    return contentHash(combined.toString())
}
