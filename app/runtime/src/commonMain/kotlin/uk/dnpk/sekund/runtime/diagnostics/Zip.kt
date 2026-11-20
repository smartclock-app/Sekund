package uk.dnpk.sekund.runtime.diagnostics

/** One file in a zip: its path inside the zip (e.g. `logs/sekund.log`) and its contents. */
class ZipFileEntry(val name: String, val bytes: ByteArray)

/** A zip file (compressed) holding [entries], in that order. */
internal expect fun zipOf(entries: List<ZipFileEntry>): ByteArray
