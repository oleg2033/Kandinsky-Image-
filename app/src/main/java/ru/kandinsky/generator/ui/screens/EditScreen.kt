package ru.kandinsky.generator.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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

/** Вкладка «Редактирование»: k6-i2i, 1–3 референсных изображения (Base64). */
@Composable
fun EditScreen(
    state: MainViewModel.UiState,
    viewModel: MainViewModel,
    onShare: (List<String>) -> Unit
) {
    var prompt by rememberSaveable { mutableStateOf("") }
    var resolution by rememberSaveable { mutableStateOf(ResolutionOption.DEFAULT) }
    var beautificator by rememberSaveable { mutableStateOf(Beautificator.DEFAULT) }
    var censor by rememberSaveable { mutableStateOf(true) }
    var passResolution by rememberSaveable { mutableStateOf(false) }
    var paramsExpanded by rememberSaveable { mutableStateOf(true) }
    val attached = remember { mutableStateListOf<Uri>() }
    val isRunning = state.running && state.activeMode == Mode.EDIT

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
            enabled = !state.running,
            placeholder = "Опишите, что изменить и как собрать композицию…"
        )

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

        CollapsibleParamsPanel(
            title = "Параметры",
            expanded = paramsExpanded,
            onToggle = { paramsExpanded = !paramsExpanded }
        ) {
            BeautificatorDropdown(
                selected = beautificator,
                onSelect = { beautificator = it }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Передавать resolution", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Поддержка resolution в k6-i2i уточняется. Если выключено, поле не отправляется.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = passResolution, onCheckedChange = { passResolution = it })
            }
            if (passResolution) {
                ResolutionDropdown(
                    selected = resolution,
                    onSelect = { resolution = it }
                )
            }
            CensorSwitch(
                checked = censor,
                onCheckedChange = { censor = it }
            )
        }

        InfoNote(
            "Редактирование принимает от 1 до 3 изображений JPEG/PNG (Base64). " +
                "negative prompt и weight не поддерживаются официальным API."
        )

        GenerationResultSection(
            state = state,
            mode = Mode.EDIT,
            onRetry = viewModel::resumePolling,
            onDismissError = viewModel::clearError,
            onShare = onShare
        )

        Button(
            onClick = {
                viewModel.generate(
                    request = GenerationRequest(
                        mode = Mode.EDIT,
                        prompt = prompt.trim(),
                        resolution = resolution.value,
                        beautificator = beautificator.value,
                        censor = censor,
                        passResolutionOnEdit = passResolution
                    ),
                    sourceUris = attached.toList()
                )
            },
            enabled = prompt.isNotBlank() && attached.size in 1..3 && !state.running,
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
