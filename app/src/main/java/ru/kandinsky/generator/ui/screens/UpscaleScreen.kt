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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.kandinsky.generator.domain.ApiProvider
import ru.kandinsky.generator.domain.GenerationRequest
import ru.kandinsky.generator.domain.Mode
import ru.kandinsky.generator.ui.MainViewModel
import ru.kandinsky.generator.ui.components.CreditsFooter
import ru.kandinsky.generator.ui.components.GenerationResultSection
import ru.kandinsky.generator.ui.components.ImageAttachments
import ru.kandinsky.generator.ui.components.InfoNote
import kotlin.math.roundToInt

/** Вкладка «Upscale»: k6_superres — 1 изображение, upscale 2/4, creativity 0–8. */
@Composable
fun UpscaleScreen(
    state: MainViewModel.UiState,
    viewModel: MainViewModel,
    onShare: (List<String>) -> Unit,
    onOpenInstruction: (() -> Unit)? = null
) {
    val attached = remember { mutableStateListOf<Uri>() }
    var upscale by rememberSaveable { mutableIntStateOf(2) }
    var creativity by rememberSaveable { mutableFloatStateOf(4f) }
    val isRunning = state.running && state.activeMode == Mode.UPSCALE

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            attached.clear()
            attached.add(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ImageAttachments(
            uris = attached,
            maxCount = 1,
            enabled = !state.running,
            onAdd = {
                picker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onRemove = { attached.remove(it) },
            addLabel = "Изображение"
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Увеличение (upscale)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(2, 4).forEach { factor ->
                    FilterChip(
                        selected = upscale == factor,
                        onClick = { upscale = factor },
                        enabled = !state.running,
                        label = { Text("×$factor") }
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Креативность: ${creativity.roundToInt()}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = creativity,
                onValueChange = { creativity = it },
                valueRange = 0f..8f,
                steps = 7,
                enabled = !state.running
            )
            Text(
                text = "0 — ближе к исходнику, 8 — больше свободы в деталях.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        InfoNote(
            if (state.provider == ApiProvider.GIGACHAT) {
                "GigaChat API не поддерживает увеличение изображений. Переключите сервис на Kandinsky API в «Настройках»."
            } else {
                "Upscale принимает одно изображение JPEG/PNG. Вход — не больше 4096×4096, " +
                    "выход — не больше 16384×16384. Промпт для upscale не используется."
            }
        )

        GenerationResultSection(
            state = state,
            mode = Mode.UPSCALE,
            onRetry = viewModel::resumePolling,
            onDismissError = viewModel::clearError,
            onShare = onShare,
            onOpenInstruction = onOpenInstruction
        )

        Button(
            onClick = {
                viewModel.generate(
                    request = GenerationRequest(
                        mode = Mode.UPSCALE,
                        upscale = upscale,
                        creativity = creativity.roundToInt(),
                        censor = true
                    ),
                    sourceUris = attached.toList()
                )
            },
            enabled = attached.size == 1 && !state.running && state.provider == ApiProvider.KANDINSKY,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text(if (isRunning) "Увеличение…" else "Увеличить")
        }

        CreditsFooter(state)
    }
}
