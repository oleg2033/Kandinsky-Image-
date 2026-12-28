package ru.kandinsky.generator.data.remote

import android.content.Context
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    /** Только HTTPS. */
    const val BASE_URL = "https://kandinskyapi.sberdevices.ru/v1/"
    const val GIGACHAT_BASE_URL = "https://api.giga.chat/"

    /**
     * Создаёт Retrofit-клиент. Токен подставляется в заголовок Authorization
     * при каждом запросе и никуда не логируется (HTTP-логгер не подключён).
     */
    fun create(context: Context, tokenProvider: () -> String?): KandinskyApi {
        val client = RussianTrust.apply(OkHttpClient.Builder(), context)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .callTimeout(180, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                val token = ru.kandinsky.generator.data.prefs.TokenStore.normalize(tokenProvider()).orEmpty()
                val builder = request.newBuilder()
                    .header("Accept", "application/json")
                if (token.isNotEmpty()) {
                    builder.header("Authorization", "Bearer $token")
                }
                chain.proceed(builder.build())
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(KandinskyApi::class.java)
    }

    /** Клиент GigaChat API. Авторизация передаётся в каждый запрос явно. */
    fun createGigaChat(context: Context): GigaChatApi {
        val client = RussianTrust.apply(OkHttpClient.Builder(), context)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(240, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(GIGACHAT_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GigaChatApi::class.java)
    }
}
