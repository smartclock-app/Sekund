package uk.dnpk.sekund.runtime.files

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConfigFolderDocumentsTest {
    private val parent: File = Files.createTempDirectory("sekund-docs").toFile()
    private val root: File = File(parent, "files").apply {
        mkdirs()
        File(this, "config.json").writeText("{}")
        File(this, "widgets").mkdir()
        File(this, "widgets/bins.widget.json").writeText("{}")
        File(this, "data/exports").mkdirs()
        File(this, "data/accounts.json").writeText("[]")
        File(this, "config.json.tmp").writeText("half")
    }
    private val documents = ConfigFolderDocuments(root)

    @AfterTest
    fun cleanUp() {
        parent.deleteRecursively()
    }

    @Test
    fun `ids and files map both ways`() {
        val widget = File(root, "widgets/bins.widget.json")
        assertEquals("sekund/widgets/bins.widget.json", documents.idOf(widget))
        assertEquals(widget.canonicalFile, documents.fileOf("sekund/widgets/bins.widget.json"))
        assertEquals(root.canonicalFile, documents.fileOf(ConfigFolderDocuments.ROOT_ID))
    }

    @Test
    fun `ids can't reach outside the folder`() {
        File(parent, "secret.txt").writeText("no")
        assertNull(documents.fileOf("sekund/../secret.txt"))
        assertNull(documents.fileOf("sekund/widgets/../../secret.txt"))
        assertNull(documents.fileOf("other/config.json"))
        assertNull(documents.fileOf("/etc/passwd"))

        // A symbolic link that leads out is refused too.
        Files.createSymbolicLink(File(root, "escape").toPath(), parent.toPath())
        assertNull(documents.fileOf("sekund/escape/secret.txt"))
    }

    @Test
    fun `children are folders first and skip tmp files`() {
        val names = documents.children(root).map { file -> file.name }
        assertEquals(listOf("data", "widgets", "config.json"), names)
    }

    @Test
    fun `data is read only, everything else can change`() {
        assertTrue(documents.isWritable(root))
        assertTrue(documents.isWritable(File(root, "config.json")))
        assertFalse(documents.isWritable(File(root, "data")))
        assertFalse(documents.isWritable(File(root, "data/accounts.json")))
        assertFailsWith<IllegalArgumentException> { documents.delete(File(root, "data/accounts.json")) }
        assertFailsWith<IllegalArgumentException> { documents.create(File(root, "data/exports"), "text/plain", "x.txt") }
        assertFailsWith<IllegalArgumentException> { documents.delete(root) }
    }

    @Test
    fun `create picks a free name and refuses bad ones`() {
        val widgets = File(root, "widgets")
        val made = documents.create(widgets, "application/json", "bins.widget.json")
        assertEquals("bins.widget (1).json", made.name)
        assertTrue(made.isFile)

        val folder = documents.create(root, ConfigFolderDocuments.FOLDER_MIME_TYPE, "notes")
        assertTrue(folder.isDirectory)

        assertFailsWith<IllegalArgumentException> { documents.create(root, "text/plain", "../out.txt") }
        assertFailsWith<IllegalArgumentException> { documents.create(root, "text/plain", "..") }
    }

    @Test
    fun `rename and delete`() {
        val renamed = documents.rename(File(root, "widgets/bins.widget.json"), "rubbish.widget.json")
        assertEquals(File(root, "widgets/rubbish.widget.json").canonicalFile, renamed.canonicalFile)
        assertFailsWith<IllegalArgumentException> { documents.rename(renamed, "../config.json") }
        assertFailsWith<IllegalArgumentException> { documents.rename(File(root, "config.json"), "widgets") }

        documents.delete(File(root, "widgets"))
        assertFalse(File(root, "widgets").exists())
    }

    @Test
    fun `mime types`() {
        assertEquals("application/json", ConfigFolderDocuments.mimeTypeOf(File(root, "config.json")))
        assertEquals(ConfigFolderDocuments.FOLDER_MIME_TYPE, ConfigFolderDocuments.mimeTypeOf(File(root, "widgets")))
        assertEquals("text/plain", ConfigFolderDocuments.mimeTypeOf(File("sekund.log")))
        assertEquals("application/zip", ConfigFolderDocuments.mimeTypeOf(File("a.zip")))
    }
}
