package ru.kandinsky.generator.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ru.kandinsky.generator.data.remote.ApiClient
import ru.kandinsky.generator.domain.ApiProvider
import ru.kandinsky.generator.ui.MainViewModel
import ru.kandinsky.generator.ui.components.InfoNote
import ru.kandinsky.generator.ui.components.MessageCard
import ru.kandinsky.generator.ui.components.SectionTitle

/** Вкладка «Настройки»: токен, проверка токена, переход к инструкции и истории. */
@Composable
fun SettingsScreen(
    state: MainViewModel.UiState,
    viewModel: MainViewModel,
    onOpenInstruction: () -> Unit,
    onOpenHistory: () -> Unit
) {
    var tokenInput by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionTitle("Сервис API")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ApiProvider.entries.forEach { provider ->
                FilterChip(
                    selected = state.provider == provider,
                    onClick = { viewModel.selectProvider(provider) },
                    label = { Text(provider.title) }
                )
            }
        }
        Text(
            text = if (state.provider == ApiProvider.GIGACHAT) {
                "GigaChat API: вкладки «Простой», «Расширенный» и «Редактирование» — картинка по промпту и по референсам. Upscale — только Kandinsky API. Нужен ключ авторизации или токен доступа GigaChat."
            } else {
                "Kandinsky API: все четыре вкладки. Нужен отдельный токен Kandinsky API (выдают по заявке)."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SectionTitle("API-токен (Bearer Token)")
        Text(
            text = if (state.token != null) "Токен сохранён в EncryptedSharedPreferences." else "Токен не задан.",
            style = MaterialTheme.typography.bodySmall,
            color = if (state.token != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = tokenInput,
            onValueChange = { tokenInput = it.trim() },
            label = { Text("Вставьте токен") },
            placeholder = {
                Text(
                    if (state.provider == ApiProvider.GIGACHAT) "Ключ авторизации или токен GigaChat"
                    else "Токен Kandinsky API"
                )
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    viewModel.saveToken(tokenInput)
                    tokenInput = ""
                },
                enabled = tokenInput.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Сохранить токен")
            }
            if (state.token != null) {
                OutlinedButton(
                    onClick = {
                        viewModel.clearToken()
                        tokenInput = ""
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Удалить")
                }
            }
        }

        OutlinedButton(
            onClick = viewModel::checkHealth,
            enabled = state.token != null && !state.checkingHealth,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.checkingHealth) "Проверка…" else "Проверить токен")
        }
        state.healthMessage?.let { message ->
            MessageCard(
                message = message,
                isError = state.healthOk != true
            )
        }
        Text(
            text = if (state.provider == ApiProvider.GIGACHAT) {
                "Ключ авторизации (Authorization key) из проекта GigaChat API приложение само обменивает на токен доступа. Можно вставить и готовый токен доступа (он живёт 30 минут)."
            } else {
                "Токен GigaChat не подходит для этого API. Нужен отдельный токен Kandinsky API."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SectionTitle("Справка")
        OutlinedButton(
            onClick = onOpenInstruction,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Инструкция по получению API")
        }
        OutlinedButton(
            onClick = onOpenHistory,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("История генераций")
        }

        SectionTitle("Остаток токенов")
        if (!state.creditsSupported) {
            Text(
                text = state.creditsMessage ?: "Текущий аккаунт не поддерживает отображение остатка",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = "Остаток токенов: ${state.credits?.toString() ?: "—"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        SectionTitle("Подключение")
        InfoNote(
            (if (state.provider == ApiProvider.GIGACHAT) "Base URL: ${ApiClient.GIGACHAT_BASE_URL}\n" else "Base URL: ${ApiClient.BASE_URL}\n") +
                "Только HTTPS. Токен передаётся в заголовке Authorization и не записывается в логи."
        )
    }
}
