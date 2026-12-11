package com.ledgerly.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener

class ApiFailure(val status: Int, message: String): Exception(message)

/** Only the session cookie is persisted, encrypted with a non-exportable Android Keystore key. */
class SessionVault(context: Context) {
    private val prefs = context.getSharedPreferences("native-session", Context.MODE_PRIVATE)
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("ledgerly-session-v1", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("ledgerly-session-v1", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun save(value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        prefs.edit().putString("session", Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)).apply()
    }
    fun read(): String = try {
        val bytes = Base64.decode(prefs.getString("session", ""), Base64.NO_WRAP)
        if(bytes.size < 29) "" else Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12))); String(doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8) }
    } catch(_: Exception) { clear(); "" }
    fun clear() { prefs.edit().remove("session").apply() }
}

class Api(private val context: Context) {
    private val vault = SessionVault(context)
    private val prefs = context.getSharedPreferences("native-settings", Context.MODE_PRIVATE)
    var origin: String = prefs.getString("origin", "https://ledgerly.novaiq.in")!!; private set
    private var cookie = vault.read()
    var csrf = ""
    fun hasSession() = cookie.isNotEmpty()
    fun clear() { cookie = ""; csrf = ""; vault.clear() }
    fun setOrigin(raw: String) {
        val uri = try { URI(raw.trim().trimEnd('/')) } catch(_: Exception) { throw IllegalArgumentException("Enter a valid HTTPS server address.") }
        require(uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null && uri.path.isNullOrEmpty() && (uri.scheme == "https" || (BuildConfig.DEBUG && uri.scheme == "http"))) { "Use an HTTPS server address without a path." }
        val next = uri.toString()
        if(next != origin) { clear(); origin = next; prefs.edit().putString("origin", next).apply() }
    }
    suspend fun request(path: String, method: String = "GET", body: JSONObject? = null): Any = withContext(Dispatchers.IO) {
        val connection = URL(origin + "/api" + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method; connection.connectTimeout = 15_000; connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Origin", origin)
            if(cookie.isNotEmpty()) connection.setRequestProperty("Cookie", cookie)
            if(csrf.isNotEmpty()) connection.setRequestProperty("X-CSRF-Token", csrf)
            if(body != null) { connection.doOutput = true; connection.setRequestProperty("Content-Type", "application/json"); connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) } }
            val status = connection.responseCode
            val text = (if(status in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val result = try { JSONTokener(text).nextValue() } catch(_: Exception) { JSONObject() }
            if(status !in 200..299) throw ApiFailure(status, (result as? JSONObject)?.s("error")?.takeIf { it.isNotBlank() } ?: "Server returned $status. Check the workspace address.")
            connection.headerFields.entries.filter { it.key.equals("Set-Cookie", true) }.flatMap { it.value }.firstOrNull { it.startsWith("ledgerly=") }?.let {
                cookie = it.substringBefore(';'); if(cookie == "ledgerly=") clear() else vault.save(cookie)
            }
            result
        } catch(e: ApiFailure) { throw e }
        catch(e: Exception) { throw ApiFailure(0, if(method == "GET") "Cannot reach your workspace. Check your connection and retry." else "Could not confirm the result. Check entries before retrying; the same entry request is protected against duplicates.") }
        finally { connection.disconnect() }
    }
    suspend fun download(path: String): ByteArray = withContext(Dispatchers.IO) {
        val c = URL(origin + "/api" + path).openConnection() as HttpURLConnection
        try { c.connectTimeout=15_000; c.readTimeout=30_000; c.instanceFollowRedirects=false; c.setRequestProperty("Cookie",cookie)
            if(c.responseCode != 200) throw ApiFailure(c.responseCode,"Download failed. Sign in again if your session expired.")
            c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }
}
