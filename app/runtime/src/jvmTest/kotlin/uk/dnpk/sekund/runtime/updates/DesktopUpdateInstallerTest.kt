package uk.dnpk.sekund.runtime.updates

import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DesktopUpdateInstallerTest {
    private val folder: File = Files.createTempDirectory("sekund-installer").toFile()
    private val update = File(folder, "sekund_1.2.0_arm64.deb").apply { writeText("not really a deb") }

    /** A stand-in for /opt/sekund/lib/install-update that exists. */
    private val helper = File(folder, "install-update").apply { writeText("#!/bin/sh\n") }

    private val commands = mutableListOf<List<String>>()
    private val opened = mutableListOf<File>()

    private fun installer(
        helper: File = this.helper,
        isLinux: Boolean = true,
        exitCode: Int? = 0,
        canOpen: Boolean = true,
    ) = DesktopUpdateInstaller(
        helper = helper,
        isLinux = isLinux,
        runHelper = { command ->
            commands += command
            DesktopUpdateInstaller.HelperResult(exitCode, "helper output")
        },
        openFile = { file ->
            if (canOpen) opened += file
            canOpen
        },
    )

    @Test
    fun `on Linux the helper installs the deb through sudo without asking`() = runTest {
        val result = installer().install(Path(update.path))

        assertIs<InstallResult.Installing>(result)
        assertEquals(listOf(listOf("sudo", "-n", helper.path, update.absolutePath)), commands)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `when the helper fails the installer is opened instead`() = runTest {
        val result = installer(exitCode = 1).install(Path(update.path))

        assertIs<InstallResult.WaitingForUser>(result)
        assertEquals(1, commands.size)
        assertEquals(listOf(update), opened)
    }

    @Test
    fun `without the helper the installer is opened`() = runTest {
        val result = installer(helper = File(folder, "missing")).install(Path(update.path))

        assertIs<InstallResult.WaitingForUser>(result)
        assertTrue(commands.isEmpty())
    }

    @Test
    fun `other systems never use the helper`() = runTest {
        val result = installer(isLinux = false).install(Path(update.path))

        assertIs<InstallResult.WaitingForUser>(result)
        assertTrue(commands.isEmpty())
    }

    @Test
    fun `with no helper and nothing to open it with, it can't install`() = runTest {
        val result = installer(exitCode = 1, canOpen = false).install(Path(update.path))

        assertIs<InstallResult.NotSupported>(result)
    }
}
