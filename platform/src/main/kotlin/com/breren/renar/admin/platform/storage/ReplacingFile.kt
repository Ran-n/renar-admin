/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 21:42:47.121738
+ Revised: 	2026/12/08 23:40:11.872172
*/

/*
 * A file written whole or not at all, one write at a time: each write
 * goes to a temporary file of its own in the same folder, is synced, and
 * is then moved over the file in one step, so a crash or a full disk
 * leaves the previous content. Writes queue on a lock, so two quick saves
 * never interleave and the later one is what stays.
 */
package com.breren.renar.admin.platform.storage

import com.breren.renar.admin.model.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** [file], replaced whole by each [write]; [deleteFile] is File.delete, replaceable in tests. */
class ReplacingFile(
    private val file: File,
    private val log: Logger,
    private val deleteFile: (File) -> Boolean = File::delete,
) {
    private val writing = Mutex()
    private val folder: File = requireNotNull(file.absoluteFile.parentFile) { "${file.name} needs a folder" }

    /** Writes what [content] makes (made under the lock, so writes keep their order); [IOException] on failure. */
    suspend fun write(content: () -> ByteArray) =
        writing.withLock {
            withContext(Dispatchers.IO) { replaceWith(content()) }
        }

    private fun replaceWith(bytes: ByteArray) {
        folder.mkdirs()
        val temporary = File.createTempFile(file.name, TEMPORARY_SUFFIX, folder)
        try {
            temporary.outputStream().use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } finally {
            // Moved over the file, it is gone; one still here that can't be deleted is a leftover to report.
            if (temporary.exists() &&
                !deleteFile(temporary)
            ) {
                log.warn("temporary_not_deleted", "file" to temporary.name)
            }
        }
    }

    companion object {
        const val TEMPORARY_SUFFIX = ".tmp"
    }
}
