package ru.kandinsky.generator.domain

import ru.kandinsky.generator.data.local.GenerationEntity

/** Сервис, через который приложение создаёт изображения. */
enum class ApiProvider(val id: String, val title: String) {
    GIGACHAT("gigachat", "GigaChat API"),
    KANDINSKY("kandinsky", "Kandinsky API");

    companion object {
        fun fromId(id: String?): ApiProvider = entries.firstOrNull { it.id == id } ?: GIGACHAT
    }
}

/** Режимы работы приложения (4 вкладки генерации). */
enum class Mode(val id: String, val title: String) {
    SIMPLE("simple", "Простой"),
    ADVANCED("advanced", "Расширенный"),
    EDIT("edit", "Редактирование"),
    UPSCALE("upscale", "Upscale");

    companion object {
        fun fromId(id: String?): Mode? = entries.firstOrNull { it.id == id }
    }
}

/** Этапы выполнения задачи, которые показываются пользователю. */
enum class TaskStage(val title: String) {
    SENDING("Отправка"),
    QUEUED("В очереди"),
    GENERATING("Генерация"),
    FINISHING("Завершение"),
    DOWNLOADING("Загрузка")
}

/**
 * Варианты разрешения для k6-image-t2i.
 * Произвольные значения API не принимает — только этот список.
 */
enum class ResolutionOption(val value: String, val label: String, val group: String, val hint: String? = null) {
    SQUARE_1024("1024x1024", "1024x1024", "Квадрат"),
    SQUARE_768("768x768", "768x768", "Квадрат"),
    PORTRAIT("768x1280", "768x1280", "Портрет"),
    LANDSCAPE("1280x768", "1280x768", "Ландшафт"),
    AUTO("auto", "Авто", "Авто", "Разрешение определяется автоматически по промпту");

    companion object {
        val DEFAULT: ResolutionOption = SQUARE_1024
        val grouped: List<Pair<String, List<ResolutionOption>>> =
            listOf("Квадрат", "Портрет", "Ландшафт", "Авто").map { group ->
                group to entries.filter { it.group == group }
            }
    }
}

enum class Beautificator(val value: String, val label: String) {
    ENABLED("enabled", "Включён"),
    DISABLED("disabled", "Выключен");

    companion object {
        val DEFAULT: Beautificator = ENABLED
        fun fromValue(value: String?): Beautificator = entries.firstOrNull { it.value == value } ?: DEFAULT
    }
}

/** Параметры одного запроса генерации. */
data class GenerationRequest(
    val mode: Mode,
    val prompt: String = "",
    val resolution: String? = null,
    val beautificator: String? = null,
    val censor: Boolean = true,
    val upscale: Int? = null,
    val creativity: Int? = null,
    val imagesBase64: List<String> = emptyList(),
    /** Стиль изображения для GigaChat API (уходит в системный промпт). */
    val style: String? = null,
    /** Передавать resolution в k6-i2i (поддержка уточняется на реальном запросе). */
    val passResolutionOnEdit: Boolean = false
)

sealed interface GenerationOutcome {
    data class Success(val entity: GenerationEntity) : GenerationOutcome
    data class Failed(val reason: String, val taskId: String) : GenerationOutcome
    data class Timeout(val taskId: String) : GenerationOutcome
    data class AuthError(val message: String) : GenerationOutcome
    data class Forbidden(val message: String) : GenerationOutcome
    data class Error(val message: String) : GenerationOutcome
}

sealed interface CreditsResult {
    data class Available(val balance: Int) : CreditsResult
    /** 403 (или маршрут отсутствует): аккаунт не поддерживает отображение остатка. */
    data object Unsupported : CreditsResult
    data class Error(val message: String) : CreditsResult
}
