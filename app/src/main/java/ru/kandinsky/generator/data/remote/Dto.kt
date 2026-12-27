package ru.kandinsky.generator.data.remote

import com.google.gson.annotations.SerializedName

data class T2iTaskRequest(
    val censor: Boolean,
    val params: T2iParams
)

data class I2iTaskRequest(
    val censor: Boolean,
    val params: I2iParams
)

data class SuperresTaskRequest(
    val censor: Boolean,
    val params: SuperresParams
)

data class T2iParams(
    val query: String,
    val resolution: String,
    val beautificator: String? = null
)

data class I2iParams(
    val query: String,
    val image: List<String>,
    val beautificator: String? = null,
    val resolution: String? = null
)

data class SuperresParams(
    val image: String,
    val upscale: Int,
    val creativity: Int? = null
)

data class CreateTaskResponse(
    @SerializedName("task_id") val taskId: String? = null,
    val status: String? = null
)

data class TaskStatusResponse(
    val status: String? = null,
    val reason: String? = null,
    val error: String? = null
)

/** Ответ /result в JSON-виде (по ТЗ). Реальный API может вернуть бинарный файл — поддержаны оба варианта. */
data class ResultResponse(
    val images: List<String>? = null
)

data class HealthResponse(
    val status: String? = null
)
