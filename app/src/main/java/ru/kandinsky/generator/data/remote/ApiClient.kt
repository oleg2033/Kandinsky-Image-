package ru.kandinsky.generator.data.remote

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    /** Только HTTPS. */
    const val BASE_URL = "https://kandinskyapi.sberdevices.ru/v1/"

    /**
     * Создаёт Retrofit-клиент. Токен подставляется в заголовок Authorization
     * при каждом запросе и никуда не логируется (HTTP-логгер не подключён).
     */
    fun create(tokenProvider: () -> String?): KandinskyApi {
        val client = OkHttpClient.Builder()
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
}
