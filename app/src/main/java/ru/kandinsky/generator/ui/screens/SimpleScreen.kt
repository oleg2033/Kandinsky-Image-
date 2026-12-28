package ru.kandinsky.generator.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.kandinsky.generator.data.repository.GenerationRepository
import ru.kandinsky.generator.domain.ApiProvider
import ru.kandinsky.generator.domain.GenerationRequest
import ru.kandinsky.generator.domain.Mode
import ru.kandinsky.generator.ui.MainViewModel
import ru.kandinsky.generator.ui.components.CreditsFooter
import ru.kandinsky.generator.ui.components.GenerationResultSection
import ru.kandinsky.generator.ui.components.InfoNote
import ru.kandinsky.generator.ui.components.PromptField

/** Вкладка «Простой»: k6-image-t2i, разрешение фиксировано 1024x1024. */
@Composable
fun SimpleScreen(
    state: MainViewModel.UiState,
    viewModel: MainViewModel,
    onShare: (List<String>) -> Unit,
    onOpenInstruction: (() -> Unit)? = null
) {
    var prompt by rememberSaveable { mutableStateOf("") }
    val isRunning = state.running && state.activeMode == Mode.SIMPLE

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PromptField(
            value = prompt,
            onValueChange = { prompt = it },
            enabled = !state.running
        )

        InfoNote(
            if (state.provider == ApiProvider.GIGACHAT) {
                "GigaChat API: изображение создаётся по промпту встроенной функцией text2image. " +
                    "Разрешение не задаётся."
            } else {
                "Простой режим: разрешение фиксировано 1024x1024, список параметров скрыт. " +
                    "negative prompt и weight официальным API не поддерживаются."
            }
        )

        GenerationResultSection(
            state = state,
            mode = Mode.SIMPLE,
            onRetry = viewModel::resumePolling,
            onDismissError = viewModel::clearError,
            onShare = onShare,
            onOpenInstruction = onOpenInstruction
        )

        Button(
            onClick = {
                viewModel.generate(
                    GenerationRequest(
                        mode = Mode.SIMPLE,
                        prompt = prompt.trim(),
                        resolution = GenerationRepository.FIXED_RESOLUTION,
                        censor = true
                    )
                )
            },
            enabled = prompt.isNotBlank() && !state.running,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text(if (isRunning) "Генерация…" else "Сгенерировать")
        }

        CreditsFooter(state)
    }
}
