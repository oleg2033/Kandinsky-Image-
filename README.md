# Kandinsky 6 Generator (Android)

Нативное Android-приложение для генерации изображений через API Kandinsky 6
(`https://kandinskyapi.sberdevices.ru/v1`) или через GigaChat API (`https://api.giga.chat`) — сервис выбирается в настройках. Работает только с изображениями.

## Возможности

- Ручной ввод Bearer-токена. Токен хранится в `EncryptedSharedPreferences` и не пишется в логи.
- Два сервиса в настройках: **GigaChat API** (по умолчанию; вкладки «Простой», «Расширенный» и «Редактирование» через встроенную функцию `text2image`, можно приложить до 3 референсов и задать стиль) и **Kandinsky API** (все четыре вкладки).
- Встроенная пошаговая инструкция по получению токена и проверка токена авторизованным запросом `GET /tasks/0` (`/health` не проверяет токен).
- 4 вкладки генерации: **Простой**, **Расширенный**, **Редактирование**, **Upscale** + **Настройки**.
- Асинхронная модель задач: `POST /tasks/<model>` → опрос `GET /tasks/{task_id}` каждые 2.5 с (таймаут 120 с) → `GET /tasks/{task_id}/result`.
- Результат сразу сохраняется в `filesDir/generations/{task_id}/`. Кнопка «Сохранить изображение» кладёт картинку в Галерею (альбом «Kandinsky 6»), кнопка «Поделиться» открывает системное меню. На Android 8–9 для сохранения запрашивается разрешение на запись в память.
- Скелетон-загрузка на `com.revenuecat.purchases:placeholder` (`Modifier.placeholder(enabled, highlight = PlaceholderDefaults.shimmer)`).
- Этапы: Отправка → В очереди → Генерация → Завершение → Загрузка.
- Остаток токенов внизу экрана; обновляется после каждой генерации. При 403 элемент скрывается и показывается сообщение.
- Локальная история (Room): просмотр, шаринг, удаление.

## Режимы

| Вкладка | Эндпоинт | Параметры |
|---|---|---|
| Простой | `k6-image-t2i` | `query`, `resolution = 1024x1024` (фиксировано) |
| Расширенный | `k6-image-t2i` | `query`, `resolution` (1024x1024, 768x768, 768x1280, 1280x768, auto), `beautificator`, `censor` |
| Редактирование | `k6-i2i` | `query`, `image` (массив 1–3 Base64), `beautificator`, `censor`, опционально `resolution` |
| Upscale | `k6_superres` | `image` (1 Base64), `upscale` (2/4), `creativity` (0–8), `censor` |

`negative prompt` и `weight` официальным API не поддерживаются — полей в интерфейсе нет.

## Скачать APK

Готовый отладочный APK лежит в репозитории: [`dist/kandinsky6-generator-debug.apk`](dist/kandinsky6-generator-debug.apk).

## Сборка

Требования: JDK 17, Android SDK (compileSdk 36, build-tools 36.0.0).

```bash
./gradlew assembleDebug
```

Или откройте проект в Android Studio и запустите конфигурацию `app`.
APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Структура

```
app/src/main/java/ru/kandinsky/generator/
  KandinskyApp.kt                 — Application, DI вручную
  data/local/                     — Room: GenerationEntity, GenerationDao, AppDatabase
  data/prefs/TokenStore.kt        — EncryptedSharedPreferences
  data/remote/                    — Retrofit API, DTO, OkHttp-клиент
  data/repository/                — задачи, опрос, сохранение, остаток токенов
  domain/Models.kt                — режимы, этапы, разрешения, результаты
  util/                           — ImageEncoder (Base64), ShareUtils (FileProvider)
  ui/                             — MainActivity, AppRoot, MainViewModel, theme, components, screens
```

## Что проверить на реальных запросах (раздел 14 ТЗ)

Код написан по ТЗ и учитывает актуальную документацию API, но часть деталей нужно подтвердить реальными запросами:

1. **Имя поля массива в `k6-i2i`.** Отправляется `image` (массив). В документации API (октябрь 2026) указано именно `image`; `image[]` не используется.
2. **`resolution` в `k6-i2i`.** По документации поле не поддерживается, поэтому по умолчанию не отправляется. В интерфейсе есть переключатель «Передавать resolution» для проверки.
3. **Остаток токенов.** Используется `GET /v1/credits`. Ответ разбирается гибко (`balance`, `tokens`, `token_balance`, `credits`, `remaining` и вложенные объекты). При 403/404 показывается «Текущий аккаунт не поддерживает отображение остатка».
4. **`beautificator` в `k6-i2i`.** Отправляется как `"enabled"` / `"disabled"` (по документации API поддерживается).

### GigaChat API (как в приложении GigaChat)

- Токен: ключ авторизации (Authorization key) из проекта GigaChat API в Studio или готовый токен доступа. Ключ авторизации приложение само обменивает на токен доступа через `POST https://ngw.devices.sberbank.ru:9443/api/v2/oauth` (scope `GIGACHAT_API_PERS`, затем `B2B`, `CORP`) и кеширует его на 30 минут.
- Генерация: основной путь — `POST https://api.giga.chat/v2/chat/completions` с `tools: [{"image_generate": {}}]` и `tool_config: {"mode": "forced", "tool_name": "image_generate"}`; идентификатор картинки приходит в `messages[].content[].files[]` (`target=image`). Запасной путь — `POST /v1/chat/completions` с `function_call: "auto"` (тег `<img src="file_id"/>`). Затем `GET /v1/files/{file_id}/content` → файл сохраняется в `filesDir/generations/{file_id}/`. Если картинки нет, в ошибке показываются `finish_reason` и текст ответа модели.
- Проверка токена: `GET /v1/models`.
- Референсы: `POST /v1/files` (multipart, `purpose=general`) → `id` файла → в v2 это `content.files` сообщения пользователя, в v1 — массив `attachments` (одно изображение на сообщение). До 3 референсов в приложении. Модели берутся из `GET /v1/models` (сначала известные модели для картинок, потом остальные из списка; для каждой модели пробуется имя без версии, затем точный id). Если картинки нет, в ошибке показываются результаты обеих попыток по моделям: `v2: ...; v1: ...`, в том числе `finish_reason`, статус встроенной функции и ответ модели, если он пришёл без картинки. Модели, которых нет на сервере (404), показываются отдельным списком. Стиль из поля «Стиль» дописывается в системный промпт.
- Upscale через GigaChat API недоступен: для него нужно переключиться на Kandinsky API.

- Сертификаты: `api.giga.chat` и `ngw.devices.sberbank.ru` используют сертификаты Минцифры РФ (Russian Trusted Root CA / Russian Trusted Sub CA). Их нет в системном хранилище Android, поэтому оба сертификата встроены в приложение (`app/src/main/res/raw/russian_trusted_*.crt`) и подключены двумя способами, как в приложении vLife: через `res/xml/network_security_config.xml` (только для доменов GigaChat) и через свой `X509TrustManager` в `data/remote/RussianTrust.kt` для всех клиентов OkHttp. Без этого возникает ошибка `CertPathValidatorException: Trust anchor for certification path not found`.

Дополнительно учтено в коде:

- **Токен Kandinsky.** Kandinsky API принимает только свой токен: его выдают по заявке через [kandinskylab.ai/api](https://kandinskylab.ai/api/) или почту kandinsky@kandinskylab.ai. Токен GigaChat API (и ключ авторизации GigaChat) API Kandinsky отклоняет с `401 Invalid token`. Поэтому «Проверить токен» отправляет `GET /tasks/0`: неверный токен даёт 401/403, верный — 400/404 (задача не найдена).

- **Формат результата.** По ТЗ `/result` возвращает JSON `{"images": ["<base64>"]}`, по актуальной документации — бинарный PNG/JPEG. Приложение поддерживает оба варианта и определяет расширение по сигнатуре байтов.
- **Статусы.** Распознаются `new/queued/pending`, `processing/running`, `done/completed/success`, `fail/failed/error`.
- **Upscale.** Основной маршрут — `k6_superres` (по ТЗ). Если хост отвечает 404/405, выполняется повторная попытка на `kandinsky-image-sr-2` (маршрут из актуальной документации).
- **401** — карточка ошибки с кнопкой «Открыть инструкцию по токену»; **403** — сообщение о правах/квоте; **fail** — показ `reason`; таймаут опроса — кнопка «Повторить запрос статуса».
