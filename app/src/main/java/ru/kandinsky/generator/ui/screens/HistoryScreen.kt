package ru.kandinsky.generator.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.google.gson.GsonBuilder
import ru.kandinsky.generator.data.local.GenerationEntity
import ru.kandinsky.generator.data.local.imagePathList
import ru.kandinsky.generator.domain.Mode
import ru.kandinsky.generator.ui.MainViewModel
import ru.kandinsky.generator.ui.components.InfoNote
import ru.kandinsky.generator.ui.components.SaveImagesButton
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Локальная история генераций: просмотр, повторный просмотр, шаринг, удаление. */
@Composable
fun HistoryScreen(
    viewModel: MainViewModel,
    onShare: (List<String>) -> Unit
) {
    val history by viewModel.history.collectAsStateWithLifecycle()

    if (history.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            InfoNote("История пуста. Здесь появятся сгенерированные изображения, сохранённые локально.")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items = history, key = { it.id }) { entity ->
            HistoryCard(
                entity = entity,
                onShare = onShare,
                onDelete = { viewModel.deleteGeneration(entity) }
            )
        }
    }
}

@Composable
private fun HistoryCard(
    entity: GenerationEntity,
    onShare: (List<String>) -> Unit,
    onDelete: () -> Unit
) {
    val gson = GsonBuilder().create()
    val paths = entity.imagePathList(gson).filter { File(it).exists() }
    val modeTitle = Mode.fromId(entity.mode)?.title ?: entity.mode
    val statusText = when (entity.status) {
        "done" -> "Готово"
        "fail" -> "Ошибка"
        "processing" -> "В обработке"
        else -> "В очереди"
    }
    val dateText = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        .format(Date(entity.completedAt ?: entity.createdAt))

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    text = modeTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$statusText · $dateText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            entity.prompt?.let { prompt ->
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val params = buildList {
                entity.resolution?.let { add("Разрешение: $it") }
                entity.beautificator?.let { add("Beautificator: $it") }
                entity.censor?.let { add("Censor: ${if (it) "вкл" else "выкл"}") }
                entity.upscale?.let { add("Upscale: ×$it") }
                entity.creativity?.let { add("Креативность: $it") }
            }
            if (params.isNotEmpty()) {
                Text(
                    text = params.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            entity.reason?.takeIf { entity.status == "fail" && it.isNotBlank() }?.let { reason ->
                Text(
                    text = "Причина: $reason",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (paths.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    paths.forEach { path ->
                        Box(
                            modifier = Modifier
                                .size(150.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            AsyncImage(
                                model = File(path),
                                contentDescription = "Сохранённое изображение",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SaveImagesButton(paths = paths)
                    OutlinedButton(
                        onClick = { onShare(paths) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Поделиться")
                    }
                    TextButton(onClick = onDelete) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                Row {
                    TextButton(onClick = onDelete) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
