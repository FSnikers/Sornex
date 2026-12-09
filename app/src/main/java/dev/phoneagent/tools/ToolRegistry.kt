package dev.phoneagent.tools

import dev.phoneagent.BuildConfig

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import dev.phoneagent.accessibility.ScreenAgentService
import dev.phoneagent.data.SettingsStore
import dev.phoneagent.data.SshServer
import dev.phoneagent.data.ToolCall
import dev.phoneagent.net.McpClient
import dev.phoneagent.ssh.SshRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class ToolRegistry(
    private val context: Context,
    private val store: SettingsStore
) {

    fun definitions(): JSONArray {
        val tools = JSONArray()

        tools.put(
            tool(
                name = "list_servers",
                description = "Показать сохранённые SSH-серверы: id, имя, хост, пользователь. Пароли не возвращаются."
            )
        )

        tools.put(
            tool(
                name = "server_exec",
                description = "Выполнить shell-команду в сохранённом профиле (SSH или локальный Android shell). Возвращает stdout/stderr и код выхода. Перед опасными командами спроси подтверждение у пользователя.",
                properties = JSONObject()
                    .put("server_id", prop("string", "id профиля из list_servers"))
                    .put("command", prop("string", "shell-команда для выполнения"))
                    .put("timeout_sec", prop("integer", "таймаут в секундах, по умолчанию 60, максимум 300")),
                required = listOf("server_id", "command")
            )
        )

        tools.put(
            tool(
                name = "server_add",
                description = "Добавить новый профиль подключения. type=ssh или type=local. Пароли/ключи не возвращаются в ответе.",
                properties = JSONObject()
                    .put("name", prop("string", "понятное имя профиля"))
                    .put("type", enumProp(listOf("ssh", "local"), "ssh по умолчанию"))
                    .put("host", prop("string", "хост для SSH"))
                    .put("port", prop("integer", "порт SSH, по умолчанию 22"))
                    .put("username", prop("string", "пользователь SSH"))
                    .put("auth_type", enumProp(listOf("password", "key"), "password или key"))
                    .put("password", prop("string", "пароль SSH, если auth_type=password"))
                    .put("private_key", prop("string", "приватный ключ, если auth_type=key"))
                    .put("passphrase", prop("string", "passphrase ключа, если есть")),
                required = listOf("name", "type")
            )
        )

        tools.put(
            tool(
                name = "server_update",
                description = "Изменить сохранённый профиль. Передавай только те поля, которые нужно изменить. Перед изменением опасно важных данных уточни у пользователя.",
                properties = JSONObject()
                    .put("server_id", prop("string", "id профиля"))
                    .put("name", prop("string", "новое имя"))
                    .put("type", enumProp(listOf("ssh", "local"), "новый тип"))
                    .put("host", prop("string", "хост SSH"))
                    .put("port", prop("integer", "порт SSH"))
                    .put("username", prop("string", "пользователь SSH"))
                    .put("auth_type", enumProp(listOf("password", "key"), "способ авторизации"))
                    .put("password", prop("string", "пароль SSH"))
                    .put("private_key", prop("string", "приватный ключ"))
                    .put("passphrase", prop("string", "passphrase ключа")),
                required = listOf("server_id")
            )
        )

        tools.put(
            tool(
                name = "server_delete",
                description = "Удалить сохранённый профиль подключения. Выполняй только после явного подтверждения пользователя.",
                properties = JSONObject()
                    .put("server_id", prop("string", "id профиля")),
                required = listOf("server_id")
            )
        )

        tools.put(
            tool(
                name = "server_test",
                description = "Проверить подключение профиля (SSH или локальный shell) простой командой.",
                properties = JSONObject()
                    .put("server_id", prop("string", "id профиля")),
                required = listOf("server_id")
            )
        )

        tools.put(
            tool(
                name = "phone_shell",
                description = "Выполнить команду в Android shell от имени приложения (без root). Полезно для getprop, date, ls, df, создания файлов в песочнице приложения.",
                properties = JSONObject()
                    .put("command", prop("string", "shell-команда"))
                    .put("timeout_sec", prop("integer", "таймаут в секундах, по умолчанию 30, максимум 120")),
                required = listOf("command")
            )
        )

        tools.put(
            tool(
                name = "phone_write_file",
                description = "Создать текстовый файл в приватной папке generated и вернуть путь. Файл можно отправить через phone_share_file.",
                properties = JSONObject()
                    .put("file_name", prop("string", "имя файла, например report.md"))
                    .put("content", prop("string", "содержимое файла"))
                    .put("mime_type", prop("string", "необязательный MIME-тип")),
                required = listOf("file_name", "content")
            )
        )

        tools.put(
            tool(
                name = "phone_read_file",
                description = "Прочитать текстовый файл из приватной папки generated или другого места песочницы приложения.",
                properties = JSONObject()
                    .put("path", prop("string", "путь к файлу (абсолютный или относительно generated)")),
                required = listOf("path")
            )
        )

        tools.put(
            tool(
                name = "phone_list_files",
                description = "Показать файлы в приватной папке generated.",
                properties = JSONObject()
                    .put("path", prop("string", "необязательная подпапка внутри generated"))
            )
        )

        tools.put(
            tool(
                name = "phone_share_file",
                description = "Открыть системное меню «Поделиться» для файла из песочницы приложения.",
                properties = JSONObject()
                    .put("path", prop("string", "путь к файлу")),
                required = listOf("path")
            )
        )

        tools.put(
            tool(
                name = "sftp_upload",
                description = "Загрузить файл из песочницы приложения на SSH-сервер через SFTP.",
                properties = JSONObject()
                    .put("server_id", prop("string", "id SSH-профиля"))
                    .put("local_path", prop("string", "локальный путь в песочнице приложения"))
                    .put("remote_path", prop("string", "путь на сервере")),
                required = listOf("server_id", "local_path", "remote_path")
            )
        )

        tools.put(
            tool(
                name = "sftp_download",
                description = "Скачать файл с SSH-сервера через SFTP в папку generated приложения.",
                properties = JSONObject()
                    .put("server_id", prop("string", "id SSH-профиля"))
                    .put("remote_path", prop("string", "путь на сервере"))
                    .put("file_name", prop("string", "необязательное имя локального файла")),
                required = listOf("server_id", "remote_path")
            )
        )

        if (BuildConfig.DEBUG) {
        tools.put(
            tool(
                name = "screen_read",
                description = "Прочитать видимый текст и элементы текущего экрана через AccessibilityService. Используй перед нажатиями, чтобы понять интерфейс. Не читай пароли и чувствительные данные."
            )
        )

        tools.put(
            tool(
                name = "screen_click_text",
                description = "Найти элемент по видимому тексту/описанию на текущем экране и нажать его.",
                properties = JSONObject()
                    .put("text", prop("string", "текст или contentDescription элемента")),
                required = listOf("text")
            )
        )

        tools.put(
            tool(
                name = "screen_tap",
                description = "Нажать в точку экрана по координатам.",
                properties = JSONObject()
                    .put("x", prop("number", "X в пикселях"))
                    .put("y", prop("number", "Y в пикселях")),
                required = listOf("x", "y")
            )
        )

        tools.put(
            tool(
                name = "screen_swipe",
                description = "Сделать свайп по экрану.",
                properties = JSONObject()
                    .put("x1", prop("number", "начальный X"))
                    .put("y1", prop("number", "начальный Y"))
                    .put("x2", prop("number", "конечный X"))
                    .put("y2", prop("number", "конечный Y"))
                    .put("duration_ms", prop("integer", "длительность свайпа, мс")),
                required = listOf("x1", "y1", "x2", "y2")
            )
        )

        tools.put(
            tool(
                name = "screen_type",
                description = "Ввести текст в активное или первое доступное поле ввода на экране.",
                properties = JSONObject()
                    .put("text", prop("string", "текст для ввода")),
                required = listOf("text")
            )
        )

        tools.put(
            tool(
                name = "screen_global",
                description = "Выполнить системное действие на экране: back, home, recents или notifications.",
                properties = JSONObject()
                    .put("action", enumProp(listOf("back", "home", "recents", "notifications"), "действие")),
                required = listOf("action")
            )
        )

        tools.put(
            tool(
                name = "screen_screenshot",
                description = "Сделать скриншот текущего экрана и сохранить его в кэш приложения. Файл можно отправить через phone_share_file. Текст экрана лучше читать через screen_read."
            )
        )
        }

        store.loadMcpServers()
            .filter { it.enabled }
            .forEach { server ->
                server.tools.forEach { mcpTool ->
                    val schema = runCatching { JSONObject(mcpTool.inputSchema) }.getOrElse {
                        JSONObject().put("type", "object").put("properties", JSONObject())
                    }
                    tools.put(
                        JSONObject()
                            .put("type", "function")
                            .put(
                                "function",
                                JSONObject()
                                    .put("name", mcpTool.exposedName)
                                    .put(
                                        "description",
                                        ("[MCP: ${server.name}] ${mcpTool.description}").take(900)
                                    )
                                    .put("parameters", schema)
                            )
                    )
                }
            }

        tools.put(
            tool(
                name = "phone_list_apps",
                description = "Список установленных приложений, которые можно открыть: название и package name. Можно передать фильтр по названию.",
                properties = JSONObject()
                    .put("filter", prop("string", "необязательная подстрока для фильтра по названию или package name"))
            )
        )

        tools.put(
            tool(
                name = "phone_open_app",
                description = "Открыть приложение на телефоне по package name.",
                properties = JSONObject()
                    .put("package_name", prop("string", "package name приложения, например org.telegram.messenger")),
                required = listOf("package_name")
            )
        )

        tools.put(
            tool(
                name = "phone_open_url",
                description = "Открыть URL в браузере или соответствующем приложении.",
                properties = JSONObject()
                    .put("url", prop("string", "URL, например https://example.com")),
                required = listOf("url")
            )
        )

        tools.put(
            tool(
                name = "phone_share_text",
                description = "Открыть системное меню «Поделиться» с текстом.",
                properties = JSONObject()
                    .put("text", prop("string", "текст для отправки")),
                required = listOf("text")
            )
        )

        tools.put(
            tool(
                name = "phone_toast",
                description = "Показать короткое всплывающее сообщение на экране телефона.",
                properties = JSONObject()
                    .put("text", prop("string", "текст сообщения")),
                required = listOf("text")
            )
        )

        tools.put(
            tool(
                name = "phone_device_info",
                description = "Вернуть модель устройства, производителя, версию Android и разрешение экрана."
            )
        )

        return tools
    }

    suspend fun execute(call: ToolCall): String {
        return try {
            val args = parseArgs(call.arguments)
            if (BuildConfig.DEBUG && call.name.startsWith("screen_")) {
                executeScreen(call.name, args)
            } else when (call.name) {
                "list_servers" -> listServers()
                "server_exec", "ssh_exec" -> serverExec(args)
                "server_add" -> serverAdd(args)
                "server_update" -> serverUpdate(args)
                "server_delete" -> serverDelete(args)
                "server_test" -> serverTest(args)
                "phone_shell" -> phoneShell(args)
                "phone_write_file" -> writeFile(args)
                "phone_read_file" -> readFile(args.optString("path"))
                "phone_list_files" -> listFiles(args.optString("path"))
                "phone_share_file" -> shareFile(args.optString("path"))
                "sftp_upload" -> sftpUpload(args)
                "sftp_download" -> sftpDownload(args)
                "phone_list_apps" -> listApps(args.optString("filter"))
                "phone_open_app" -> openApp(args.optString("package_name"))
                "phone_open_url" -> openUrl(args.optString("url"))
                "phone_share_text" -> shareText(args.optString("text"))
                "phone_toast" -> showToast(args.optString("text"))
                "phone_device_info" -> deviceInfo()
                else -> if (call.name.startsWith("mcp_")) {
                    mcpExec(call.name, args)
                } else {
                    "Ошибка: неизвестный инструмент ${call.name}"
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            "Ошибка выполнения ${call.name}: ${t.message ?: t.javaClass.simpleName}"
        }
    }

    private suspend fun executeScreen(name: String, args: JSONObject): String = when (name) {
        "screen_read" -> screenRead()
        "screen_click_text" -> screenClickText(args.optString("text"))
        "screen_tap" -> screenTap(args.optDouble("x", 0.0), args.optDouble("y", 0.0))
        "screen_swipe" -> screenSwipe(args)
        "screen_type" -> screenType(args.optString("text"))
        "screen_global" -> screenGlobal(args.optString("action"))
        "screen_screenshot" -> screenScreenshot()
        else -> "Ошибка: неизвестный инструмент $name"
    }

    private fun parseArgs(raw: String): JSONObject {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return JSONObject()
        return runCatching { JSONObject(trimmed) }.getOrElse {
            val start = trimmed.indexOf('{')
            val end = trimmed.lastIndexOf('}')
            if (start >= 0 && end > start) JSONObject(trimmed.substring(start, end + 1))
            else throw IllegalArgumentException("некорректные аргументы JSON")
        }
    }

    private fun listServers(): String {
        val servers = store.loadServers()
        if (servers.isEmpty()) {
            return "Профили не сохранены. Можно добавить профиль через server_add или на вкладке «Серверы»."
        }
        return servers.joinToString("\n") { s ->
            if (s.type == SshServer.TYPE_LOCAL) {
                "id=${s.id} | ${s.name} | type=local | Android shell (без root)"
            } else {
                "id=${s.id} | ${s.name} | type=ssh | ${s.username}@${s.host}:${s.port} | auth=${s.authType}"
            }
        }
    }

    private suspend fun serverExec(args: JSONObject): String {
        val serverId = args.optString("server_id")
        val command = args.optString("command")
        if (command.isBlank()) return "Ошибка: пустая команда"
        val server = store.loadServers().firstOrNull { it.id == serverId }
            ?: return "Ошибка: профиль с id=$serverId не найден. Вызови list_servers."
        val timeout = args.optInt("timeout_sec", 60).coerceIn(1, 300)
        val result = withContext(Dispatchers.IO) {
            runInterruptible { SshRunner.execute(server, command, timeout) }
        }
        val label = if (server.type == SshServer.TYPE_LOCAL) {
            "${server.name} (локальный shell)"
        } else {
            "${server.name} (${server.username}@${server.host})"
        }
        return "Профиль: $label\n$result"
    }

    private fun serverAdd(args: JSONObject): String {
        val type = args.optString("type", SshServer.TYPE_SSH).lowercase()
        if (type != SshServer.TYPE_SSH && type != SshServer.TYPE_LOCAL) {
            return "Ошибка: type должен быть ssh или local"
        }
        val name = args.optString("name").trim().ifBlank {
            if (type == SshServer.TYPE_LOCAL) "Локальный shell" else "Новый сервер"
        }

        val server: SshServer
        if (type == SshServer.TYPE_LOCAL) {
            server = SshServer(
                id = UUID.randomUUID().toString(),
                type = SshServer.TYPE_LOCAL,
                name = name,
                host = "localhost",
                port = 0,
                username = "shell",
                authType = SshServer.AUTH_PASSWORD
            )
        } else {
            val host = args.optString("host").trim()
            val username = args.optString("username").trim()
            val port = args.optInt("port", 22)
            val authType = args.optString("auth_type", SshServer.AUTH_PASSWORD)
            val password = args.optString("password")
            val key = args.optString("private_key")
            if (host.isBlank()) return "Ошибка: для SSH нужен host"
            if (username.isBlank()) return "Ошибка: для SSH нужен username"
            if (port !in 1..65535) return "Ошибка: некорректный port"
            if (authType != SshServer.AUTH_PASSWORD && authType != SshServer.AUTH_KEY) {
                return "Ошибка: auth_type должен быть password или key"
            }
            if (authType == SshServer.AUTH_PASSWORD && password.isBlank()) {
                return "Ошибка: нужен password (или используйте auth_type=key)"
            }
            if (authType == SshServer.AUTH_KEY && key.isBlank()) {
                return "Ошибка: нужен private_key"
            }
            server = SshServer(
                id = UUID.randomUUID().toString(),
                type = SshServer.TYPE_SSH,
                name = name,
                host = host,
                port = port,
                username = username,
                authType = authType,
                password = password,
                privateKey = key,
                passphrase = args.optString("passphrase")
            )
        }

        val servers = store.loadServers().toMutableList()
        servers.add(server)
        store.saveServers(servers)
        return "Профиль добавлен: id=${server.id} | ${server.name} | type=${server.type}. Секреты сохранены в зашифрованных настройках и не выводятся."
    }

    private fun serverUpdate(args: JSONObject): String {
        val id = args.optString("server_id")
        val servers = store.loadServers().toMutableList()
        val index = servers.indexOfFirst { it.id == id }
        if (index < 0) return "Ошибка: профиль id=$id не найден"
        val current = servers[index]

        fun text(key: String, fallback: String): String =
            if (args.has(key)) args.optString(key) else fallback

        val type = if (args.has("type")) args.optString("type").lowercase() else current.type
        if (type != SshServer.TYPE_SSH && type != SshServer.TYPE_LOCAL) {
            return "Ошибка: type должен быть ssh или local"
        }

        var updated = current.copy(
            type = type,
            name = text("name", current.name).trim().ifBlank { current.name },
            host = text("host", current.host).trim(),
            port = if (args.has("port")) args.optInt("port", current.port) else current.port,
            username = text("username", current.username).trim(),
            authType = text("auth_type", current.authType),
            password = text("password", current.password),
            privateKey = text("private_key", current.privateKey),
            passphrase = text("passphrase", current.passphrase)
        )

        if (type == SshServer.TYPE_LOCAL) {
            updated = updated.copy(
                host = "localhost",
                port = 0,
                username = "shell",
                authType = SshServer.AUTH_PASSWORD,
                password = "",
                privateKey = "",
                passphrase = ""
            )
        } else {
            if (updated.host.isBlank()) return "Ошибка: host не может быть пустым"
            if (updated.username.isBlank()) return "Ошибка: username не может быть пустым"
            if (updated.port !in 1..65535) return "Ошибка: некорректный port"
        }

        servers[index] = updated
        store.saveServers(servers)
        return "Профиль обновлён: id=${updated.id} | ${updated.name} | type=${updated.type}"
    }

    private fun serverDelete(args: JSONObject): String {
        val id = args.optString("server_id")
        val servers = store.loadServers()
        val target = servers.firstOrNull { it.id == id } ?: return "Ошибка: профиль id=$id не найден"
        store.saveServers(servers.filterNot { it.id == id })
        return "Профиль «${target.name}» удалён."
    }

    private suspend fun serverTest(args: JSONObject): String {
        val id = args.optString("server_id")
        val server = store.loadServers().firstOrNull { it.id == id }
            ?: return "Ошибка: профиль id=$id не найден"
        val result = withContext(Dispatchers.IO) {
            runCatching { SshRunner.execute(server, "echo OK && uname -a", 20) }
                .getOrElse { "Ошибка: ${it.message ?: it.javaClass.simpleName}" }
        }
        return "Проверка ${server.name} (${server.type}):\n$result"
    }

    private suspend fun phoneShell(args: JSONObject): String {
        val command = args.optString("command")
        if (command.isBlank()) return "Ошибка: пустая команда"
        val timeout = args.optInt("timeout_sec", 30).coerceIn(1, 120)
        val result = withContext(Dispatchers.IO) {
            runInterruptible { SshRunner.executeLocal(command, timeout) }
        }
        return "Android shell (UID приложения, без root):\n$result"
    }

    private fun writeFile(args: JSONObject): String {
        val name = safeFileName(args.optString("file_name"))
        if (name.isBlank()) return "Ошибка: пустое имя файла"
        val content = args.optString("content")
        if (content.length > 2_000_000) return "Ошибка: файл слишком большой (макс. 2 МБ текста)"
        val dir = generatedDir()
        val file = File(dir, name)
        file.writeText(content, Charsets.UTF_8)
        return "Файл сохранён: ${file.absolutePath}\nРазмер: ${file.length()} байт"
    }

    private fun readFile(path: String): String {
        val file = resolveSandboxFile(path, mustExist = true) ?: return "Ошибка: файл не найден или вне песочницы"
        if (!file.isFile) return "Ошибка: это не файл"
        val text = file.readText(Charsets.UTF_8)
        return if (text.length > 200_000) {
            text.take(200_000) + "\n…[обрезано]"
        } else {
            text
        }
    }

    private fun listFiles(path: String): String {
        val dir = if (path.isBlank()) {
            generatedDir()
        } else {
            resolveSandboxFile(path, mustExist = true) ?: return "Ошибка: папка не найдена или вне песочницы"
        }
        if (!dir.isDirectory) return "Ошибка: это не папка"
        val files = dir.listFiles()?.sortedBy { it.name }?.take(200).orEmpty()
        if (files.isEmpty()) return "Папка пуста: ${dir.absolutePath}"
        return buildString {
            appendLine("Папка: ${dir.absolutePath}")
            files.forEach { file ->
                append(if (file.isDirectory) "[dir] " else "[file] ")
                append(file.name)
                if (file.isFile) append(" · ${file.length()} байт")
                appendLine()
            }
        }.trim()
    }

    private suspend fun shareFile(path: String): String {
        val file = resolveSandboxFile(path, mustExist = true) ?: return "Ошибка: файл не найден или вне песочницы"
        if (!file.isFile) return "Ошибка: это не файл"
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase())
            ?: "application/octet-stream"
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, "Поделиться файлом")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) { context.startActivity(chooser) }
        return "Открыто меню «Поделиться» для ${file.name}"
    }

    private suspend fun sftpUpload(args: JSONObject): String {
        val id = args.optString("server_id")
        val server = store.loadServers().firstOrNull { it.id == id }
            ?: return "Ошибка: профиль id=$id не найден"
        val local = resolveSandboxFile(args.optString("local_path"), mustExist = true)
            ?: return "Ошибка: локальный файл не найден или вне песочницы"
        val remote = args.optString("remote_path")
        if (remote.isBlank()) return "Ошибка: нужен remote_path"
        withContext(Dispatchers.IO) { runInterruptible { SshRunner.sftpUpload(server, local, remote) } }
        return "Файл ${local.name} загружен на ${server.name}:$remote"
    }

    private suspend fun sftpDownload(args: JSONObject): String {
        val id = args.optString("server_id")
        val server = store.loadServers().firstOrNull { it.id == id }
            ?: return "Ошибка: профиль id=$id не найден"
        val remote = args.optString("remote_path")
        if (remote.isBlank()) return "Ошибка: нужен remote_path"
        val name = safeFileName(
            args.optString("file_name").ifBlank {
                remote.substringAfterLast('/').ifBlank { "download.bin" }
            }
        )
        val destination = File(generatedDir(), name)
        withContext(Dispatchers.IO) { runInterruptible { SshRunner.sftpDownload(server, remote, destination) } }
        return "Файл скачан: ${destination.absolutePath}\nРазмер: ${destination.length()} байт"
    }

    private suspend fun mcpExec(name: String, args: JSONObject): String {
        val pair = store.loadMcpServers()
            .filter { it.enabled }
            .firstNotNullOfOrNull { server ->
                server.tools.firstOrNull { it.exposedName == name }?.let { server to it }
            }
            ?: return "Ошибка: MCP-инструмент $name не найден или его сервер отключён"
        return withContext(Dispatchers.IO) {
            runCatching {
                McpClient.callTool(pair.first, pair.second.remoteName, args.toString())
            }.getOrElse {
                if (it is CancellationException) throw it
                "Ошибка MCP ${pair.first.name}: ${it.message ?: it.javaClass.simpleName}"
            }
        }
    }

    private suspend fun screenRead(): String {
        val service = ScreenAgentService.instance ?: return screenUnavailable()
        return withContext(Dispatchers.Main) { service.dumpScreen() }
    }

    private suspend fun screenClickText(text: String): String {
        val service = ScreenAgentService.instance ?: return screenUnavailable()
        if (text.isBlank()) return "Ошибка: пустой текст"
        return withContext(Dispatchers.Main) { service.clickText(text) }
    }

    private suspend fun screenTap(x: Double, y: Double): String {
        val service = ScreenAgentService.instance ?: return screenUnavailable()
        return withContext(Dispatchers.Main) { service.tap(x.toFloat(), y.toFloat()) }
    }

    private suspend fun screenSwipe(args: JSONObject): String {
        val service = ScreenAgentService.instance ?: return screenUnavailable()
        return withContext(Dispatchers.Main) {
            service.swipe(
                args.optDouble("x1", 0.0).toFloat(),
                args.optDouble("y1", 0.0).toFloat(),
                args.optDouble("x2", 0.0).toFloat(),
                args.optDouble("y2", 0.0).toFloat(),
                args.optLong("duration_ms", 300L)
            )
        }
    }

    private suspend fun screenType(text: String): String {
        val service = ScreenAgentService.instance ?: return screenUnavailable()
        if (text.isEmpty()) return "Ошибка: пустой текст"
        return withContext(Dispatchers.Main) { service.typeText(text) }
    }

    private suspend fun screenGlobal(action: String): String {
        val service = ScreenAgentService.instance ?: return screenUnavailable()
        return withContext(Dispatchers.Main) { service.globalAction(action) }
    }

    private suspend fun screenScreenshot(): String {
        val service = ScreenAgentService.instance ?: return screenUnavailable()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return "Скриншоты доступны на Android 11+. Используй screen_read для текста."
        }
        val path = withContext(Dispatchers.Main) { service.screenshot() }
        return path?.let { "Скриншот сохранён: $it" }
            ?: "Не удалось сделать скриншот. Проверь разрешение AccessibilityService."
    }

    private fun screenUnavailable(): String =
        "Ошибка: управление экраном выключено. Пользователь должен включить «Sornex: управление экраном» в Настройках → Доступность."

    private fun generatedDir(): File =
        File(context.filesDir, "generated").apply { mkdirs() }

    private fun safeFileName(raw: String): String =
        raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .take(120)

    private fun resolveSandboxFile(rawPath: String, mustExist: Boolean): File? {
        if (rawPath.isBlank()) return null
        val candidate = File(rawPath).let { file ->
            if (file.isAbsolute) file else File(generatedDir(), rawPath)
        }
        val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
        val roots = listOf(
            runCatching { context.filesDir.canonicalFile }.getOrNull(),
            runCatching { context.cacheDir.canonicalFile }.getOrNull()
        ).filterNotNull()
        val inside = roots.any { root ->
            canonical.path == root.path || canonical.path.startsWith(root.path + File.separator)
        }
        if (!inside) return null
        if (mustExist && !canonical.exists()) return null
        return canonical
    }

    private fun listApps(filter: String): String {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = context.packageManager.queryIntentActivities(intent, 0)
        val needle = filter.trim().lowercase()
        val rows = infos.asSequence()
            .map { info ->
                val label = info.loadLabel(context.packageManager).toString()
                val pkg = info.activityInfo.packageName
                label to pkg
            }
            .distinctBy { it.second }
            .filter { (label, pkg) ->
                needle.isEmpty() || label.lowercase().contains(needle) || pkg.lowercase().contains(needle)
            }
            .sortedBy { it.first.lowercase() }
            .take(200)
            .map { (label, pkg) -> "$label | $pkg" }
            .toList()
        return if (rows.isEmpty()) {
            "Приложения не найдены" + if (filter.isNotBlank()) " по фильтру «$filter»" else ""
        } else {
            rows.joinToString("\n")
        }
    }

    private suspend fun openApp(packageName: String): String {
        if (packageName.isBlank()) return "Ошибка: пустой package_name"
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return "Ошибка: приложение $packageName не найдено. Вызови phone_list_apps."
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) { context.startActivity(launchIntent) }
        return "Приложение $packageName открыто"
    }

    private suspend fun openUrl(url: String): String {
        if (url.isBlank()) return "Ошибка: пустой URL"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) { context.startActivity(intent) }
        return "Открыт URL: $url"
    }

    private suspend fun shareText(text: String): String {
        if (text.isBlank()) return "Ошибка: пустой текст"
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
        val chooser = Intent.createChooser(send, "Поделиться")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        withContext(Dispatchers.Main) { context.startActivity(chooser) }
        return "Открыто меню «Поделиться»"
    }

    private suspend fun showToast(text: String): String {
        if (text.isBlank()) return "Ошибка: пустой текст"
        withContext(Dispatchers.Main) {
            Toast.makeText(context, text.take(300), Toast.LENGTH_SHORT).show()
        }
        return "Сообщение показано"
    }

    private fun deviceInfo(): String {
        val metrics = context.resources.displayMetrics
        return buildString {
            appendLine("Модель: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Устройство: ${Build.DEVICE}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Экран: ${metrics.widthPixels}x${metrics.heightPixels}, ${metrics.densityDpi} dpi")
        }.trim()
    }

    private fun tool(
        name: String,
        description: String,
        properties: JSONObject = JSONObject(),
        required: List<String> = emptyList()
    ): JSONObject {
        val parameters = JSONObject()
            .put("type", "object")
            .put("properties", properties)
        if (required.isNotEmpty()) parameters.put("required", JSONArray(required))
        return JSONObject()
            .put("type", "function")
            .put(
                "function",
                JSONObject()
                    .put("name", name)
                    .put("description", description)
                    .put("parameters", parameters)
            )
    }

    private fun prop(type: String, description: String): JSONObject =
        JSONObject().put("type", type).put("description", description)

    private fun enumProp(values: List<String>, description: String): JSONObject =
        JSONObject()
            .put("type", "string")
            .put("description", description)
            .put("enum", JSONArray(values))
}
