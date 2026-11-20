package uk.dnpk.sekund.runtime.desktop

import co.touchlab.kermit.Logger
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import uk.dnpk.sekund.protocol.SekundJson
import uk.dnpk.sekund.protocol.api.OpenLink
import uk.dnpk.sekund.runtime.AppPaths
import java.awt.Desktop
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions

/**
 * Passes a `sekund://` link from a second copy of the desktop app to the one already running.
 *
 * On Linux (and Windows) the system opens a link by starting `Sekund sekund://…`. If Sekund is already
 * running, that new process should not open a second window: it hands the link to the running copy
 * through the device API on loopback (`POST /v1/links`) and quits.
 *
 * The running copy says where to find it in `<data>/running.json`: the loopback port and a token made
 * fresh at each start ([publish]). The file is readable only by its owner, like the secrets key file.
 * A leftover file from a copy that's gone simply doesn't answer, and the new process starts normally.
 */
object LinkHandoff {
    private val log = Logger.withTag("Links")

    @Serializable
    private data class RunningCopy(val port: Int, val token: String)

    private fun file(paths: AppPaths) = File(paths.dataDir.toString(), "running.json")

    /** Called by the running copy once its loopback API is up. */
    fun publish(paths: AppPaths, port: Int, token: String) {
        val target = file(paths)
        try {
            target.parentFile.mkdirs()
            val temporary = File(target.parentFile, "running.json.tmp")
            temporary.delete()
            if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
                Files.createFile(temporary.toPath(), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
            }
            temporary.writeText(SekundJson.encodeToString(RunningCopy.serializer(), RunningCopy(port, token)))
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (error: IOException) {
            log.w(error) { "Couldn't write $target: links opened from the command line will start a second copy" }
        }
    }

    /**
     * Called by a new process before it starts the app.
     *
     * @return true if a running copy took the link (this process should quit), false to start normally.
     */
    fun forward(paths: AppPaths, link: String): Boolean {
        val target = file(paths)
        if (!target.isFile) return false
        val running = try {
            SekundJson.decodeFromString(RunningCopy.serializer(), target.readText())
        } catch (_: SerializationException) {
            return false
        } catch (_: IOException) {
            return false
        }
        return try {
            post(running, link)
        } catch (_: IOException) {
            // Nobody's listening (Sekund isn't running any more): start normally.
            false
        }
    }

    private fun post(running: RunningCopy, link: String): Boolean {
        val connection = URI("http://127.0.0.1:${running.port}/v1/links").toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 2_000
            connection.readTimeout = 5_000
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer ${running.token}")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { output ->
                output.write(SekundJson.encodeToString(OpenLink.serializer(), OpenLink(link)).toByteArray())
            }
            // 202: taken. 400: an unreadable link, already shown on the running copy's screen. Either way
            // that copy dealt with it. Anything else (401: an old file and another program on that port)
            // means it isn't Sekund answering.
            val status = connection.responseCode
            return status == 202 || status == 400
        } finally {
            connection.disconnect()
        }
    }

    /**
     * macOS doesn't start a new process for a link: it tells the running app (or starts it) with an
     * "open URI" event. Sends those to [open]. Does nothing on systems without such events.
     */
    fun listenForSystemLinks(open: (String) -> Unit) {
        if (!Desktop.isDesktopSupported()) return
        val desktop = Desktop.getDesktop()
        if (!desktop.isSupported(Desktop.Action.APP_OPEN_URI)) return
        desktop.setOpenURIHandler { event -> open(event.uri.toString()) }
    }
}
