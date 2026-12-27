package ru.kandinsky.generator.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.kandinsky.generator.data.remote.ApiClient
import ru.kandinsky.generator.ui.components.InfoNote
import ru.kandinsky.generator.ui.components.SectionTitle

private const val REGISTRATION_URL = "https://kandinskylab.ai/api/"
private const val CONTACT_EMAIL = "kandinsky@kandinskylab.ai"

/** Пошаговая инструкция по получению API-токена Kandinsky. */
@Composable
fun InstructionScreen(
    onOpenSettings: () -> Unit,
    onOpenSite: () -> Unit = {}
) {
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionTitle("Как получить API-токен")
        InfoNote(
            "Приложение работает напрямую с API Kandinsky 6 (Сбер) по адресу ${ApiClient.BASE_URL}. " +
                "GigaChat не используется. Токен GigaChat API не подходит: Kandinsky API отвечает на него 401 Invalid token."
        )

        Step(number = 1, text = "Откройте сайт kandinskylab.ai/api, раздел «Получить ключ».")
        OutlinedButton(
            onClick = {
                runCatching { uriHandler.openUri(REGISTRATION_URL) }
                onOpenSite()
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Открыть kandinskylab.ai/api")
        }

        Step(number = 2, text = "Отправьте заявку на доступ к API на почту $CONTACT_EMAIL. Токены и лимиты выдают по запросу, отдельно для каждого клиента.")
        OutlinedButton(
            onClick = { runCatching { uriHandler.openUri("mailto:$CONTACT_EMAIL") } },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Написать на $CONTACT_EMAIL")
        }

        Step(number = 3, text = "Получите токен Kandinsky API от команды Kandinsky Lab.")
        Step(number = 4, text = "Скопируйте токен и вставьте его в «Настройки» → «API-токен», затем нажмите «Сохранить токен».")
        Step(number = 5, text = "Нажмите «Проверить токен». Приложение отправит запрос к API с этим токеном. Если ответ не 401, токен принят.")
        Step(number = 6, text = "Вернитесь на вкладку генерации и нажмите «Сгенерировать».")

        InfoNote(
            "Безопасность: используйте только HTTPS. Токен хранится в EncryptedSharedPreferences и не записывается в логи. " +
                "При ответе 401 приложение покажет ошибку и кнопку перехода к этой инструкции."
        )

        Button(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Перейти в настройки")
        }
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = number.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}
