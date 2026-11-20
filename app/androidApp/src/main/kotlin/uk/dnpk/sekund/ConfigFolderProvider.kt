package uk.dnpk.sekund

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import uk.dnpk.sekund.runtime.AndroidPaths
import uk.dnpk.sekund.runtime.files.ConfigFolderDocuments
import java.io.File
import java.io.FileNotFoundException

/**
 * Shows Sekund's folder (config.json, widgets, auth-providers, logs…) as "Sekund" in the Files app and
 * in any app's file picker. Android 11+ hides `Android/data/<app>` from the Files app, so without this
 * the only way in would be adb or a USB cable.
 *
 * Only the system can talk to a documents provider directly (MANAGE_DOCUMENTS in the manifest); other
 * apps get a single file at a time, when the user picks it. `data` is read-only (see
 * [ConfigFolderDocuments]). Edits to config.json are picked up live, like any hand edit.
 */
class ConfigFolderProvider : DocumentsProvider() {
    /** Worked out on first use: the provider is created before the app's own setup runs. */
    private val documents: ConfigFolderDocuments by lazy {
        val context = requireNotNull(context) { "Provider not attached yet" }
        ConfigFolderDocuments(File(AndroidPaths.resolve(context).configDir.toString()))
    }

    private val authority: String
        get() = requireNotNull(context).packageName + AUTHORITY_SUFFIX

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val root = documents.fileOf(ConfigFolderDocuments.ROOT_ID) ?: return cursor
        cursor.newRow().apply {
            add(Root.COLUMN_ROOT_ID, ConfigFolderDocuments.ROOT_ID)
            add(Root.COLUMN_DOCUMENT_ID, ConfigFolderDocuments.ROOT_ID)
            add(Root.COLUMN_TITLE, "Sekund")
            add(Root.COLUMN_SUMMARY, "Settings, widgets and logs")
            add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
            add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD)
            add(Root.COLUMN_AVAILABLE_BYTES, root.freeSpace)
        }
        return cursor
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        addRow(cursor, fileFor(documentId))
        return cursor
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val folder = fileFor(parentDocumentId)
        for (child in documents.children(folder)) addRow(cursor, child)
        // So the Files app refreshes when something is added, renamed or deleted here.
        cursor.setNotificationUri(requireNotNull(context).contentResolver, childrenUri(parentDocumentId))
        return cursor
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        val parent = documents.fileOf(parentDocumentId) ?: return false
        val child = documents.fileOf(documentId) ?: return false
        return child.path.startsWith(parent.path + File.separator)
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val file = fileFor(documentId)
        val writing = mode.contains('w') || mode.contains('t') || mode.contains('a')
        if (writing && !documents.isWritable(file)) throw FileNotFoundException("$documentId is read-only")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val created = changing { documents.create(fileFor(parentDocumentId), mimeType, displayName) }
        notifyChildrenChanged(parentDocumentId)
        return documents.idOf(created)
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val file = fileFor(documentId)
        val renamed = changing { documents.rename(file, displayName) }
        notifyChildrenChanged(documents.idOf(file.parentFile))
        return documents.idOf(renamed)
    }

    override fun deleteDocument(documentId: String) {
        val file = fileFor(documentId)
        val parentId = documents.idOf(file.parentFile)
        changing { documents.delete(file) }
        notifyChildrenChanged(parentId)
    }

    /** One row describing [file], with what the Files app may do with it. */
    private fun addRow(cursor: MatrixCursor, file: File) {
        var flags = 0
        if (documents.isWritable(file)) {
            flags = if (file.isDirectory) {
                Document.FLAG_DIR_SUPPORTS_CREATE
            } else {
                Document.FLAG_SUPPORTS_WRITE
            }
            if (file != documents.fileOf(ConfigFolderDocuments.ROOT_ID)) {
                flags = flags or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
            }
        }
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, documents.idOf(file))
            add(Document.COLUMN_DISPLAY_NAME, if (file == documents.fileOf(ConfigFolderDocuments.ROOT_ID)) "Sekund" else file.name)
            add(Document.COLUMN_MIME_TYPE, ConfigFolderDocuments.mimeTypeOf(file))
            add(Document.COLUMN_SIZE, if (file.isDirectory) null else file.length())
            add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            add(Document.COLUMN_FLAGS, flags)
        }
    }

    /** The file behind [documentId]; the Files app expects FileNotFoundException for a bad or missing one. */
    private fun fileFor(documentId: String): File {
        val file = documents.fileOf(documentId) ?: throw FileNotFoundException("No such document: $documentId")
        if (!file.exists()) throw FileNotFoundException("$documentId no longer exists")
        return file
    }

    /** Runs a change, turning our refusals into the exception the Files app shows as an error. */
    private fun <T> changing(change: () -> T): T = try {
        change()
    } catch (refused: IllegalArgumentException) {
        throw FileNotFoundException(refused.message)
    } catch (failed: IllegalStateException) {
        throw FileNotFoundException(failed.message)
    }

    private fun childrenUri(parentDocumentId: String) = DocumentsContract.buildChildDocumentsUri(authority, parentDocumentId)

    private fun notifyChildrenChanged(parentDocumentId: String) {
        requireNotNull(context).contentResolver.notifyChange(childrenUri(parentDocumentId), null)
    }

    companion object {
        /** Added to the package name to make the provider's authority (matches the manifest). */
        const val AUTHORITY_SUFFIX: String = ".documents"

        private val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_ICON,
            Root.COLUMN_FLAGS,
            Root.COLUMN_AVAILABLE_BYTES,
        )

        private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
        )
    }
}
