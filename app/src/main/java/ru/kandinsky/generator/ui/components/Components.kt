package ru.kandinsky.generator.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.revenuecat.placeholder.PlaceholderDefaults
import com.revenuecat.placeholder.placeholder
import androidx.core.content.ContextCompat
import ru.kandinsky.generator.R
import ru.kandinsky.generator.util.saveImages
import ru.kandinsky.generator.domain.Beautificator
import ru.kandinsky.generator.domain.Mode
import ru.kandinsky.generator.domain.ResolutionOption
import ru.kandinsky.generator.domain.TaskStage
import ru.kandinsky.generator.ui.MainViewModel
import java.io.File

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier
    )
}

@Composable
fun InfoNote(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Поле ввода промпта с ограничением 2048 символов. */
@Composable
fun PromptField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    placeholder: String = "Опишите, что нарисовать…"
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next -> onValueChange(next.take(MAX_PROMPT_LENGTH)) },
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        label = { Text("Промпт") },
        minLines = 3,
        maxLines = 6,
        supportingText = {
            Text("${value.length} / $MAX_PROMPT_LENGTH")
        },
        shape = RoundedCornerShape(16.dp)
    )
}

private const val MAX_PROMPT_LENGTH = 2048

/** Складная панель параметров. */
@Composable
fun CollapsibleParamsPanel(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "Свернуть" else "Развернуть",
                modifier = Modifier.rotate(rotation)
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

private fun ResolutionOption.iconRes(): Int = when (group) {
    "Квадрат" -> R.drawable.ic_orient_square
    "Портрет" -> R.drawable.ic_orient_portrait
    "Ландшафт" -> R.drawable.ic_orient_landscape
    else -> R.drawable.ic_orient_auto
}

/** Выпадающий список разрешений с группировкой по ориентации. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResolutionDropdown(
    selected: ResolutionOption,
    onSelect: (ResolutionOption) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Разрешение",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = selected.label,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                leadingIcon = {
                    Icon(
                        painter = painterResource(selected.iconRes()),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                shape = RoundedCornerShape(12.dp)
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                ResolutionOption.grouped.forEach { (group, options) ->
                    Text(
                        text = group,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = if (option == ResolutionOption.DEFAULT) "${option.label} (по умолчанию)" else option.label,
                                        fontWeight = if (option == selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    option.hint?.let { hint ->
                                        Text(
                                            text = hint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(option.iconRes()),
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                onSelect(option)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
        selected.hint?.let { hint ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Универсальный выпадающий список из пар (значение, подпись). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleDropdown(
    label: String,
    options: List<Pair<String, String>>,
    selectedValue: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedValue }?.second ?: selectedValue
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = selectedLabel,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                shape = RoundedCornerShape(12.dp)
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(
                        text = { Text(text) },
                        onClick = {
                            onSelect(value)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun BeautificatorDropdown(
    selected: Beautificator,
    onSelect: (Beautificator) -> Unit,
    modifier: Modifier = Modifier
) {
    SimpleDropdown(
        label = "Beautificator (автоулучшение промпта)",
        options = Beautificator.entries.map { it.value to it.label },
        selectedValue = selected.value,
        onSelect = { value -> onSelect(Beautificator.fromValue(value)) },
        modifier = modifier
    )
}

@Composable
fun CensorSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Фильтр цензуры (censor)", style = MaterialTheme.typography.bodyMedium)
            Text(
                "Проверка запроса и результата на запрещённый контент",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Строка прикреплённых изображений с миниатюрами и кнопкой добавления. */
@Composable
fun ImageAttachments(
    uris: List<Uri>,
    maxCount: Int,
    enabled: Boolean,
    onAdd: () -> Unit,
    onRemove: (Uri) -> Unit,
    modifier: Modifier = Modifier,
    addLabel: String = "Выбрать изображение"
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            uris.forEach { uri ->
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                ) {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Выбранное изображение",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (enabled) {
                        IconButton(
                            onClick = { onRemove(uri) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(28.dp)
                                .padding(2.dp)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Удалить изображение",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onAdd,
                enabled = enabled && uris.size < maxCount,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(84.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(addLabel)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Выбрано: ${uris.size} из $maxCount",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private val STAGES = TaskStage.entries

/** Индикатор этапов: Отправка -> В очереди -> Генерация -> Завершение -> Загрузка. */
@Composable
fun StageProgress(stage: TaskStage?, modifier: Modifier = Modifier) {
    val currentIndex = stage?.ordinal ?: 0
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                STAGES.forEachIndexed { index, item ->
                    val active = index <= currentIndex
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Генерация выполняется, пожалуйста, подождите",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Промежуточные кадры не отображаются: сервис отдаёт только готовый результат.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Область результата. Пока isLoading = true — скелетон Placeholder с shimmer.
 * После загрузки скелетон плавно сменяется реальным изображением.
 */
@Composable
fun ResultPanel(
    paths: List<String>,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    Crossfade(
        targetState = if (isLoading) emptyList() else paths,
        label = "resultFade",
        modifier = modifier.fillMaxWidth()
    ) { shown ->
        if (shown.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .placeholder(
                        enabled = true,
                        highlight = PlaceholderDefaults.shimmer,
                        shape = RoundedCornerShape(20.dp)
                    )
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                shown.forEachIndexed { index, path ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        AsyncImage(
                            model = File(path),
                            contentDescription = "Результат генерации ${index + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MessageCard(
    message: String,
    modifier: Modifier = Modifier,
    isError: Boolean = true,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    dismissLabel: String? = null,
    onDismiss: (() -> Unit)? = null
) {
    val container = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val content = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                if (isError) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = onAction, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(actionLabel)
                }
            }
            if (dismissLabel != null && onDismiss != null) {
                TextButton(onClick = onDismiss) { Text(dismissLabel, color = content) }
            }
        }
    }
}

/** Нижняя строка с остатком токенов. При 403 элемент скрывается, показывается сообщение. */
@Composable
fun CreditsFooter(state: MainViewModel.UiState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            !state.creditsSupported -> {
                if (state.token != null) {
                    Text(
                        text = state.creditsMessage ?: "Текущий аккаунт не поддерживает отображение остатка",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            state.token == null -> {
                Text(
                    text = "Токен не задан — откройте «Настройки»",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            else -> {
                Text(
                    text = "Остаток токенов: ${state.credits?.toString() ?: "—"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Кнопка «Сохранить» — сохраняет изображения в Галерею (альбом «Kandinsky 6»).
 * На Android 8–9 сначала запрашивает разрешение на запись в память.
 */
@Composable
fun SaveImagesButton(paths: List<String>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val saved = saveImages(context, paths)
            Toast.makeText(context, if (saved > 0) "Сохранено в Галерею: $saved" else "Не удалось сохранить", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Нужно разрешение на запись в память", Toast.LENGTH_SHORT).show()
        }
    }
    OutlinedButton(
        onClick = {
            val needPermission = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            if (needPermission) {
                permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                val saved = saveImages(context, paths)
                Toast.makeText(context, if (saved > 0) "Сохранено в Галерею: $saved" else "Не удалось сохранить", Toast.LENGTH_SHORT).show()
            }
        },
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Icon(painter = painterResource(R.drawable.ic_save), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Сохранить изображение")
    }
}

/**
 * Блок «прогресс / ошибка / результат / поделиться» для вкладки генерации.
 */
@Composable
fun GenerationResultSection(
    state: MainViewModel.UiState,
    mode: Mode,
    onRetry: () -> Unit,
    onDismissError: () -> Unit,
    onShare: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    onOpenInstruction: (() -> Unit)? = null
) {
    val isRunning = state.running && state.activeMode == mode
    val paths = if (!isRunning && state.resultMode == mode) state.resultPaths else emptyList()
    val error = state.error
    val errorBelongsToMode = error != null && (state.activeMode == mode || (state.activeMode == null && state.retryMode == mode))
    val hasContent = isRunning || paths.isNotEmpty() || errorBelongsToMode

    if (!hasContent) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isRunning) {
            StageProgress(stage = state.stage)
            ResultPanel(paths = emptyList(), isLoading = true)
        } else if (paths.isNotEmpty()) {
            SectionTitle("Результат")
            ResultPanel(paths = paths, isLoading = false)
            SaveImagesButton(paths = paths, modifier = Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = { onShare(paths) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Поделиться")
            }
        }

        if (!isRunning && errorBelongsToMode && error != null) {
            val authAction = state.errorNeedsAuth && onOpenInstruction != null
            MessageCard(
                message = error,
                actionLabel = when {
                    state.retryTaskId != null -> "Повторить запрос статуса"
                    authAction -> "Открыть инструкцию по токену"
                    else -> null
                },
                onAction = when {
                    state.retryTaskId != null -> onRetry
                    authAction -> {
                        {
                            onDismissError()
                            if (onOpenInstruction != null) onOpenInstruction()
                        }
                    }
                    else -> null
                },
                dismissLabel = if (state.retryTaskId == null) "Понятно" else null,
                onDismiss = if (state.retryTaskId == null) onDismissError else null
            )
        }
    }
}
