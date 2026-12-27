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
 * Картинка создаётся встроенной функцией text2image / image_generate:
 * - v2 POST /v2/chat/completions с tools=[{"image_generate":{}}] и tool_config (принудительный вызов),
 *   идентификатор картинки приходит в messages[].content[].files[];
 * - v1 POST /v1/chat/completions с function_call=auto, идентификатор приходит в <img src="file_id">.
 * Затем файл скачивается через GET /v1/files/{file_id}/content.
 * Референсы загружаются через POST /v1/files (purpose=general).
 */
interface GigaChatApi {

    @POST("v1/chat/completions")
    suspend fun chatCompletions(
        @Header("Authorization") authorization: String,
        @Body body: GigaChatChatRequest
    ): Response<JsonObject>

    @POST("v2/chat/completions")
    suspend fun chatCompletionsV2(
        @Header("Authorization") authorization: String,
        @Body body: GigaChatV2Request
    ): Response<JsonObject>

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

/** Запрос v2: встроенная функция image_generate вызывается принудительно. */
data class GigaChatV2Request(
    val model: String,
    val messages: List<GigaChatV2Message>,
    val tools: List<GigaChatV2Tool> = listOf(GigaChatV2Tool()),
    @SerializedName("tool_config") val toolConfig: GigaChatV2ToolConfig =
        GigaChatV2ToolConfig(mode = "forced", toolName = "image_generate")
)

data class GigaChatV2Tool(
    @SerializedName("image_generate") val imageGenerate: Map<String, Any> = emptyMap()
)

data class GigaChatV2ToolConfig(
    val mode: String,
    @SerializedName("tool_name") val toolName: String? = null
)

data class GigaChatV2Message(
    val role: String,
    val content: List<GigaChatV2Part>
)

data class GigaChatV2Part(
    val text: String? = null,
    val files: List<GigaChatV2File>? = null
)

data class GigaChatV2File(
    val id: String
)

data class GigaChatFileResponse(
    val id: String? = null
)

data class GigaChatTokenResponse(
    @SerializedName("access_token") val accessToken: String? = null,
    @SerializedName("expires_at") val expiresAt: Long? = null
)
