package com.baconologies.fitbakes

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ApiError(val status: Int, message: String) : IOException(message)

class NativeApi {
    suspend fun request(path: String, token: String = "", body: JSONObject? = null, method: String = if (body == null) "GET" else "POST"): JSONObject =
        withContext(Dispatchers.IO) {
            require(BuildConfig.BASE_URL.startsWith("https://"))
            require(path.matches(Regex("[A-Za-z0-9/_?=.&-]+")) && !path.contains(".."))
            val connection = URL(BuildConfig.BASE_URL + "/api/mobile/v1/" + path).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.requestMethod = method
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", "FitbakesAndroid/" + BuildConfig.VERSION_NAME)
                if (token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer " + token)
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader()?.use { reader ->
                    val out = StringBuilder()
                    val buffer = CharArray(8192)
                    while (true) {
                        val n = reader.read(buffer)
                        if (n < 0) break
                        if (out.length + n > 3_000_000) throw IOException("Server response too large")
                        out.append(buffer, 0, n)
                    }
                    out.toString()
                } ?: ""
                val data = runCatching { JSONObject(raw) }.getOrNull()
                if (status !in 200..299) {
                    val errors = data?.optJSONObject("errors")
                    val first = errors?.keys()?.asSequence()?.firstOrNull()?.let { errors?.optJSONArray(it)?.optString(0) }
                    throw ApiError(status, first ?: when (status) {
                        401 -> "Please sign in again."
                        403 -> "This action is not available for your account."
                        409 -> "Complete onboarding on the website, then refresh."
                        429 -> "Too many requests. Try again shortly."
                        else -> "Server request failed (HTTP $status)."
                    })
                }
                data ?: throw IOException("The mobile API returned an unexpected response. Check the Laravel deployment.")
            } finally {
                connection.disconnect()
            }
        }
}

class TokenVault(context: Context) {
    private val prefs = context.getSharedPreferences("hunter_session_v2", Context.MODE_PRIVATE)
    private val alias = "fitbakes_native_token"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    fun load(): String = runCatching {
        val value = prefs.getString("token", null) ?: return ""
        val parts = value.split(":")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
        String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrElse { clear(); "" }

    fun save(token: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        prefs.edit().putString("token", Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply()
    }

    fun account():String=prefs.getString("account","").orEmpty()
    fun setAccount(value:String){prefs.edit().putString("account",value).apply()}
    fun clear() { prefs.edit().remove("token").remove("account").apply() }
}

fun progressFraction(current: Int, required: Int): Float = if (required <= 0) 0f else (current.toFloat() / required).coerceIn(0f, 1f)
fun payload(vararg pairs: Pair<String, Any?>): JSONObject = JSONObject().apply { pairs.forEach { (key, value) -> if (value != null) put(key, value) } }
fun JSONObject.obj(key: String): JSONObject = optJSONObject(key) ?: JSONObject()
fun JSONObject.rows(key: String): List<JSONObject> {
    val array = optJSONArray(key) ?: return emptyList()
    return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
}
