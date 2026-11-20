package uk.dnpk.sekund.runtime.diagnostics

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// Compiled into both jvmMain (desktop) and androidMain: both have Java's zip support.

internal actual fun zipOf(entries: List<ZipFileEntry>): ByteArray {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
        for (entry in entries) {
            zip.putNextEntry(ZipEntry(entry.name))
            zip.write(entry.bytes)
            zip.closeEntry()
        }
    }
    return bytes.toByteArray()
}
