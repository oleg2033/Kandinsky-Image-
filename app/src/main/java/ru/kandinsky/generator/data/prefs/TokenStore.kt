package ru.kandinsky.generator.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.kandinsky.generator.domain.ApiProvider

/**
 * Хранит Bearer-токен только в EncryptedSharedPreferences.
 * Токен не пишется в логи и не сохраняется в открытом виде.
 */
class TokenStore(context: Context) {

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        PREFS_NAME,
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private val _token = MutableStateFlow(prefs.getString(KEY_TOKEN, null))

    /** Текущий токен или null, если он не задан. */
    val token: StateFlow<String?> = _token.asStateFlow()

    private val _provider = MutableStateFlow(ApiProvider.fromId(prefs.getString(KEY_PROVIDER, null)))

    /** Выбранный сервис: GigaChat API или Kandinsky API. */
    val provider: StateFlow<ApiProvider> = _provider.asStateFlow()

    fun saveProvider(provider: ApiProvider) {
        prefs.edit().putString(KEY_PROVIDER, provider.id).apply()
        _provider.value = provider
    }

    fun save(rawToken: String) {
        val value = rawToken.trim().removePrefix("Bearer ").trim()
        if (value.isEmpty()) {
            clear()
            return
        }
        prefs.edit().putString(KEY_TOKEN, value).apply()
        _token.value = value
    }

    fun clear() {
        prefs.edit().remove(KEY_TOKEN).apply()
        _token.value = null
    }

    companion object {
        private const val PREFS_NAME = "kandinsky_secure_prefs"
        private const val KEY_TOKEN = "bearer_token"
        private const val KEY_PROVIDER = "api_provider"

        /** Убирает случайный префикс "Bearer " и пробелы, чтобы не отправить "Bearer Bearer ...". */
        fun normalize(raw: String?): String? = raw?.trim()
            ?.let { if (it.startsWith("Bearer ", ignoreCase = true)) it.substring(7).trim() else it }
            ?.takeIf { it.isNotEmpty() }
    }
}
