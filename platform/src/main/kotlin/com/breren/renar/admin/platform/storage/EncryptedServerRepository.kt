/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.846133
+ Revised: 	2026/12/08 19:10:56.944780
*/

/*
 * The paired servers, saved encrypted: AES-256-GCM with a key that never
 * leaves the Android Keystore, in the app's no-backup folder (and the
 * manifest turns backups off), so the list (with any Cloudflare token)
 * never reaches a backup or another app. Written to a temporary file of its
 * own and renamed, so a crash mid-write keeps the old list; one write at a
 * time (a cancelled flow's save may still be running when the next one
 * starts). The JSON form is the model's (ServerListCodec).
 */
package com.breren.renar.admin.platform.storage

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.servers.ServerList
import com.breren.renar.admin.model.servers.ServerListCodec
import com.breren.renar.admin.model.servers.ServerRepository
import com.breren.renar.admin.model.servers.StorageException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** [ServerRepository] in an encrypted file. */
class EncryptedServerRepository(
    private val file: File,
    private val log: Logger,
    private val keyAlias: String = STORAGE_KEY_ALIAS,
) : ServerRepository {
    private val writing = Mutex()
    private val folder: File = requireNotNull(file.absoluteFile.parentFile) { "${file.name} needs a folder" }

    override suspend fun load(): ServerList =
        withContext(Dispatchers.IO) {
            if (!file.isFile) return@withContext ServerList()
            val bytes =
                try {
                    file.readBytes()
                } catch (error: IOException) {
                    throw StorageException("the saved servers can't be read", error)
                }
            ServerListCodec.decode(decrypt(bytes).toString(Charsets.UTF_8))
        }

    override suspend fun save(list: ServerList) =
        writing.withLock {
            withContext(Dispatchers.IO) {
                val sealed = encrypt(ServerListCodec.encode(list).toByteArray(Charsets.UTF_8))
                writeReplacing(sealed)
                log.info("servers_saved", "count" to list.servers.size)
            }
        }

    /** Writes [sealed] to a temporary file of its own, then renames it over [file]. */
    private fun writeReplacing(sealed: ByteArray) {
        var temporary: File? = null
        try {
            folder.mkdirs()
            temporary = File.createTempFile(file.name, TEMPORARY_SUFFIX, folder)
            temporary.outputStream().use { out ->
                out.write(sealed)
                out.fd.sync()
            }
            if (!temporary.renameTo(file)) throw IOException("can't replace ${file.name}")
        } catch (error: IOException) {
            temporary?.delete()
            throw StorageException("the servers can't be saved", error)
        }
    }

    private fun encrypt(plain: ByteArray): ByteArray =
        crypto {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            cipher.iv + cipher.doFinal(plain)
        }

    private fun decrypt(sealed: ByteArray): ByteArray =
        crypto {
            if (sealed.size <= IV_BYTES) throw StorageException("the saved servers are cut short")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
            cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
        }

    private fun <T> crypto(block: () -> T): T =
        try {
            block()
        } catch (error: GeneralSecurityException) {
            throw StorageException("the servers' encryption failed", error)
        }

    // synchronized: two first saves at once would each make a key, and one list would be sealed with the loser
    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec
                .Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        log.info("storage_key_created")
        return generator.generateKey()
    }

    companion object {
        const val STORAGE_KEY_ALIAS = "renar-admin-storage"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val KEY_BITS = 256
        private const val TEMPORARY_SUFFIX = ".tmp"
    }
}
