package ru.kandinsky.generator.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import ru.kandinsky.generator.ui.components.ImageAttachments
import ru.kandinsky.generator.ui.components.InfoNote
import ru.kandinsky.generator.ui.components.PromptField
import ru.kandinsky.generator.ui.components.ResolutionDropdown

/**
 * Вкладка «Расширенный».
 * Kandinsky API: k6-image-t2i с разрешением, beautificator и censor.
 * GigaChat API: промпт, до 3 референсов и стиль (дописывается в системный промпт).
 */
@Composable
fun AdvancedScreen(
    state: MainViewModel.UiState,
    viewModel: MainViewModel,
    onShare: (List<String>) -> Unit,
    onOpenInstruction: (() -> Unit)? = null
) {
    var prompt by rememberSaveable { mutableStateOf("") }
    var style by rememberSaveable { mutableStateOf("") }
    var resolution by rememberSaveable { mutableStateOf(ResolutionOption.DEFAULT) }
    var beautificator by rememberSaveable { mutableStateOf(Beautificator.DEFAULT) }
    var censor by rememberSaveable { mutableStateOf(true) }
    var paramsExpanded by rememberSaveable { mutableStateOf(true) }
    val attached = remember { mutableStateListOf<Uri>() }
    val isRunning = state.running && state.activeMode == Mode.ADVANCED
    val isGigaChat = state.provider == ApiProvider.GIGACHAT

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(3)
    ) { picked ->
        picked.forEach { uri ->
            if (attached.size < 3 && uri !in attached) attached.add(uri)
        }
    }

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

        if (isGigaChat) {
            ImageAttachments(
                uris = attached,
                maxCount = 3,
                enabled = !state.running,
                onAdd = {
                    picker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemove = { attached.remove(it) },
                addLabel = "Референс"
            )
            OutlinedTextField(
                value = style,
                onValueChange = { style = it },
                enabled = !state.running,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Стиль (необязательно)") },
                placeholder = { Text("Например: акварель, кинематографичный свет") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp)
            )
        } else {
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
            if (isGigaChat) {
                "GigaChat API: изображение создаёт встроенная функция text2image. Можно приложить до 3 " +
                    "референсов (например, фото человека) и описать стиль. Точное сохранение лица зависит от GigaChat. " +
                    "Разрешение, beautificator и censor API не принимает."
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
                    request = GenerationRequest(
                        mode = Mode.ADVANCED,
                        prompt = prompt.trim(),
                        resolution = resolution.value,
                        beautificator = beautificator.value,
                        censor = censor,
                        style = style.trim().takeIf { it.isNotEmpty() }
                    ),
                    sourceUris = if (isGigaChat) attached.toList() else emptyList()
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
