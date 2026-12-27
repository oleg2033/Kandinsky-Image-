package ru.kandinsky.generator.data.remote

import com.google.gson.JsonObject
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface KandinskyApi {

    @GET("health")
    suspend fun health(): Response<HealthResponse>

    @POST("tasks/{model}")
    suspend fun <T> createTask(
        @Path("model") model: String,
        @Body body: TaskRequest<T>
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
