# Sornex ACP Bridge

Мост запускает **один установленный и авторизованный ACP CLI-агент на вашем компьютере** и даёт Android-приложению простой OpenAI-совместимый адрес. Он не находится на общем сервере Sornex. Чаты каждого телефона разделяются заголовком `X-Sornex-Session`, одновременно допускается до четырёх сессий. Поскольку текущий чат приложения не умеет показывать ACP-запросы разрешений, мост отклоняет их. Для задач, требующих подтверждения запуска команд или записи файлов, пока используйте нативный клиент ACP; автоматическое разрешение действий мост не даёт.

Понадобится .NET 8 и один из CLI-агентов, уже вошедший в свою учётную запись. В примерах ниже значения переменных задаются для PowerShell; токен создаётся локально и не должен попадать в репозиторий:

```powershell
$env:SORNEX_ACP_TOKEN = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)).ToLowerInvariant()
$env:SORNEX_ACP_WORKDIR = 'C:\path\to\your\project'
$env:SORNEX_ACP_LISTEN = 'http://127.0.0.1:5188'
# Выберите ОДИН агент:
$env:SORNEX_ACP_COMMAND = 'kimi'
$env:SORNEX_ACP_ARGS_JSON = '["acp"]'
dotnet run --project .\Sornex.AcpBridge
```

Подтверждённые команды ACP (устанавливаются отдельно по документации автора):

| Агент | `SORNEX_ACP_COMMAND` | `SORNEX_ACP_ARGS_JSON` |
| --- | --- | --- |
| Kimi Code CLI | `kimi` | `["acp"]` |
| GitHub Copilot CLI | `copilot` | `["--acp","--stdio"]` |
| Claude Agent ACP | `npx` (`npx.cmd` на Windows) | `["-y","@agentclientprotocol/claude-agent-acp"]` |
| OpenAI Codex ACP | `npx` (`npx.cmd` на Windows) | `["-y","@agentclientprotocol/codex-acp"]` |

На телефоне добавьте провайдера **ACP Bridge**: `Base URL = https://<ваш-защищённый-адрес>/v1`, API-ключ — значение `SORNEX_ACP_TOKEN`, модель загружается как `acp-agent`. Для связи вне компьютера нужен VPN либо HTTPS reverse proxy с ограниченным доступом. По умолчанию мост слушает только `127.0.0.1`; не публикуйте незашифрованный порт в интернет. Адрес вида `127.0.0.1` на телефоне указывает на сам телефон, поэтому без VPN/прокси его использовать нельзя.

Мост передаёт только последний текст пользователя. Историю держит ACP-сессия CLI на компьютере, а история чата приложения остаётся на телефоне. Вложения, MCP-конфигурации телефона, стриминг и интерактивное подтверждение ACP в этой версии моста не передаются. Если нужен полный доступ к инструментам телефона, используйте обычный API-провайдер в Sornex.

Источники: [спецификация ACP v1](https://github.com/agentclientprotocol/agent-client-protocol/blob/main/docs/protocol/v1/session-setup.mdx), [Kimi CLI](https://moonshotai.github.io/kimi-code/en/reference/kimi-acp.html), [Copilot CLI](https://docs.github.com/en/copilot/reference/copilot-cli-reference/acp-server), [Claude Agent ACP](https://github.com/agentclientprotocol/claude-agent-acp), [Codex ACP](https://github.com/agentclientprotocol/codex-acp).
