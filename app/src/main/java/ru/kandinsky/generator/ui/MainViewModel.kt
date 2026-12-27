package ru.kandinsky.generator.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.kandinsky.generator.KandinskyApp
import ru.kandinsky.generator.data.local.GenerationEntity
import ru.kandinsky.generator.data.local.imagePathList
import ru.kandinsky.generator.domain.CreditsResult
import ru.kandinsky.generator.domain.GenerationOutcome
import ru.kandinsky.generator.domain.GenerationRequest
import ru.kandinsky.generator.domain.Mode
import ru.kandinsky.generator.domain.TaskStage
import ru.kandinsky.generator.util.ImageEncoder

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as KandinskyApp
    private val repository = app.repository
    private val tokenStore = app.tokenStore
    private val gson = GsonBuilder().create()

    data class UiState(
        val token: String? = null,
        val running: Boolean = false,
        val stage: TaskStage? = null,
        val activeMode: Mode? = null,
        val resultPaths: List<String> = emptyList(),
        val resultMode: Mode? = null,
        val resultId: String? = null,
        val error: String? = null,
        val errorNeedsAuth: Boolean = false,
        val retryTaskId: String? = null,
        val retryMode: Mode? = null,
        val credits: Int? = null,
        val creditsSupported: Boolean = true,
        val creditsMessage: String? = null,
        val checkingHealth: Boolean = false,
        val healthMessage: String? = null,
        val healthOk: Boolean? = null
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    val history: StateFlow<List<GenerationEntity>> = repository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var generationJob: Job? = null
    private var pendingMode: Mode? = null

    init {
        viewModelScope.launch {
            tokenStore.token.collect { token ->
                _state.update { it.copy(token = token) }
            }
        }
        viewModelScope.launch {
            val saved = tokenStore.token.first()
            if (!saved.isNullOrBlank()) refreshCredits()
        }
    }

    fun saveToken(rawToken: String) {
        tokenStore.save(rawToken)
        _state.update { it.copy(healthMessage = null, healthOk = null) }
        viewModelScope.launch { refreshCredits() }
    }

    fun clearToken() {
        tokenStore.clear()
        _state.update {
            it.copy(credits = null, creditsSupported = true, creditsMessage = null, healthMessage = null, healthOk = null)
        }
    }

    /** Проверка токена авторизованным запросом к API (GET /tasks/0). */
    fun checkHealth() {
        if (_state.value.checkingHealth) return
        if (tokenStore.token.value.isNullOrBlank()) {
            _state.update { it.copy(healthOk = false, healthMessage = "Сначала сохраните токен.") }
            return
        }
        _state.update { it.copy(checkingHealth = true, healthMessage = null, healthOk = null) }
        viewModelScope.launch {
            val result = repository.checkHealth()
            _state.update { current ->
                result.fold(
                    onSuccess = {
                        current.copy(checkingHealth = false, healthOk = true, healthMessage = "Токен принят API Kandinsky.")
                    },
                    onFailure = { error ->
                        val code = (error as? ru.kandinsky.generator.data.repository.ApiFailure)?.code
                        val detail = error.message.orEmpty()
                        current.copy(
                            checkingHealth = false,
                            healthOk = false,
                            healthMessage = when (code) {
                                401 -> "API Kandinsky отклонил токен (401). Токен GigaChat не подходит: нужен отдельный токен Kandinsky API." + if (detail.isNotBlank()) " Ответ сервера: $detail" else ""
                                403 -> "Токен принят, но нет прав на API (403)." + if (detail.isNotBlank()) " $detail" else ""
                                null -> "Нет соединения с API: $detail"
                                else -> "Ошибка проверки (HTTP $code): $detail"
                            }
                        )
                    }
                )
            }
        }
    }

    /**
     * Запуск генерации. Изображения (если есть) кодируются в Base64 в фоне.
     */
    fun generate(request: GenerationRequest, sourceUris: List<Uri> = emptyList()) {
        if (_state.value.running) return
        if (tokenStore.token.value.isNullOrBlank()) {
            _state.update {
                it.copy(
                    error = "Токен не задан. Получите токен по инструкции и сохраните его в настройках.",
                    errorNeedsAuth = true
                )
            }
            return
        }
        _state.update {
            it.copy(
                running = true,
                stage = TaskStage.SENDING,
                activeMode = request.mode,
                resultPaths = emptyList(),
                resultMode = null,
                resultId = null,
                error = null,
                errorNeedsAuth = false,
                retryTaskId = null,
                retryMode = null
            )
        }

        generationJob = viewModelScope.launch {
            val encoded = withContext(Dispatchers.IO) {
                sourceUris.map { uri -> ImageEncoder.encode(app, uri, ImageEncoder.MAX_SIDE) }
            }
            val failed = encoded.firstOrNull { it.isFailure }
            if (failed != null) {
                _state.update {
                    it.copy(
                        running = false,
                        stage = null,
                        error = failed.exceptionOrNull()?.message ?: "Не удалось подготовить изображение"
                    )
                }
                return@launch
            }
            val fullRequest = request.copy(imagesBase64 = encoded.map { it.getOrThrow() })
            pendingMode = fullRequest.mode
            val outcome = repository.submit(fullRequest) { stage ->
                _state.update { it.copy(stage = stage) }
            }
            handleOutcome(outcome)
        }
    }

    /** Повторный запрос статуса задачи после таймаута опроса. */
    fun resumePolling() {
        val taskId = _state.value.retryTaskId ?: return
        if (_state.value.running) return
        val mode = _state.value.retryMode ?: pendingMode
        _state.update {
            it.copy(
                running = true,
                stage = TaskStage.QUEUED,
                activeMode = mode,
                error = null,
                retryTaskId = null
            )
        }
        generationJob = viewModelScope.launch {
            val outcome = repository.waitForResult(taskId) { stage ->
                _state.update { it.copy(stage = stage) }
            }
            handleOutcome(outcome)
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun consumeAuthError() {
        _state.update { it.copy(errorNeedsAuth = false) }
    }

    fun deleteGeneration(entity: GenerationEntity) {
        viewModelScope.launch {
            repository.delete(entity)
            _state.update { current ->
                if (current.resultId == entity.id) {
                    current.copy(resultPaths = emptyList(), resultId = null, resultMode = null)
                } else {
                    current
                }
            }
        }
    }

    private suspend fun handleOutcome(outcome: GenerationOutcome) {
        when (outcome) {
            is GenerationOutcome.Success -> {
                _state.update {
                    it.copy(
                        running = false,
                        stage = null,
                        resultPaths = outcome.entity.imagePathList(gson),
                        resultMode = Mode.fromId(outcome.entity.mode),
                        resultId = outcome.entity.id,
                        error = null,
                        errorNeedsAuth = false,
                        retryTaskId = null
                    )
                }
                refreshCredits()
            }

            is GenerationOutcome.Failed -> {
                _state.update {
                    it.copy(
                        running = false,
                        stage = null,
                        error = "Генерация не удалась: ${outcome.reason}",
                        errorNeedsAuth = false
                    )
                }
                refreshCredits()
            }

            is GenerationOutcome.Timeout -> {
                _state.update {
                    it.copy(
                        running = false,
                        stage = null,
                        retryTaskId = outcome.taskId,
                        retryMode = it.activeMode ?: pendingMode,
                        error = "Истекло время ожидания (120 с). Задача может всё ещё выполняться на сервере."
                    )
                }
            }

            is GenerationOutcome.AuthError -> {
                _state.update {
                    it.copy(running = false, stage = null, error = outcome.message, errorNeedsAuth = true)
                }
            }

            is GenerationOutcome.Forbidden -> {
                _state.update {
                    it.copy(running = false, stage = null, error = outcome.message, errorNeedsAuth = false)
                }
                refreshCredits()
            }

            is GenerationOutcome.Error -> {
                _state.update {
                    it.copy(running = false, stage = null, error = outcome.message, errorNeedsAuth = false)
                }
            }
        }
    }

    private suspend fun refreshCredits() {
        if (tokenStore.token.value.isNullOrBlank()) {
            _state.update { it.copy(credits = null, creditsSupported = true, creditsMessage = null) }
            return
        }
        when (val result = repository.fetchCredits()) {
            is CreditsResult.Available -> _state.update {
                it.copy(credits = result.balance, creditsSupported = true, creditsMessage = null)
            }

            is CreditsResult.Unsupported -> _state.update {
                it.copy(
                    credits = null,
                    creditsSupported = false,
                    creditsMessage = "Текущий аккаунт не поддерживает отображение остатка"
                )
            }

            is CreditsResult.Error -> _state.update {
                // Тихо сохраняем прежнее значение: сетевые сбои не должны ломать экран.
                it.copy()
            }
        }
    }
}
