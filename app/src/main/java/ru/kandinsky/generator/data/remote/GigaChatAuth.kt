package ru.kandinsky.generator.data.remote

import android.content.Context
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.kandinsky.generator.data.prefs.TokenStore
import ru.kandinsky.generator.data.repository.ApiFailure
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Авторизация GigaChat API.
 * Принимает ключ авторизации (Base64 от "client_id:client_secret") или готовый токен доступа.
 * Ключ авторизации обменивается на токен доступа через POST /api/v2/oauth.
 * Токен доступа живёт 30 минут, поэтому он кешируется в памяти.
 */
class GigaChatTokenProvider(
    context: Context,
    private val rawTokenProvider: () -> String?
) {
    private val gson = Gson()
    private val client = RussianTrust.apply(OkHttpClient.Builder(), context)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    private var cachedRaw: String? = null
    private var cachedToken: String? = null
    private var cachedExpiresAt: Long = 0L

    suspend fun accessToken(): String = withContext(Dispatchers.IO) {
        val raw = TokenStore.normalize(rawTokenProvider())
            ?: throw ApiFailure(401, "Токен не задан")
        if (!looksLikeAuthorizationKey(raw)) return@withContext raw
        synchronized(this@GigaChatTokenProvider) {
            val now = System.currentTimeMillis()
            val cached = cachedToken
            if (cached != null && cachedRaw == raw && now < cachedExpiresAt - 60_000L) {
                return@withContext cached
            }
            var last: ApiFailure? = null
            for (scope in SCOPES) {
                val request = Request.Builder()
                    .url(OAUTH_URL)
                    .header("Authorization", "Basic $raw")
                    .header("RqUID", UUID.randomUUID().toString())
                    .header("Accept", "application/json")
                    .post(FormBody.Builder().add("scope", scope).build())
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val parsed = runCatching { gson.fromJson(body, GigaChatTokenResponse::class.java) }.getOrNull()
                        val token = parsed?.accessToken?.takeIf { it.isNotBlank() }
                            ?: throw ApiFailure(401, "GigaChat не вернул токен доступа")
                        val rawExpires = parsed?.expiresAt ?: 0L
                        val expiresAt = if (rawExpires in 1..9_999_999_999L) rawExpires * 1000 else rawExpires
                        cachedRaw = raw
                        cachedToken = token
                        cachedExpiresAt = if (expiresAt > now) expiresAt else now + 25 * 60_000L
                        return@withContext token
                    }
                    last = ApiFailure(response.code, parseError(body))
                }
            }
            throw last ?: ApiFailure(401, "Не удалось получить токен доступа GigaChat")
        }
    }

    /** Ключ авторизации — это Base64 от строки "client_id:client_secret". */
    private fun looksLikeAuthorizationKey(raw: String): Boolean {
        if (raw.length < 8) return false
        val normalized = raw.replace('-', '+').replace('_', '/').trimEnd('=')
        val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
        val bytes = runCatching { Base64.decode(padded, Base64.DEFAULT) }.getOrNull() ?: return false
        val text = String(bytes, Charsets.UTF_8)
        val colon = text.indexOf(':')
        return colon in 1 until text.length - 1 && text.all { it.code in 33..126 }
    }

    private fun parseError(raw: String): String {
        if (raw.isBlank()) return ""
        return runCatching {
            val root = JsonParser.parseString(raw)
            if (root.isJsonObject) {
                val obj = root.asJsonObject
                listOf("message", "error_description", "error", "detail")
                    .firstNotNullOfOrNull { key ->
                        obj.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
                    } ?: raw.take(300)
            } else {
                raw.take(300)
            }
        }.getOrElse { raw.take(300) }
    }

    companion object {
        private const val OAUTH_URL = "https://ngw.devices.sberbank.ru:9443/api/v2/oauth"
        private val SCOPES = listOf("GIGACHAT_API_PERS", "GIGACHAT_API_B2B", "GIGACHAT_API_CORP")
    }
}
