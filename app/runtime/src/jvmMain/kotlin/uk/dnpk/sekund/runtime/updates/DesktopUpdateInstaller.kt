package uk.dnpk.sekund.runtime.updates

import co.touchlab.kermit.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import java.awt.Desktop
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Desktop: installs a verified update (`.deb`, `.dmg`, `.msi`).
 *
 * On Linux, the .deb ships a helper, `/opt/sekund/lib/install-update`, that the user `sekund` may run as root
 * through sudo without a password (see docs/desktop.md). When it's there and allowed, the update installs by
 * itself, and the helper restarts the sekund-kiosk service. Otherwise (other users, macOS, Windows, or the
 * helper failing) the installer is opened with the system, which asks someone to confirm it.
 *
 * @param helper the Linux install helper; only used if it exists.
 * @param runHelper runs a command (a list of arguments, not a shell line) and returns its exit code and
 *   output. Tests replace it.
 * @param openFile opens a file with the system; returns false if this desktop can't. Tests replace it.
 */
class DesktopUpdateInstaller(
    private val helper: File = File(LINUX_HELPER),
    private val isLinux: Boolean = System.getProperty("os.name").lowercase().contains("linux"),
    private val runHelper: suspend (List<String>) -> HelperResult = ::runCommand,
    private val openFile: suspend (File) -> Boolean = ::openWithSystem,
) : UpdateInstaller {

    /** How the helper finished: [exitCode] is null if it was stopped for taking too long. */
    data class HelperResult(val exitCode: Int?, val output: String)

    private val log = Logger.withTag("DesktopUpdateInstaller")

    override suspend fun install(file: Path): InstallResult {
        val installer = File(file.toString())
        if (isLinux && installer.name.endsWith(".deb") && helper.isFile) {
            // -n: fail straight away instead of asking for a password, e.g. when Sekund runs as another user.
            val result = runHelper(listOf("sudo", "-n", helper.path, installer.absolutePath))
            if (result.exitCode == 0) {
                log.i { "Installed ${installer.name} with ${helper.path}" }
                return InstallResult.Installing
            }
            log.w { "${helper.path} didn't install ${installer.name} (exit ${result.exitCode}): ${result.output}" }
        }

        if (openFile(installer)) return InstallResult.WaitingForUser
        return InstallResult.NotSupported("This desktop can't open installers; install ${installer.name} by hand")
    }

    companion object {
        /** Where the .deb puts the install helper (scripts/add-deb-update-helper.sh). */
        const val LINUX_HELPER = "/opt/sekund/lib/install-update"

        /** apt-get can take a while on a Pi, but a helper that never finishes shouldn't block updates forever. */
        private const val HELPER_TIMEOUT_MINUTES = 10L

        private suspend fun runCommand(command: List<String>): HelperResult = withContext(Dispatchers.IO) {
            // apt-get prints a lot, so the output goes to a file rather than a pipe that could fill up and stall it.
            val outputFile = File.createTempFile("sekund-install-update", ".log")
            try {
                val process = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(outputFile)
                    .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
                    .start()
                val finished = process.waitFor(HELPER_TIMEOUT_MINUTES, TimeUnit.MINUTES)
                if (!finished) process.destroyForcibly()
                // Keep the end of the output, where apt-get and the helper say what went wrong.
                val output = outputFile.readText().trim().takeLast(2000)
                HelperResult(exitCode = if (finished) process.exitValue() else null, output = output)
            } finally {
                outputFile.delete()
            }
        }

        private suspend fun openWithSystem(file: File): Boolean {
            val canOpen = Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)
            if (!canOpen) return false
            // Desktop.open blocks while the system starts the installer, so keep it off the UI thread.
            withContext(Dispatchers.IO) { Desktop.getDesktop().open(file) }
            return true
        }
    }
}
