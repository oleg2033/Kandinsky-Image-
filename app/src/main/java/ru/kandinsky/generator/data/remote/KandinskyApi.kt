package ru.kandinsky.generator.data.remote

import com.google.gson.JsonObject
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface KandinskyApi {

    /** Health-эндпоинт живёт в корне хоста, а не под /v1/. */
    @GET("https://kandinskyapi.sberdevices.ru/health")
    suspend fun health(): Response<HealthResponse>

    @POST("tasks/{model}")
    suspend fun createT2iTask(
        @Path("model") model: String,
        @Body body: T2iTaskRequest
    ): Response<CreateTaskResponse>

    @POST("tasks/{model}")
    suspend fun createI2iTask(
        @Path("model") model: String,
        @Body body: I2iTaskRequest
    ): Response<CreateTaskResponse>

    @POST("tasks/{model}")
    suspend fun createSuperresTask(
        @Path("model") model: String,
        @Body body: SuperresTaskRequest
    ): Response<CreateTaskResponse>

    @GET("tasks/{taskId}")
    suspend fun taskStatus(
        @Path("taskId") taskId: String
    ): Response<TaskStatusResponse>

    @GET("tasks/{taskId}/result")
    suspend fun taskResult(
        @Path("taskId") taskId: String
    ): Response<ResponseBody>

    @GET("credits")
    suspend fun credits(): Response<JsonObject>
}
