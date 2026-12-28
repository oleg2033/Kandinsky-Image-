package ru.kandinsky.generator.data.repository

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import ru.kandinsky.generator.data.local.GenerationDao
import ru.kandinsky.generator.data.local.GenerationEntity
import ru.kandinsky.generator.data.remote.CreateTaskResponse
import ru.kandinsky.generator.data.remote.GigaChatApi
import ru.kandinsky.generator.data.remote.GigaChatChatRequest
import ru.kandinsky.generator.data.remote.GigaChatMessage
import ru.kandinsky.generator.data.remote.GigaChatTokenProvider
import ru.kandinsky.generator.data.remote.GigaChatV2File
import ru.kandinsky.generator.data.remote.GigaChatV2Message
import ru.kandinsky.generator.data.remote.GigaChatV2Part
import ru.kandinsky.generator.data.remote.GigaChatV2Request
import ru.kandinsky.generator.data.remote.I2iParams
import ru.kandinsky.generator.data.remote.I2iTaskRequest
import ru.kandinsky.generator.data.remote.KandinskyApi
import ru.kandinsky.generator.data.remote.ResultResponse
import ru.kandinsky.generator.data.remote.SuperresParams
import ru.kandinsky.generator.data.remote.SuperresTaskRequest
import ru.kandinsky.generator.data.remote.T2iParams
import ru.kandinsky.generator.data.remote.T2iTaskRequest
import ru.kandinsky.generator.domain.ApiProvider
import ru.kandinsky.generator.domain.CreditsResult
import ru.kandinsky.generator.domain.GenerationOutcome
import ru.kandinsky.generator.domain.GenerationRequest
import ru.kandinsky.generator.domain.Mode
import ru.kandinsky.generator.domain.TaskStage
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale

class ApiFailure(val code: Int, override val message: String) : Exception(message)

/**
 * Асинхронная работа с API Kandinsky 6:
 * POST /tasks/<model> -> task_id, опрос GET /tasks/{task_id} каждые 2.5 с (таймаут 120 с),
 * затем GET /tasks/{task_id}/result и немедленное локальное сохранение.
 */
class GenerationRepository(
    context: Context,
    private val api: KandinskyApi,
    private val gigaChatApi: GigaChatApi,
    private val gigaChatTokens: GigaChatTokenProvider,
    private val dao: GenerationDao,
    private val gson: Gson
) {

    private val appContext = context.applicationContext
    private val baseDir: File get() = File(appContext.filesDir, GENERATIONS_DIR)

    fun observeHistory(): Flow<List<GenerationEntity>> = dao.observeAll()

    /**
     * Проверка токена через авторизованный запрос GET /tasks/0.
     * GET /health не требует токена и ничего не проверяет.
     * Неверный токен -> 401/403. Верный токен -> 400/404 (задача не найдена), это успех.
     */
    suspend fun checkHealth(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val response = api.taskStatus("0")
            val code = response.code()
            if (code == 401 || code == 403 || code >= 500) {
                throw ApiFailure(code, parseDetail(safeErrorBody(response.errorBody())))
            }
            "ok"
        }
    }

    /** Проверка токена GigaChat: обмен ключа авторизации на токен доступа и запрос списка моделей. */
    suspend fun checkGigaChat(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val token = gigaChatTokens.accessToken()
            val response = gigaChatApi.models("Bearer $token")
            val code = response.code()
            if (code == 401 || code == 403 || code >= 500) {
                throw ApiFailure(code, parseDetail(safeErrorBody(response.errorBody())))
            }
            "ok"
        }
    }

    /** Создаёт задачу и ждёт результат. */
    suspend fun submit(
        request: GenerationRequest,
        provider: ApiProvider = ApiProvider.KANDINSKY,
        onStage: (TaskStage) -> Unit
    ): GenerationOutcome = withContext(Dispatchers.IO) {
        if (provider == ApiProvider.GIGACHAT) {
            return@withContext submitGigaChat(request, onStage)
        }
        onStage(TaskStage.SENDING)
        val taskId = try {
            createTask(request)
        } catch (f: ApiFailure) {
            return@withContext mapFailure(f)
        } catch (e: IOException) {
            return@withContext GenerationOutcome.Error("Нет соединения с сервером. Проверьте интернет и повторите попытку.")
        } catch (e: Exception) {
            return@withContext GenerationOutcome.Error(e.message ?: "Не удалось отправить запрос")
        }

        val entity = GenerationEntity(
            id = taskId,
            mode = request.mode.id,
            prompt = request.prompt.trim().ifBlank { null },
            resolution = when (request.mode) {
                Mode.SIMPLE -> FIXED_RESOLUTION
                Mode.ADVANCED, Mode.EDIT -> request.resolution
                Mode.UPSCALE -> null
            },
            beautificator = if (request.mode == Mode.UPSCALE) null else request.beautificator,
            censor = if (request.mode == Mode.UPSCALE) null else request.censor,
            upscale = request.upscale,
            creativity = request.creativity,
            status = STATUS_NEW,
            reason = null,
            localImagePaths = "[]",
            createdAt = System.currentTimeMillis(),
            completedAt = null
        )
        runCatching { dao.upsert(entity) }
        waitForResult(taskId, onStage)
    }

    /** Продолжает опрос уже созданной задачи (например, после таймаута). */
    suspend fun waitForResult(
        taskId: String,
        onStage: (TaskStage) -> Unit
    ): GenerationOutcome = withContext(Dispatchers.IO) {
        val deadline = SystemClock.elapsedRealtime() + POLL_TIMEOUT_MS
        var lastStage: TaskStage? = null
        var outcome: GenerationOutcome? = null

        while (outcome == null) {
            val response: Response<ru.kandinsky.generator.data.remote.TaskStatusResponse> = try {
                api.taskStatus(taskId)
            } catch (e: IOException) {
                if (SystemClock.elapsedRealtime() >= deadline) {
                    outcome = timeoutOutcome(taskId)
                    break
                }
                delay(POLL_INTERVAL_MS)
                continue
            }

            if (!response.isSuccessful) {
                outcome = mapFailure(ApiFailure(response.code(), parseDetail(safeErrorBody(response.errorBody()))))
                break
            }

            val body = response.body()
            val rawStatus = (body?.status ?: "").lowercase(Locale.ROOT)
            outcome = when (rawStatus) {
                "new", "queued", "pending", "created", "waiting" -> {
                    lastStage = report(onStage, lastStage, TaskStage.QUEUED)
                    null
                }
                "processing", "running", "in_progress", "generating" -> {
                    lastStage = report(onStage, lastStage, TaskStage.GENERATING)
                    null
                }
                "done", "success", "succeeded", "completed", "finished" -> {
                    onStage(TaskStage.FINISHING)
                    downloadResult(taskId, onStage)
                }
                "fail", "failed", "error", "canceled", "cancelled" -> {
                    val reason = body?.reason?.takeIf { it.isNotBlank() }
                        ?: body?.error?.takeIf { it.isNotBlank() }
                        ?: "Генерация не удалась (статус: $rawStatus)"
                    runCatching { dao.markFailed(taskId, reason = reason, completedAt = System.currentTimeMillis()) }
                    GenerationOutcome.Failed(reason, taskId)
                }
                else -> {
                    lastStage = report(onStage, lastStage, TaskStage.GENERATING)
                    null
                }
            }

            if (outcome == null) {
                if (SystemClock.elapsedRealtime() >= deadline) {
                    outcome = timeoutOutcome(taskId)
                    break
                }
                delay(POLL_INTERVAL_MS)
            }
        }
        outcome ?: timeoutOutcome(taskId)
    }

    /** Удаляет запись и локальные файлы. */
    suspend fun delete(entity: GenerationEntity) = withContext(Dispatchers.IO) {
        dao.deleteById(entity.id)
        File(baseDir, entity.id).deleteRecursively()
        Unit
    }

    /** Получает остаток токенов. 403 -> Unsupported. */
    suspend fun fetchCredits(): CreditsResult = withContext(Dispatchers.IO) {
        try {
            val response = api.credits()
            when {
                response.code() == 403 || response.code() == 404 || response.code() == 405 -> CreditsResult.Unsupported
                !response.isSuccessful -> CreditsResult.Error("Ошибка запроса остатка (${response.code()})")
                else -> {
                    val balance = response.body()?.let { extractBalance(it) }
                    if (balance != null) {
                        CreditsResult.Available(balance)
                    } else {
                        CreditsResult.Error("Не удалось прочитать остаток токенов")
                    }
                }
            }
        } catch (e: IOException) {
            CreditsResult.Error("Нет соединения")
        } catch (e: Exception) {
            CreditsResult.Error(e.message ?: "Ошибка запроса остатка")
        }
    }

    /**
     * Генерация через GigaChat API.
     * POST /v1/chat/completions с function_call=auto -> модель вызывает text2image и возвращает
     * <img src="file_id"> -> GET /v1/files/{file_id}/content -> сохранение файла.
     */
    private suspend fun submitGigaChat(
        request: GenerationRequest,
        onStage: (TaskStage) -> Unit
    ): GenerationOutcome {
        if (request.mode == Mode.UPSCALE) {
            return GenerationOutcome.Error(
                "GigaChat API не поддерживает увеличение (Upscale). Он работает только через Kandinsky API. " +
                    "Переключите API в «Настройках»."
            )
        }
        val prompt = request.prompt.trim()
        if (prompt.isBlank()) return GenerationOutcome.Error("Введите промпт")

        onStage(TaskStage.SENDING)
        val accessToken = try {
            gigaChatTokens.accessToken()
        } catch (f: ApiFailure) {
            return mapFailure(f, ApiProvider.GIGACHAT)
        } catch (e: IOException) {
            return GenerationOutcome.Error("Нет соединения с сервером GigaChat. Проверьте интернет и повторите попытку.")
        }

        // Референсы: POST /v1/files -> id -> массив attachments в сообщении.
        val hasRefs = request.imagesBase64.isNotEmpty()
        val referenceIds = ArrayList<String>()
        if (hasRefs) {
            val purpose = "general".toRequestBody("text/plain".toMediaType())
            for (encoded in request.imagesBase64.take(MAX_GIGACHAT_REFS)) {
                val bytes = runCatching { Base64.decode(encoded, Base64.DEFAULT) }.getOrNull()
                    ?: return GenerationOutcome.Error("Не удалось прочитать изображение-референс")
                val isPng = bytes.size > 4 && bytes[0] == 0x89.toByte() &&
                    bytes[1] == 'P'.code.toByte() && bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()
                val mime = if (isPng) "image/png" else "image/jpeg"
                val fileName = if (isPng) "reference.png" else "reference.jpg"
                val part = MultipartBody.Part.createFormData(
                    "file",
                    fileName,
                    bytes.toRequestBody(mime.toMediaType())
                )
                val upload = try {
                    gigaChatApi.uploadFile("Bearer $accessToken", part, purpose)
                } catch (e: IOException) {
                    return GenerationOutcome.Error("Не удалось загрузить референс в GigaChat. Проверьте интернет и повторите попытку.")
                }
                if (!upload.isSuccessful) {
                    val failure = ApiFailure(upload.code(), parseDetail(safeErrorBody(upload.errorBody())))
                    return mapFailure(failure, ApiProvider.GIGACHAT)
                }
                val id = upload.body()?.id?.takeIf { it.isNotBlank() }
                    ?: return GenerationOutcome.Error("GigaChat не принял референс. Попробуйте другое изображение.")
                referenceIds += id
            }
        }

        onStage(TaskStage.GENERATING)
        val userPrompt = if (DRAW_VERBS.any { prompt.contains(it, ignoreCase = true) }) {
            prompt
        } else if (hasRefs) {
            "Нарисуй изображение по референсу: $prompt"
        } else {
            "Нарисуй изображение: $prompt"
        }
        val systemPrompt = buildString {
            append(if (hasRefs) GIGACHAT_EDIT_SYSTEM_PROMPT else GIGACHAT_SYSTEM_PROMPT)
            request.style?.trim()?.takeIf { it.isNotEmpty() }?.let { append(" Стиль изображения: $it.") }
        }
        // Вариант v2: один запрос пользователя, референсы в content.files.
        val v2UserContent = buildList {
            referenceIds.forEachIndexed { index, id ->
                add(GigaChatV2Part(text = "Референс ${index + 1}. Сохрани внешность, черты лица и детали с этого изображения."))
                add(GigaChatV2Part(files = listOf(GigaChatV2File(id))))
            }
            add(GigaChatV2Part(text = userPrompt))
        }
        val v2Messages = listOf(
            GigaChatV2Message(role = "system", content = listOf(GigaChatV2Part(text = systemPrompt))),
            GigaChatV2Message(role = "user", content = v2UserContent)
        )
        // Вариант v1: референсы в attachments, по одному изображению на сообщение.
        val v1Messages = buildList {
            add(GigaChatMessage(role = "system", content = systemPrompt))
            referenceIds.forEachIndexed { index, id ->
                add(
                    GigaChatMessage(
                        role = "user",
                        content = "Референс ${index + 1}. Сохрани внешность, черты лица и детали с этого изображения.",
                        attachments = listOf(id)
                    )
                )
            }
            add(GigaChatMessage(role = "user", content = userPrompt))
        }

        var imageId: String? = null
        var lastFailure: ApiFailure? = null
        val excludeIds = referenceIds.toSet()
        val models = gigaChatModelCandidates(accessToken)
        val v2Attempts = ChatAttempts()
        val v1Attempts = ChatAttempts()

        // 1. v2 chat/completions: принудительный вызов встроенной функции image_generate.
        for (model in models) {
            val attempt = try {
                gigaChatApi.chatCompletionsV2(
                    "Bearer $accessToken",
                    GigaChatV2Request(model = model, messages = v2Messages)
                )
            } catch (e: SocketTimeoutException) {
                return GenerationOutcome.Error("GigaChat не ответил вовремя. Попробуйте ещё раз.")
            } catch (e: IOException) {
                return GenerationOutcome.Error("Нет соединения с сервером GigaChat. Проверьте интернет и повторите попытку.")
            }
            if (!attempt.isSuccessful) {
                val detail = parseDetail(safeErrorBody(attempt.errorBody()))
                lastFailure = ApiFailure(attempt.code(), detail)
                if (attempt.code() == 401 || attempt.code() == 403) {
                    return mapFailure(lastFailure, ApiProvider.GIGACHAT)
                }
                v2Attempts.addFailure(model, attempt.code(), detail)
                val modelIssue = attempt.code() == 404 || detail.contains("model", ignoreCase = true)
                if (modelIssue) continue
                break
            }
            val parsed = parseAnswer(attempt.body(), excludeIds)
            if (parsed.imageId != null) {
                imageId = parsed.imageId
                lastFailure = null
                break
            }
            v2Attempts.addAnswer(model, parsed)
        }

        // 2. Запасной вариант v1 chat/completions с function_call=auto.
        if (imageId == null) {
            for (model in models) {
                val attempt = try {
                    gigaChatApi.chatCompletions(
                        "Bearer $accessToken",
                        GigaChatChatRequest(model = model, messages = v1Messages)
                    )
                } catch (e: SocketTimeoutException) {
                    return GenerationOutcome.Error("GigaChat не ответил вовремя. Попробуйте ещё раз.")
                } catch (e: IOException) {
                    return GenerationOutcome.Error("Нет соединения с сервером GigaChat. Проверьте интернет и повторите попытку.")
                }
                if (!attempt.isSuccessful) {
                    val detail = parseDetail(safeErrorBody(attempt.errorBody()))
                    lastFailure = ApiFailure(attempt.code(), detail)
                    if (attempt.code() == 401 || attempt.code() == 403) {
                        return mapFailure(lastFailure, ApiProvider.GIGACHAT)
                    }
                    v1Attempts.addFailure(model, attempt.code(), detail)
                    val modelIssue = attempt.code() == 404 || detail.contains("model", ignoreCase = true)
                    if (modelIssue) continue
                    break
                }
                val parsed = parseAnswer(attempt.body(), excludeIds)
                if (parsed.imageId != null) {
                    imageId = parsed.imageId
                    lastFailure = null
                    break
                }
                v1Attempts.addAnswer(model, parsed)
            }
        }

        val foundImageId = imageId
        if (foundImageId == null) {
            val failure = lastFailure
            if (failure != null && (failure.code == 401 || failure.code == 403)) {
                return mapFailure(failure, ApiProvider.GIGACHAT)
            }
            val parts = ArrayList<String>()
            v2Attempts.summary()?.let { parts += "v2: $it" }
            v1Attempts.summary()?.let { parts += "v1: $it" }
            if (parts.isEmpty()) {
                parts += failure?.let {
                    "Ошибка сервера (${it.code})" + if (it.message.isNotBlank()) ": ${it.message.take(200)}" else ""
                } ?: "Ошибка сервера"
            }
            return GenerationOutcome.Error("GigaChat не вернул изображение. " + parts.joinToString("; ").take(1200))
        }

        onStage(TaskStage.FINISHING)
        val entity = GenerationEntity(
            id = foundImageId,
            mode = request.mode.id,
            prompt = prompt,
            resolution = null,
            beautificator = null,
            censor = null,
            upscale = null,
            creativity = null,
            status = STATUS_NEW,
            reason = null,
            localImagePaths = "[]",
            createdAt = System.currentTimeMillis(),
            completedAt = null
        )
        runCatching { dao.upsert(entity) }

        onStage(TaskStage.DOWNLOADING)
        val fileResponse = try {
            gigaChatApi.fileContent("Bearer $accessToken", foundImageId)
        } catch (e: IOException) {
            runCatching { dao.markFailed(foundImageId, reason = "Не удалось скачать изображение", completedAt = System.currentTimeMillis()) }
            return GenerationOutcome.Error("Не удалось загрузить изображение из GigaChat: ${e.message ?: "сетевая ошибка"}")
        }
        if (!fileResponse.isSuccessful) {
            val failure = ApiFailure(fileResponse.code(), parseDetail(safeErrorBody(fileResponse.errorBody())))
            runCatching { dao.markFailed(foundImageId, reason = failure.message, completedAt = System.currentTimeMillis()) }
            return mapFailure(failure, ApiProvider.GIGACHAT)
        }
        return try {
            val bytes = fileResponse.body()?.use { it.bytes() }
                ?: throw ApiFailure(500, "Пустой ответ сервера")
            val paths = saveImages(foundImageId, bytes, "image/jpeg")
            dao.markDone(foundImageId, gson.toJson(paths), System.currentTimeMillis())
            val saved = dao.getById(foundImageId)
            if (saved != null) {
                GenerationOutcome.Success(saved)
            } else {
                GenerationOutcome.Error("Не удалось сохранить результат локально")
            }
        } catch (f: ApiFailure) {
            runCatching { dao.markFailed(foundImageId, reason = f.message, completedAt = System.currentTimeMillis()) }
            GenerationOutcome.Error(f.message)
        } catch (e: Exception) {
            runCatching { dao.markFailed(foundImageId, reason = e.message, completedAt = System.currentTimeMillis()) }
            GenerationOutcome.Error(e.message ?: "Не удалось сохранить результат")
        }
    }

    /**
     * Берёт id моделей из GET /v1/models. Если список получен, пробуем только модели
     * из него: сначала известные модели для картинок, потом остальные.
     * Для каждой модели пробуем имя без версии, затем точный id с версией (если он есть).
     * Если список не получен, берём статический запасной список.
     */
    private suspend fun gigaChatModelCandidates(token: String): List<String> {
        val rawByBase = LinkedHashMap<String, MutableList<String>>()
        val response = runCatching { gigaChatApi.models("Bearer $token") }.getOrNull()
        if (response != null && response.isSuccessful) {
            val data = response.body()?.get("data")
            if (data != null && data.isJsonArray) {
                data.asJsonArray.forEach { el ->
                    if (!el.isJsonObject) return@forEach
                    val raw = el.asJsonObject.primitiveText("id")?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
                    val base = raw.substringBefore(":").trim()
                    if (base.isBlank()) return@forEach
                    val lower = base.lowercase(Locale.ROOT)
                    val notChat = listOf("embed", "image", "audio", "3d", "speech", "tts", "stt")
                        .any { lower.contains(it) }
                    if (!notChat) rawByBase.getOrPut(base) { ArrayList() }.add(raw)
                }
            }
        }
        if (rawByBase.isEmpty()) return GIGACHAT_MODELS

        val orderedBases = ArrayList<String>()
        GIGACHAT_MODELS.forEach { if (it in rawByBase && it !in orderedBases) orderedBases += it }
        rawByBase.keys.forEach { if (it !in orderedBases) orderedBases += it }

        val candidates = ArrayList<String>()
        orderedBases.forEach { base ->
            if (base !in candidates) candidates += base
            rawByBase[base].orEmpty().forEach { raw ->
                if (raw != base && raw !in candidates) candidates += raw
            }
        }
        return candidates
    }

    private data class ParsedAnswer(
        val imageId: String?,
        val text: String,
        val finishReason: String?,
        val toolInfo: String? = null
    ) {
        fun diagnostic(): String {
            val parts = ArrayList<String>()
            if (!finishReason.isNullOrBlank()) parts += "finish_reason=$finishReason"
            if (!toolInfo.isNullOrBlank()) parts += "инструмент: $toolInfo"
            if (text.isNotBlank()) parts += "ответ модели: ${text.take(140)}" else parts += "текст ответа пустой"
            return parts.joinToString("; ")
        }
    }

    /** Собирает итог попыток по моделям для одного пути (v2 или v1). */
    private class ChatAttempts {
        private val notes = ArrayList<String>()
        private val notFound = ArrayList<String>()
        private var otherErrors = 0
        private var shownOtherErrors = 0

        fun addFailure(model: String, code: Int, detail: String) {
            if (code == 404 && detail.contains("model", ignoreCase = true)) {
                if (model !in notFound) notFound += model
            } else {
                otherErrors++
                if (notes.size < MAX_NOTES_PER_PATH) {
                    shownOtherErrors++
                    notes += "$model: ${code} " + detail.take(100).trim()
                }
            }
        }

        fun addAnswer(model: String, parsed: ParsedAnswer) {
            if (notes.size < MAX_NOTES_PER_PATH) notes += "$model: ${parsed.diagnostic()}"
        }

        fun summary(): String? {
            val parts = ArrayList<String>(notes)
            if (notFound.isNotEmpty()) parts += "не найдены (404): " + notFound.joinToString(", ")
            if (otherErrors > shownOtherErrors) parts += "ещё ошибок: ${otherErrors - shownOtherErrors}"
            return parts.takeIf { it.isNotEmpty() }?.joinToString("; ")
        }

        companion object {
            private const val MAX_NOTES_PER_PATH = 4
        }
    }

    /**
     * Разбирает ответ v1 и v2. Картинка может быть в двух видах:
     * - v1: choices[].message.content со строкой и тегом <img src="file_id"/>;
     * - v2: messages[].content[] с частями files[] (target=image, mime начинается с image/).
     */
    private fun parseAnswer(root: JsonObject?, excludedIds: Set<String>): ParsedAnswer {
        if (root == null) return ParsedAnswer(null, "", null)
        val texts = ArrayList<String>()
        val candidates = ArrayList<String>()
        var finishReason: String? = root.primitiveText("finish_reason")
        var toolInfo: String? = null

        fun handleMessage(msg: JsonObject) {
            msg.primitiveText("finish_reason")?.takeIf { it.isNotBlank() }?.let { finishReason = it }
            val content = msg.get("content") ?: return
            if (content.isJsonPrimitive) {
                val s = content.asString
                val img = IMG_SRC_REGEX.find(s)?.groupValues?.getOrNull(1)
                if (!img.isNullOrBlank() && img !in excludedIds) candidates += img
                val cleaned = IMG_TAG_REGEX.replace(s, " ").trim()
                if (cleaned.isNotBlank()) texts += cleaned
            } else if (content.isJsonArray) {
                content.asJsonArray.forEach { el ->
                    if (el.isJsonPrimitive) {
                        texts += el.asString
                        return@forEach
                    }
                    if (!el.isJsonObject) return@forEach
                    val part = el.asJsonObject
                    part.primitiveText("text")?.takeIf { it.isNotBlank() }?.let { texts += it }
                    part.get("tool_execution")?.takeIf { it.isJsonObject }?.asJsonObject?.let { tool ->
                        val name = tool.primitiveText("name")
                        val status = tool.primitiveText("status")
                        val censored = tool.get("censored")?.takeIf { it.isJsonPrimitive }?.asString
                        toolInfo = listOfNotNull(
                            name?.takeIf { it.isNotBlank() },
                            status?.takeIf { it.isNotBlank() },
                            censored?.takeIf { it == "true" }?.let { "censored=$it" }
                        ).joinToString(" · ").takeIf { it.isNotBlank() }
                    }
                    val files = part.get("files") ?: return@forEach
                    if (!files.isJsonArray) return@forEach
                    files.asJsonArray.forEach { f ->
                        if (!f.isJsonObject) return@forEach
                        val fo = f.asJsonObject
                        val id = fo.primitiveText("id")?.takeIf { it.isNotBlank() } ?: return@forEach
                        if (id in excludedIds) return@forEach
                        val target = fo.primitiveText("target")
                        val mime = fo.primitiveText("mime")
                        val isImage = (target == null || target.equals("image", ignoreCase = true)) &&
                            (mime == null || mime.startsWith("image/", ignoreCase = true))
                        if (isImage) candidates += id
                    }
                }
            }
        }

        root.get("messages")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val msg = el.asJsonObject
            val role = msg.primitiveText("role")
            if (role == null || role == "assistant") handleMessage(msg)
        }
        root.get("choices")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val choice = el.asJsonObject
            choice.primitiveText("finish_reason")?.takeIf { it.isNotBlank() }?.let { finishReason = it }
            choice.get("message")?.takeIf { it.isJsonObject }?.asJsonObject?.let { handleMessage(it) }
        }
        val text = texts.joinToString(" ").replace(Regex("\\s+"), " ").trim()
        return ParsedAnswer(candidates.firstOrNull(), text, finishReason, toolInfo)
    }

    private suspend fun createTask(request: GenerationRequest): String {
        val response: Response<CreateTaskResponse> = when (request.mode) {
            Mode.SIMPLE, Mode.ADVANCED -> api.createT2iTask(
                MODEL_T2I,
                T2iTaskRequest(
                    censor = request.censor,
                    params = T2iParams(
                        query = request.prompt.trim(),
                        resolution = request.resolution ?: FIXED_RESOLUTION,
                        beautificator = request.beautificator
                    )
                )
            )

            Mode.EDIT -> api.createI2iTask(
                MODEL_I2I,
                I2iTaskRequest(
                    censor = request.censor,
                    params = I2iParams(
                        query = request.prompt.trim(),
                        image = request.imagesBase64,
                        beautificator = request.beautificator
                    )
                )
            )

            Mode.UPSCALE -> createUpscaleTask(request)
        }

        if (!response.isSuccessful) {
            throw ApiFailure(response.code(), parseDetail(safeErrorBody(response.errorBody())))
        }
        return response.body()?.taskId?.takeIf { it.isNotBlank() }
            ?: throw ApiFailure(response.code(), "Сервер не вернул task_id")
    }

    private suspend fun createUpscaleTask(request: GenerationRequest): Response<CreateTaskResponse> {
        val image = request.imagesBase64.firstOrNull()
            ?: throw ApiFailure(400, "Не передано изображение для upscale")
        val body = SuperresTaskRequest(
            censor = request.censor,
            params = SuperresParams(
                image = image,
                upscale = request.upscale ?: 2,
                creativity = request.creativity
            )
        )
        val primary = api.createSuperresTask(MODEL_SUPERRES, body)
        // В актуальной документации маршрут также называется kandinsky-image-sr-2.
        // Если основной маршрут не найден на хосте или не принимает creativity (422),
        // пробуем альтернативный.
        val detail = if (primary.isSuccessful) "" else parseDetail(safeErrorBody(primary.errorBody()))
        val rejectedBody = primary.code() == 422 && listOf("extra", "creativity", "additional", "unexpected", "one_step_t")
            .any { detail.contains(it, ignoreCase = true) }
        return if (primary.code() == 404 || primary.code() == 405 || rejectedBody) {
            api.createSuperresTask(MODEL_SUPERRES_ALT, body)
        } else {
            primary
        }
    }

    private suspend fun downloadResult(taskId: String, onStage: (TaskStage) -> Unit): GenerationOutcome {
        onStage(TaskStage.DOWNLOADING)
        return try {
            val response = api.taskResult(taskId)
            if (!response.isSuccessful) {
                return mapFailure(ApiFailure(response.code(), parseDetail(safeErrorBody(response.errorBody()))))
            }
            val body = response.body() ?: throw ApiFailure(500, "Пустой ответ сервера")
            val bytes = body.use { it.bytes() }
            val contentType = response.headers()["Content-Type"].orEmpty()
            val paths = saveImages(taskId, bytes, contentType)
            dao.markDone(taskId, gson.toJson(paths), System.currentTimeMillis())
            val entity = dao.getById(taskId)
            if (entity != null) {
                GenerationOutcome.Success(entity)
            } else {
                GenerationOutcome.Error("Не удалось сохранить результат локально")
            }
        } catch (f: ApiFailure) {
            mapFailure(f)
        } catch (e: IOException) {
            GenerationOutcome.Error("Не удалось загрузить результат: ${e.message ?: "сетевая ошибка"}")
        } catch (e: Exception) {
            GenerationOutcome.Error(e.message ?: "Не удалось сохранить результат")
        }
    }

    /**
     * Сохраняет файлы в filesDir/generations/{task_id}/.
     * Поддержаны оба формата ответа: JSON {"images": ["<base64>", ...]} и бинарный файл.
     * Расширение определяется по сигнатуре байтов, а не по Content-Type.
     */
    private fun saveImages(taskId: String, bytes: ByteArray, contentType: String): List<String> {
        val dir = File(baseDir, taskId).apply { mkdirs() }
        val saved = mutableListOf<String>()
        val firstNonSpace = bytes.firstOrNull { !it.toInt().toChar().isWhitespace() }
        val looksJson = contentType.contains("json", ignoreCase = true) || firstNonSpace == '{'.code.toByte()

        if (looksJson) {
            val text = String(bytes, Charsets.UTF_8)
            val parsed = runCatching { gson.fromJson(text, ResultResponse::class.java) }.getOrNull()
            val images = parsed?.images
            if (images.isNullOrEmpty()) throw ApiFailure(500, "В ответе сервера нет изображений")
            images.forEachIndexed { index, encoded ->
                val payload = encoded.substringAfter("base64,", encoded)
                val data = try {
                    Base64.decode(payload, Base64.DEFAULT)
                } catch (e: IllegalArgumentException) {
                    throw ApiFailure(500, "Некорректные данные изображения в ответе")
                }
                val file = File(dir, "image_$index.${extensionFor(data)}")
                file.writeBytes(data)
                saved += file.absolutePath
            }
        } else {
            if (bytes.isEmpty()) throw ApiFailure(500, "Сервер вернул пустой файл")
            val file = File(dir, "image_0.${extensionFor(bytes)}")
            file.writeBytes(bytes)
            saved += file.absolutePath
        }
        return saved
    }

    private fun extensionFor(data: ByteArray): String = when {
        data.size >= 3 && data[0] == 0xFF.toByte() && data[1] == 0xD8.toByte() && data[2] == 0xFF.toByte() -> "jpg"
        data.size >= 4 && data[0] == 0x89.toByte() && data[1] == 0x50.toByte() && data[2] == 0x4E.toByte() && data[3] == 0x47.toByte() -> "png"
        data.size >= 12 && data[8] == 0x57.toByte() && data[9] == 0x45.toByte() && data[10] == 0x42.toByte() && data[11] == 0x50.toByte() -> "webp"
        else -> "png"
    }

    private suspend fun timeoutOutcome(taskId: String): GenerationOutcome {
        runCatching { dao.markProcessing(taskId) }
        return GenerationOutcome.Timeout(taskId)
    }

    private suspend fun mapFailure(
        failure: ApiFailure,
        provider: ApiProvider = ApiProvider.KANDINSKY
    ): GenerationOutcome = when (failure.code) {
        401 -> GenerationOutcome.AuthError(
            buildString {
                if (provider == ApiProvider.GIGACHAT) {
                    append("GigaChat не принял токен (401). Проверьте ключ авторизации или токен доступа GigaChat. Получите токен по инструкции.")
                } else {
                    append("Токен не принят API (401). Нужен токен Kandinsky API, а не GigaChat. Получите токен по инструкции.")
                }
                if (failure.message.isNotBlank()) append(" Ответ сервера: ").append(failure.message)
            }
        )
        403 -> GenerationOutcome.Forbidden(
            buildString {
                append(
                    if (provider == ApiProvider.GIGACHAT) {
                        "GigaChat отказал в доступе (403). Проверьте права токена и лимиты."
                    } else {
                        "Недостаточно прав или исчерпана квота (403)."
                    }
                )
                if (failure.message.isNotBlank()) append(" ").append(failure.message)
            }
        )
        else -> GenerationOutcome.Error(
            failure.message.ifBlank { "Ошибка сервера (${failure.code})" }
        )
    }

    private fun report(onStage: (TaskStage) -> Unit, current: TaskStage?, next: TaskStage): TaskStage {
        if (current != next) onStage(next)
        return next
    }

    private fun safeErrorBody(body: ResponseBody?): String? = runCatching { body?.string() }.getOrNull()

    /** Достаёт текст ошибки из {"detail": "..."} или {"detail": {"code": ..., "message": ...}}. */
    private fun parseDetail(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return runCatching {
            val root = JsonParser.parseString(raw)
            when {
                root.isJsonObject -> {
                    val obj = root.asJsonObject
                    val detail = obj.get("detail")
                    val fromDetail = when {
                        detail == null || detail.isJsonNull -> ""
                        detail.isJsonPrimitive -> detail.asString
                        detail.isJsonObject -> {
                            val d = detail.asJsonObject
                            listOfNotNull(
                                d.primitiveText("message"),
                                d.primitiveText("code"),
                                d.primitiveText("description")
                            ).joinToString(" · ")
                        }
                        else -> detail.toString()
                    }
                    fromDetail.ifBlank {
                        listOfNotNull(
                            obj.primitiveText("reason"),
                            obj.primitiveText("error"),
                            obj.primitiveText("message")
                        ).joinToString(" · ")
                    }
                }
                root.isJsonPrimitive -> root.asString
                else -> raw.take(300)
            }
        }.getOrElse { raw.take(300) }
    }

    private fun JsonObject.primitiveText(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString


    private fun extractBalance(json: JsonObject): Int? {
        val keys = listOf("balance", "tokens", "token_balance", "tokenBalance", "credits", "remaining", "amount", "value", "total")
        for (key in keys) {
            val element = json.get(key) ?: continue
            if (element.isJsonPrimitive) {
                val primitive = element.asJsonPrimitive
                when {
                    primitive.isNumber -> return primitive.asInt
                    primitive.isString -> primitive.asString.toIntOrNull()?.let { return it }
                }
            }
            if (element.isJsonObject) {
                extractBalance(element.asJsonObject)?.let { return it }
            }
        }
        for (nested in listOf("data", "result", "account")) {
            val element = json.get(nested) ?: continue
            if (element.isJsonObject) {
                extractBalance(element.asJsonObject)?.let { return it }
            }
        }
        return null
    }

    companion object {
        const val FIXED_RESOLUTION = "1024x1024"
        const val MODEL_T2I = "k6-image-t2i"
        const val MODEL_I2I = "k6-i2i"
        const val MODEL_SUPERRES = "k6_superres"
        const val MODEL_SUPERRES_ALT = "kandinsky-image-sr-2"

        const val STATUS_NEW = "new"
        const val STATUS_PROCESSING = "processing"
        const val STATUS_DONE = "done"
        const val STATUS_FAIL = "fail"

        const val POLL_INTERVAL_MS = 2500L
        const val POLL_TIMEOUT_MS = 120_000L
        private const val GENERATIONS_DIR = "generations"

        // Сначала модели с анализом изображений (для референсов), затем запасные.
        private val GIGACHAT_MODELS = listOf("GigaChat-3-Ultra", "GigaChat-2-Max", "GigaChat-2-Pro", "GigaChat-2", "GigaChat")
        private const val MAX_GIGACHAT_REFS = 3
        private const val GIGACHAT_SYSTEM_PROMPT =
            "Ты — художник-иллюстратор. Когда пользователь описывает изображение, нарисуй его " +
                "с помощью встроенной функции text2image. Не задавай уточняющих вопросов и не пересказывай задание."
        private const val GIGACHAT_EDIT_SYSTEM_PROMPT =
            "Ты — художник-иллюстратор и фотограф. Когда пользователь присылает референсы и описание, " +
                "нарисуй новое изображение с помощью встроенной функции text2image и сохрани внешность, " +
                "черты лица и детали с референсов. Не задавай уточняющих вопросов и не пересказывай задание."
        private val DRAW_VERBS = listOf(
            "нарису", "сгенерируй", "создай изображение", "изобрази", "draw", "generate"
        )
        private val IMG_SRC_REGEX = Regex("""<img[^>]*\bsrc\s*=\s*["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
        private val IMG_TAG_REGEX = Regex("""<img[^>]*>""", RegexOption.IGNORE_CASE)
    }
}
