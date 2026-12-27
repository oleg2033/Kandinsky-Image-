package ru.kandinsky.generator.data.remote

import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * GigaChat API (https://api.giga.chat).
 * Картинка создаётся встроенной функцией text2image в POST /v1/chat/completions,
 * затем файл скачивается через GET /v1/files/{file_id}/content.
 */
interface GigaChatApi {

    @POST("v1/chat/completions")
    suspend fun chatCompletions(
        @Header("Authorization") authorization: String,
        @Body body: GigaChatChatRequest
    ): Response<GigaChatChatResponse>

    @GET("v1/files/{fileId}/content")
    suspend fun fileContent(
        @Header("Authorization") authorization: String,
        @Path("fileId") fileId: String
    ): Response<ResponseBody>

    @GET("v1/models")
    suspend fun models(
        @Header("Authorization") authorization: String
    ): Response<JsonObject>
}

data class GigaChatChatRequest(
    val model: String,
    val messages: List<GigaChatMessage>,
    @SerializedName("function_call") val functionCall: String = "auto"
)

data class GigaChatMessage(
    val role: String,
    val content: String
)

data class GigaChatChatResponse(
    val choices: List<GigaChatChoice>? = null
)

data class GigaChatChoice(
    val message: GigaChatAssistantMessage? = null,
    @SerializedName("finish_reason") val finishReason: String? = null
)

data class GigaChatAssistantMessage(
    val content: String? = null,
    val role: String? = null
)

data class GigaChatTokenResponse(
    @SerializedName("access_token") val accessToken: String? = null,
    @SerializedName("expires_at") val expiresAt: Long? = null
)
