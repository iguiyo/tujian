package com.iguiyo.tujian.util

import android.content.Context
import com.iguiyo.tujian.data.db.AppDatabase
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 备份与恢复：打包数据库 + 媒体文件，可选口令加密（PBKDF2 + AES-GCM）。
 * 模型文件体积大，不纳入备份包。
 */
object BackupManager {

    private const val MAGIC = "TJBAK1"
    private const val SALT_SIZE = 16
    private const val IV_SIZE = 12

    data class BackupResult(
        val file: File,
        val encrypted: Boolean
    )

    fun backupDir(context: Context): File = FileUtils.dir(context, FileUtils.DIR_BACKUP)

    fun listBackups(context: Context): List<File> =
        backupDir(context).listFiles()?.filter { it.isFile && it.length() > 0 }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun createBackup(context: Context, encrypt: Boolean, password: String?): BackupResult {
        val dir = backupDir(context)
        val timestamp = System.currentTimeMillis()
        val zip = File(dir, "tujian_backup_$timestamp.zip")
        val dbFile = context.getDatabasePath(AppDatabase.NAME)
        val entries = buildMap {
            if (dbFile.exists()) put("db/${AppDatabase.NAME}", dbFile)
            val media = File(FileUtils.root(context), "media")
            if (media.exists()) put("media", media)
        }
        if (entries.isEmpty()) throw IllegalStateException("暂无可备份的数据")
        FileUtils.zip(zip, entries)

        if (!encrypt || password.isNullOrBlank()) {
            return BackupResult(zip, encrypted = false)
        }
        val target = File(dir, "tujian_backup_$timestamp.tjb")
        encryptFile(zip, target, password)
        zip.delete()
        return BackupResult(target, encrypted = true)
    }

    fun isEncrypted(file: File): Boolean {
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(MAGIC.length)
                if (input.read(header) != MAGIC.length) return false
                String(header, Charsets.US_ASCII) == MAGIC
            }
        }.getOrDefault(false)
    }

    /** 恢复备份，返回是否成功。成功后建议重启 App。 */
    fun restore(context: Context, source: File, password: String?): Result<Unit> {
        return runCatching {
            val staging = File(context.cacheDir, "restore_${System.currentTimeMillis()}")
            val zip: File
            if (isEncrypted(source)) {
                if (password.isNullOrBlank()) throw IllegalArgumentException("该备份已加密，请输入口令")
                zip = File(context.cacheDir, "restore_${System.currentTimeMillis()}.zip")
                decryptFile(source, zip, password)
            } else {
                zip = source
            }
            FileUtils.unzip(zip, staging)
            if (zip != source) zip.delete()

            val dbFile = File(staging, "db/${AppDatabase.NAME}")
            if (!dbFile.exists() || dbFile.length() < 100) {
                throw IllegalArgumentException("备份包缺少数据库文件，已取消恢复")
            }
            val header = ByteArray(16)
            FileInputStream(dbFile).use { it.read(header) }
            if (!String(header, Charsets.US_ASCII).startsWith("SQLite format 3")) {
                throw IllegalArgumentException("数据库文件校验失败，已取消恢复")
            }

            AppDatabase.close()
            val targetDb = context.getDatabasePath(AppDatabase.NAME)
            targetDb.parentFile?.mkdirs()
            targetDb.delete()
            File(targetDb.path + "-wal").delete()
            File(targetDb.path + "-shm").delete()
            FileUtils.copyFile(dbFile, targetDb)

            val stagedMedia = File(staging, "media")
            if (stagedMedia.exists()) {
                val targetMedia = File(FileUtils.root(context), "media")
                if (targetMedia.exists()) targetMedia.deleteRecursively()
                FileUtils.copyDir(stagedMedia, targetMedia)
            }
            staging.deleteRecursively()
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, 12000, 256)
        val key = factory.generateSecret(spec).encoded
        return SecretKeySpec(key, "AES")
    }

    private fun encryptFile(source: File, target: File, password: String) {
        val salt = ByteArray(SALT_SIZE).also { java.security.SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt))
        val iv = cipher.iv
        FileOutputStream(target).buffered().use { output ->
            output.write(MAGIC.toByteArray(Charsets.US_ASCII))
            output.write(salt)
            output.write(iv)
            CipherOutputStream(output, cipher).use { cipherOut ->
                source.inputStream().use { it.copyTo(cipherOut) }
            }
        }
    }

    private fun decryptFile(source: File, target: File, password: String) {
        FileInputStream(source).buffered().use { input ->
            val magic = ByteArray(MAGIC.length)
            input.read(magic)
            if (String(magic, Charsets.US_ASCII) != MAGIC) throw IllegalArgumentException("不是有效的加密备份文件")
            val salt = ByteArray(SALT_SIZE).also { input.read(it) }
            val iv = ByteArray(IV_SIZE).also { input.read(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
            FileOutputStream(target).use { output ->
                CipherInputStream(input, cipher).use { cipherIn -> cipherIn.copyTo(output) }
            }
        }
    }
}
