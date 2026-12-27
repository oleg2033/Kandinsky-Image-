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
import ru.kandinsky.generator.domain.ApiProvider
import ru.kandinsky.generator.domain.Beautificator
import ru.kandinsky.generator.domain.GenerationRequest
import ru.kandinsky.generator.domain.Mode
import ru.kandinsky.generator.domain.ResolutionOption
import ru.kandinsky.generator.ui.MainViewModel
import ru.kandinsky.generator.ui.components.BeautificatorDropdown
import ru.kandinsky.generator.ui.components.CensorSwitch
import ru.kandinsky.generator.ui.components.CollapsibleParamsPanel
import ru.kandinsky.generator.ui.components.CreditsFooter
import ru.kandinsky.generator.ui.components.GenerationResultSection
import ru.kandinsky.generator.ui.components.InfoNote
import ru.kandinsky.generator.ui.components.PromptField
import ru.kandinsky.generator.ui.components.ResolutionDropdown

/** Вкладка «Расширенный»: k6-image-t2i с выбором разрешения, beautificator и censor. */
@Composable
fun AdvancedScreen(
    state: MainViewModel.UiState,
    viewModel: MainViewModel,
    onShare: (List<String>) -> Unit,
    onOpenInstruction: (() -> Unit)? = null
) {
    var prompt by rememberSaveable { mutableStateOf("") }
    var resolution by rememberSaveable { mutableStateOf(ResolutionOption.DEFAULT) }
    var beautificator by rememberSaveable { mutableStateOf(Beautificator.DEFAULT) }
    var censor by rememberSaveable { mutableStateOf(true) }
    var paramsExpanded by rememberSaveable { mutableStateOf(true) }
    val isRunning = state.running && state.activeMode == Mode.ADVANCED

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

        if (state.provider == ApiProvider.KANDINSKY) {
            CollapsibleParamsPanel(
                title = "Параметры",
                expanded = paramsExpanded,
                onToggle = { paramsExpanded = !paramsExpanded }
            ) {
                ResolutionDropdown(
                    selected = resolution,
                    onSelect = { resolution = it }
                )
                BeautificatorDropdown(
                    selected = beautificator,
                    onSelect = { beautificator = it }
                )
                CensorSwitch(
                    checked = censor,
                    onCheckedChange = { censor = it }
                )
            }
        }

        InfoNote(
            if (state.provider == ApiProvider.GIGACHAT) {
                "GigaChat API: изображение создаётся по промпту встроенной функцией text2image. " +
                    "Разрешение, beautificator и censor не передаются."
            } else {
                "negative prompt и weight не поддерживаются официальным API — эти поля не отправляются. " +
                    "Доступны только разрешения из списка."
            }
        )

        GenerationResultSection(
            state = state,
            mode = Mode.ADVANCED,
            onRetry = viewModel::resumePolling,
            onDismissError = viewModel::clearError,
            onShare = onShare,
            onOpenInstruction = onOpenInstruction
        )

        Button(
            onClick = {
                viewModel.generate(
                    GenerationRequest(
                        mode = Mode.ADVANCED,
                        prompt = prompt.trim(),
                        resolution = resolution.value,
                        beautificator = beautificator.value,
                        censor = censor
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
