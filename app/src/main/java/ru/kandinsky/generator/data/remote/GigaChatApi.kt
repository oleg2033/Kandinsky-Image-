package ru.kandinsky.generator.data.remote

import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

/**
 * GigaChat API (https://api.giga.chat).
 * Картинка создаётся встроенной функцией text2image в POST /v1/chat/completions,
 * затем файл скачивается через GET /v1/files/{file_id}/content.
 * Референсы загружаются через POST /v1/files (purpose=general) и передаются
 * в сообщении в массиве attachments.
 */
interface GigaChatApi {

    @POST("v1/chat/completions")
    suspend fun chatCompletions(
        @Header("Authorization") authorization: String,
        @Body body: GigaChatChatRequest
    ): Response<GigaChatChatResponse>

    @Multipart
    @POST("v1/files")
    suspend fun uploadFile(
        @Header("Authorization") authorization: String,
        @Part file: MultipartBody.Part,
        @Part("purpose") purpose: RequestBody
    ): Response<GigaChatFileResponse>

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
    val content: String,
    /** Идентификаторы загруженных файлов (референсов). null не отправляется. */
    val attachments: List<String>? = null
)

data class GigaChatFileResponse(
    val id: String? = null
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
