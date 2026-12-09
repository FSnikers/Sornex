package dev.phoneagent.ui

import java.util.Locale

fun tr(ru: String, en: String): String = if (Locale.getDefault().language == "en") en else ru

fun tr(ru: String): String {
    if (Locale.getDefault().language != "en") return ru
    english[ru]?.let { return it }
    dynamicEnglish(ru)?.let { return it }
    return ru
}

private fun dynamicEnglish(value: String): String? {
    Regex("Моделей: (\\d+) · бесплатных: (\\d+)").matchEntire(value)?.let {
        return "Models: ${it.groupValues[1]} · free: ${it.groupValues[2]}"
    }
    Regex("Найдено (\\d+) моделей · (\\d+) бесплатных").matchEntire(value)?.let {
        return "Found ${it.groupValues[1]} models · ${it.groupValues[2]} free"
    }
    Regex("Сейчас сохранено (\\d+) моделей").matchEntire(value)?.let {
        return "${it.groupValues[1]} models saved"
    }
    Regex("Найдено инструментов: (\\d+)").matchEntire(value)?.let {
        return "Tools found: ${it.groupValues[1]}"
    }
    Regex("Инструментов: (\\d+) · (.*)").matchEntire(value)?.let {
        return "Tools: ${it.groupValues[1]} · ${tr(it.groupValues[2])}"
    }
    Regex("Включено: (\\d+) из (\\d+)").matchEntire(value)?.let {
        return "Enabled: ${it.groupValues[1]} of ${it.groupValues[2]}"
    }
    Regex("(.*) · (\\d+) моделей").matchEntire(value)?.let {
        return "${it.groupValues[1]} · ${it.groupValues[2]} models"
    }
    Regex("Модели «(.*)» обновлены: (\\d+)").matchEntire(value)?.let {
        return "Models for ${it.groupValues[1]} updated: ${it.groupValues[2]}"
    }
    Regex("Инструменты «(.*)» обновлены: (\\d+)").matchEntire(value)?.let {
        return "Tools for ${it.groupValues[1]} updated: ${it.groupValues[2]}"
    }
    Regex("Загружено инструментов: (\\d+)").matchEntire(value)?.let {
        return "Tools loaded: ${it.groupValues[1]}"
    }
    Regex("Токенов в ответе: (\\d+)").matchEntire(value)?.let {
        return "Response tokens: ${it.groupValues[1]}"
    }
    Regex("Сообщений в контексте: (\\d+)").matchEntire(value)?.let {
        return "Messages in context: ${it.groupValues[1]}"
    }
    Regex("Температура: (.*)").matchEntire(value)?.let {
        return "Temperature: ${it.groupValues[1]}"
    }
    Regex("Провайдер «(.*)» сохранён, моделей: (\\d+)").matchEntire(value)?.let {
        return "Provider ${it.groupValues[1]} saved · ${it.groupValues[2]} models"
    }
    Regex("MCP «(.*)»: загружено (\\d+) инструментов").matchEntire(value)?.let {
        return "MCP ${it.groupValues[1]}: ${it.groupValues[2]} tools loaded"
    }
    Regex("MCP «(.*)» сохранён").matchEntire(value)?.let {
        return "MCP ${it.groupValues[1]} saved"
    }
    Regex("Вы: (.*)").matchEntire(value)?.let { return "You: ${it.groupValues[1]}" }
    Regex("Файл: (.*)").matchEntire(value)?.let { return "File: ${it.groupValues[1]}" }
    Regex("Инструмент: (.*)").matchEntire(value)?.let { return "Tool: ${it.groupValues[1]}" }
    Regex("Ошибка: (.*)").matchEntire(value)?.let { return "Error: ${it.groupValues[1]}" }
    return null
}

private val english = mapOf(
    "Ассистент активен" to "Assistant active",
    "Нажмите на плавающую кнопку, чтобы дать команду" to
        "Tap the floating button to send a command",
    "Остановить" to "Stop", "Плавающий ассистент" to "Floating assistant",
    "AI Ассистент" to "AI Assistant", "Экран, MCP и телефон" to "Screen, MCP, and phone",
    "Готов" to "Ready", "Готов помочь. Напишите команду." to
        "Ready to help. Enter a command.",
    "Что на экране?" to "What's on screen?",
    "Кратко опиши, что сейчас на экране, и предложи следующее действие." to
        "Briefly describe what is on the screen and suggest the next action.",
    "Назад" to "Back", "Домой" to "Home", "Команда…" to "Command…",
    "Отправить" to "Send", "Открыть ассистента" to "Open assistant",
    "Чаты" to "Chats", "Новый диалог" to "New conversation",
    "Скрыть управление" to "Hide controls", "Показать управление" to "Show controls",
    "Остановить команду" to "Stop command", "Закрыть ассистента" to "Close assistant",
    "Ассистент" to "Assistant", "Модель" to "Model",
    "Нет моделей. Добавьте провайдера в приложении." to "No models. Add a provider in the app.",
    "Пока нет сохранённых чатов." to "No saved chats yet.", " · архив" to " · archived",
    "Новый диалог. Напишите команду." to "New conversation. Enter a command.",
    "Вы: " to "You: ", "Файл: " to "File: ", "выполняется" to "running",
    "Ошибка: " to "Error: ", "не выбрана" to "not selected",
    "Нет API-ключа" to "No API key", "Ошибка" to "Error", "Прервано" to "Interrupted",
    "Модель не выбрана" to "No model selected", "Выбрать" to "Choose",
    "Поделиться файлом" to "Share file", "Вы:\n" to "You:\n",
    "Ассистент:\n" to "Assistant:\n", "Файл: " to "File: ",
    "Инструмент " to "Tool ", "Ошибка: " to "Error: ",
    "Объясни код" to "Explain code", "Разобрать файл или фрагмент" to "Review a file or snippet",
    "Помоги разобраться с кодом и объясни, как он работает" to
        "Help me understand this code and explain how it works",
    "Идеи и план" to "Ideas and plan", "Разбить задачу на шаги" to "Break a task into steps",
    "Помоги составить план для моей задачи" to "Help me plan my task",
    "Работа с серверами" to "Server work", "Проверить состояние и найти причину" to
        "Check status and find the cause",
    "Проверь доступные серверы и расскажи об их состоянии" to
        "Check the available servers and report their status",
    "Скрыть подсказку" to "Hide hint", "Чат готов к работе" to "Ready to chat",
    "Подключите модель" to "Connect a model",
    "Опишите задачу — агент использует доступные инструменты, когда это нужно." to
        "Describe your task. The agent will use available tools when needed.",
    "Добавьте провайдера и выберите модель, чтобы начать диалог." to
        "Add a provider and choose a model to start chatting.",
    "Настроить модель" to "Set up model", "Действия с сообщением" to "Message actions",
    "Копировать" to "Copy", "Повторить" to "Retry", "Изменить" to "Edit",
    "(выполняется)" to "(running)", "Не удалось открыть файл" to "Could not open file",
    "Готово" to "Done", "Свернуть вызов" to "Collapse tool call",
    "Показать вызов" to "Show tool call", "Думаю…" to "Thinking…",
    "Разрешите показ поверх других приложений" to "Allow display over other apps",
    "Не удалось запустить ассистента" to "Could not start assistant",
    "Разрешение на показ поверх приложений не выдано" to "Display over other apps permission denied",
    "Не удалось открыть настройки разрешения" to "Could not open permission settings",
    "Плавающий ассистент" to "Floating assistant", "Чат поверх других приложений" to
        "Chat over other apps",
    "Разрешить показ поверх приложений" to "Allow display over other apps",
    "Управление экраном" to "Screen control", "Включено · текст и нажатия" to
        "Enabled · text and taps", "Требуется доступность" to "Accessibility permission needed",
    "Навыки агента" to "Agent skills", "Безопасность" to "Safety",
    "Данные и доступ" to "Data and access",
    "Ключи зашифрованы; резервное копирование отключено" to
        "Keys are encrypted; backups are disabled",
    "Проверяйте действия агента" to "Review agent actions",
    "Агент может выполнять команды и управлять экраном. Не используйте его для ввода паролей или платежей." to
        "The agent can run commands and control the screen. Do not use it for passwords or payments.",
    "Команды и управление телефоном могут изменить данные" to
        "Commands and phone control can change data",
    "Дополнительно" to "Advanced", "Промпт и лимиты" to "Prompt and limits",
    "Поведение агента" to "Agent behavior",
    "Системный промпт задаёт общие правила, навыки добавляются отдельно." to
        "The system prompt sets general rules. Skills are added separately.",
    "Системный промпт" to "System prompt", "Сбросить к стандартному" to "Reset to default",
    "Максимум шагов (1–1000)" to "Maximum steps (1–1000)",
    "Токенов в ответе: без лимита" to "Response tokens: unlimited",
    "Настройки сохранены" to "Settings saved",
    "Новый чат" to "New chat",
    "Свой API" to "Custom API",
    "Claude, GPT, Gemini и другие модели через один ключ" to
        "Claude, GPT, Gemini, and other models with one key",
    "Официальный API OpenAI" to "Official OpenAI API",
    "Официальный API Kimi: отдельный ключ Moonshot AI" to
        "Official Kimi API: separate Moonshot AI key",
    "Официальный Claude API: ключ Anthropic, Messages API" to
        "Official Claude API: Anthropic key, Messages API",
    "Gemini API через официальный OpenAI-совместимый интерфейс" to
        "Gemini API through the official OpenAI-compatible interface",
    "Groq API: быстрые открытые модели по своему ключу" to
        "Groq API: fast open models with your own key",
    "Официальный API Mistral AI" to "Official Mistral AI API",
    "Официальный API xAI для моделей Grok" to "Official xAI API for Grok models",
    "OpenCode Console: модели по API-ключу oc_sk_…" to
        "OpenCode Console: models using an oc_sk_… API key",
    "Подписка OpenCode Go: модели включены в тариф" to
        "OpenCode Go subscription: models included in your plan",
    "Официальный API DeepSeek (platform.deepseek.com)" to
        "Official DeepSeek API (platform.deepseek.com)",
    "Copilot, Kimi CLI, Claude Agent, Codex и другие ACP-агенты через мост на вашем компьютере. Укажите адрес и токен моста." to
        "Connect Copilot, Kimi CLI, Claude Agent, Codex and other ACP agents through a bridge on your computer. Enter its address and token.",
    "Токен моста" to "Bridge token",
    "Любой OpenAI-совместимый сервер" to "Any OpenAI-compatible server",
    "включён" to "on",
    "Пока нет активных чатов" to "No active chats yet",
    "Долгое нажатие — переименовать, архивировать или удалить" to "Long press to rename, archive, or delete",
    "Чат" to "Chat", "Переименовать" to "Rename", "Вернуть из архива" to "Restore",
    "Архивировать" to "Archive", "Удалить" to "Delete", "Закрыть" to "Close",
    "Удалить чат?" to "Delete chat?", "Отмена" to "Cancel", "Закрыть меню" to "Close menu",
    "Действия с чатом" to "Chat actions", "Архив" to "Archive",
    "Свернуть архив" to "Collapse archive", "Развернуть архив" to "Expand archive",
    "Текущая модель" to "Current model", "Не выбрана" to "Not selected",
    "Добавьте провайдера" to "Add a provider", "Сменить модель" to "Change model",
    "Название чата" to "Chat name", "Сохранить" to "Save", "Сегодня" to "Today",
    "Вчера" to "Yesterday", "Ранее" to "Earlier", "Пустой чат" to "Empty chat",
    "Провайдеры" to "Providers", "Добавить" to "Add",
    "Пока нет провайдеров" to "No providers yet",
    "Подключите официальный API или свой OpenAI-совместимый сервер. Список моделей загрузится по вашему ключу." to
        "Connect an official API or your OpenAI-compatible server. Models load using your key.",
    "Подключить провайдера" to "Connect provider", "Выбранная модель" to "Selected model",
    "Изменить" to "Edit", "Удалить провайдера?" to "Delete provider?",
    "Активен" to "Active", "Действия с провайдером" to "Provider actions",
    "Обновить модели" to "Refresh models", "Введите API-ключ" to "Enter API key",
    "Укажите Base URL" to "Enter Base URL", "Не удалось загрузить модели" to "Could not load models",
    "Бесплатных моделей не найдено. Отключите фильтр и попробуйте снова." to
        "No free models found. Turn off the filter and try again.",
    "Загрузите модели или укажите модель вручную" to "Load models or enter one manually",
    "Провайдер" to "Provider", "Новый провайдер" to "New provider",
    "Выберите сервис" to "Choose a service", "Название" to "Name", "API-ключ" to "API key",
    "Показать ключ" to "Show key", "URL списка моделей (необязательно)" to "Models URL (optional)",
    "Модель вручную (если /models недоступен)" to "Manual model (if /models is unavailable)",
    "например, local-model" to "e.g. local-model", "Только бесплатные модели" to "Free models only",
    "После изменения фильтра загрузите модели заново" to "Refresh models after changing the filter",
    "Free-модели OpenCode могут быть доступны только внутри клиента OpenCode. Если API вернёт 403, используйте модели Go/Console с балансом." to
        "OpenCode free models may work only in its client. If the API returns 403, use Go or Console models with credit.",
    "Загружаю модели…" to "Loading models…", "Загрузить модели" to "Load models",
    "Выберите модель" to "Choose model", "Модели из настроенных провайдеров" to "Models from connected providers",
    "Поиск модели" to "Search models", "Очистить" to "Clear", "Только бесплатные" to "Free only",
    "Нет подключённых моделей" to "No connected models", "Ничего не найдено" to "No results",
    "Добавьте провайдера в разделе моделей" to "Add a provider in Models",
    "Измените запрос или отключите фильтр бесплатных" to "Change the search or turn off the free filter",
    "Добавить провайдера" to "Add provider",
    "Модели не загружены. Нажмите, чтобы загрузить." to "No models loaded. Tap to load.",
    " · активен" to " · active", "Свернуть" to "Collapse", "Развернуть" to "Expand",
    "Добавить сервер" to "Add server", "Добавьте первый профиль" to "Add your first profile",
    "Подключите SSH-сервер или локальный Android shell. Учётные данные хранятся в зашифрованных настройках." to
        "Connect an SSH server or local Android shell. Credentials are stored in encrypted settings.",
    "Локальный shell" to "Local shell", "Локальный shell · Android" to "Local shell · Android",
    "Действия с профилем" to "Profile actions",
    "Без авторизации · команды от UID приложения" to "No login · commands run as app UID",
    "Авторизация: приватный ключ" to "Authentication: private key",
    "Авторизация: пароль" to "Authentication: password", "Удалить сервер?" to "Delete server?",
    "Укажи название профиля" to "Enter profile name", "Укажи хост" to "Enter host",
    "Укажи пользователя" to "Enter username", "Некорректный порт" to "Invalid port",
    "Укажи пароль" to "Enter password", "Вставь приватный ключ" to "Enter private key",
    "Новый профиль" to "New profile", "Редактировать профиль" to "Edit profile",
    "SSH-сервер" to "SSH server", "Хост" to "Host", "Порт" to "Port",
    "Пользователь" to "Username", "Пароль" to "Password", "Ключ" to "Key",
    "Показать секреты" to "Show secrets", "Приватный ключ (PEM / OpenSSH)" to "Private key (PEM / OpenSSH)",
    "Passphrase (если есть)" to "Passphrase (if any)",
    "Команды выполняются через sh от имени приложения, без root. Доступны getprop, date, ls, df и файлы в песочнице приложения." to
        "Commands run through sh as the app user, without root. getprop, date, ls, df, and app files are available.",
    "Подключение…" to "Connecting…", "Проверить подключение" to "Test connection",
    "Инструменты MCP имеют доступ к данным диалога. Включайте только доверенные серверы." to
        "MCP tools can access chat data. Enable only servers you trust.",
    "Свернуть сведения" to "Hide details", "Подробнее об MCP" to "About MCP",
    "MCP-сервер добавляет агенту поиск, файлы и другие инструменты. Нужен Streamable HTTP endpoint, обычно /mcp. Токены сохраняются в зашифрованных настройках." to
        "An MCP server adds search, files, and other tools. It needs a Streamable HTTP endpoint, usually /mcp. Tokens are stored securely.",
    "Пока нет MCP-серверов" to "No MCP servers yet",
    "Добавьте endpoint своего MCP-сервера — приложение загрузит список инструментов и подключит их к агенту." to
        "Add an MCP endpoint to load its tools and connect them to the agent.",
    "Добавить MCP-сервер" to "Add MCP server", "Подключить внешние инструменты" to "Connect external tools",
    "Удалить MCP-сервер?" to "Delete MCP server?", "MCP-сервер" to "MCP server",
    "выключен" to "off", "Действия с MCP-сервером" to "MCP server actions",
    "Скрыть инструменты" to "Hide tools", "Показать инструменты" to "Show tools",
    "Список инструментов пока пуст" to "No tools loaded yet", "Обновить" to "Refresh",
    "Укажите MCP endpoint" to "Enter MCP endpoint",
    "URL должен начинаться с http:// или https://" to "URL must start with http:// or https://",
    "Новый MCP-сервер" to "New MCP server",
    "Streamable HTTP MCP endpoint. Для серверов с SSE-only транспортом может потребоваться отдельный HTTP-шлюз." to
        "Streamable HTTP MCP endpoint. SSE-only servers may need an HTTP gateway.",
    "Bearer-токен (необязательно)" to "Bearer token (optional)", "Показать токен" to "Show token",
    "Доп. заголовки (Key: Value)" to "Extra headers (Key: Value)", "Включён" to "Enabled",
    "Загружаю инструменты…" to "Loading tools…", "Не удалось подключиться" to "Could not connect",
    "Проверить и загрузить инструменты" to "Connect and load tools",
    "Навыки агента" to "Agent skills",
    "Включённые навыки добавляют методы работы к системному промпту. Они помогают агенту проверять результат, но не дают ему новых разрешений." to
        "Enabled skills add methods to the system prompt. They help the agent check results but grant no new permissions.",
    "Встроенный" to "Built in", "Мой навык" to "My skill", "Изменить навык" to "Edit skill",
    "Удалить навык" to "Delete skill", "Добавить навык" to "Add skill",
    "Удалить навык?" to "Delete skill?", "Новый навык" to "New skill",
    "Опишите метод работы: когда его применять и как проверять результат." to
        "Describe when to use this method and how to check the result.",
    "Краткое описание" to "Short description", "Инструкции агенту" to "Agent instructions"
)
