package com.learn2win.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import com.learn2win.ai.AiException
import com.learn2win.ai.Material
import com.learn2win.core.AttemptLog
import com.learn2win.core.Session
import com.learn2win.core.StudyTopic
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Everything the app keeps, all of it on the phone. */
class Storage(private val context: Context, private val secretKey: () -> SecretKey = ::phoneKey) {
    private val json = Json { ignoreUnknownKeys = true }
    private val attemptsFile = File(context.filesDir, "attempts.jsonl")
    private val topicsFile = AtomicFile(File(context.filesDir, "topics.json"))
    private val state = context.getSharedPreferences("state", Context.MODE_PRIVATE)
    private val secrets = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    val attempts = AttemptLog(attemptsFile)

    var topics: List<StudyTopic>
        get() = if (!topicsFile.baseFile.exists()) emptyList() else json.decodeFromString(topicsFile.readFully().decodeToString())
        set(value) {
            val out = topicsFile.startWrite()
            try { out.write(json.encodeToString(value).toByteArray()); topicsFile.finishWrite(out) } catch (e: IOException) { topicsFile.failWrite(out); throw e }
        }

    /** The problem on screen, so closing the app doesn't lose it. */
    var session: Session?
        get() = state.getString("session", null)?.let { runCatching { json.decodeFromString<Session>(it) }.getOrNull() }
        set(value) = state.edit().putString("session", value?.let { json.encodeToString(it) }).apply()

    /** Encrypted with a key that never leaves the phone's secure storage. */
    var apiKey: String?
        get() = secrets.getString("api_key", null)?.let {
            try {
                val raw = Base64.decode(it, Base64.NO_WRAP)
                val cipher = Cipher.getInstance(AES)
                cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, raw, 0, IV))
                cipher.doFinal(raw, IV, raw.size - IV).decodeToString()
            } catch (_: GeneralSecurityException) { null } // The phone's key was reset, so ask for the API key again.
        }
        set(value) {
            if (value == null) { secrets.edit().remove("api_key").apply(); return }
            val cipher = Cipher.getInstance(AES).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
            secrets.edit().putString("api_key", Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()), Base64.NO_WRAP)).apply()
        }

    fun exportAttempts(to: Uri) {
        context.contentResolver.openOutputStream(to)?.use { out -> if (attemptsFile.exists()) attemptsFile.inputStream().use { it.copyTo(out) } }
            ?: throw IOException("No output stream")
    }

    fun fileName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: "Your file"

    fun material(uri: Uri): Material {
        val type = context.contentResolver.getType(uri).orEmpty()
        val name = fileName(uri)
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { it.readAtMost(MAX_FILE) }
        } catch (e: IOException) { throw AiException("Couldn't open this file.", e) } catch (e: SecurityException) { throw AiException("Couldn't open this file. Choose it again.", e) }
            ?: throw AiException("This file is over 20 MB. Try one chapter at a time.")
        return when {
            type == "application/pdf" -> Material.Pdf(name, bytes)
            type.startsWith("image/") -> Material.Image(name, "image/jpeg", shrink(bytes))
            type.startsWith("text/") -> Material.Text(bytes.decodeToString())
            else -> throw AiException("Use a PDF, a photo or a text file.")
        }
    }

    private fun java.io.InputStream.readAtMost(max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            if (out.size() > max) return null
        }
    }

    private fun shrink(bytes: ByteArray): ByteArray {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        var sample = 1
        while (maxOf(size.outWidth, size.outHeight) / (sample * 2) >= 2000) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw AiException("Couldn't read this photo.")
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    }

    private companion object {
        const val AES = "AES/GCM/NoPadding"
        const val IV = 12
        const val MAX_FILE = 20 * 1024 * 1024
    }
}

/** A key made and held by the phone's keystore. The app can use it but can't read it. */
private fun phoneKey(): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey("api_key", null) as? SecretKey)?.let { return it }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
        init(KeyGenParameterSpec.Builder("api_key", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
    }.generateKey()
}
