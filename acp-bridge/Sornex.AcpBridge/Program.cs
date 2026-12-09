using System.Collections.Concurrent;
using System.Diagnostics;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

var token = Environment.GetEnvironmentVariable("SORNEX_ACP_TOKEN") ?? "";
var command = Environment.GetEnvironmentVariable("SORNEX_ACP_COMMAND") ?? "";
var argsJson = Environment.GetEnvironmentVariable("SORNEX_ACP_ARGS_JSON") ?? "[]";
var cwd = Environment.GetEnvironmentVariable("SORNEX_ACP_WORKDIR") ?? Environment.CurrentDirectory;
var listen = Environment.GetEnvironmentVariable("SORNEX_ACP_LISTEN") ?? "http://127.0.0.1:5188";
if (token.Length < 32 || string.IsNullOrWhiteSpace(command) || !Directory.Exists(cwd))
    throw new InvalidOperationException("Set SORNEX_ACP_TOKEN (at least 32 characters), SORNEX_ACP_COMMAND and a valid SORNEX_ACP_WORKDIR");
var arguments = JsonSerializer.Deserialize<string[]>(argsJson) ?? [];
var manager = new AcpManager(command, arguments, Path.GetFullPath(cwd));
var builder = WebApplication.CreateBuilder(args);
builder.WebHost.UseUrls(listen);
var app = builder.Build();
app.Use(async (context, next) => {
    context.Response.Headers["X-Content-Type-Options"] = "nosniff";
    context.Response.Headers["Cache-Control"] = "no-store";
    if (!context.Request.Path.StartsWithSegments("/v1")) {
        context.Response.StatusCode = 404;
        return;
    }
    var supplied = context.Request.Headers.Authorization.ToString();
    supplied = supplied.StartsWith("Bearer ", StringComparison.OrdinalIgnoreCase) ? supplied[7..] : "";
    var a = SHA256.HashData(Encoding.UTF8.GetBytes(supplied));
    var b = SHA256.HashData(Encoding.UTF8.GetBytes(token));
    if (supplied.Length > 256 || !CryptographicOperations.FixedTimeEquals(a, b)) {
        context.Response.StatusCode = 401;
        return;
    }
    await next();
});
app.MapGet("/v1/models", () => Results.Ok(new {
    @object = "list",
    data = new[] { new { id = "acp-agent", @object = "model", owned_by = "local-acp" } }
}));
app.MapPost("/v1/chat/completions", async (HttpContext context) => {
    if (context.Request.ContentLength is > 1_000_000) return Results.StatusCode(413);
    JsonNode? body;
    try { body = await JsonNode.ParseAsync(context.Request.Body, cancellationToken: context.RequestAborted); }
    catch (JsonException) { return Error(400, "Invalid JSON"); }
    if (body is null || body["model"]?.GetValue<string>() != "acp-agent")
        return Error(400, "Select acp-agent");
    var messages = body["messages"] as JsonArray;
    if (messages is null) return Error(400, "messages must be an array");
    var lastUser = messages.LastOrDefault(x => (string?)x?["role"] == "user");
    var prompt = lastUser?["content"] is JsonValue value && value.TryGetValue<string>(out var content)
        ? content : null;
    if (string.IsNullOrWhiteSpace(prompt)) return Error(400, "A text user message is required");
    var chatId = context.Request.Headers["X-Sornex-Session"].ToString().Trim();
    if (chatId.Length is < 1 or > 128 || chatId.Any(c => !char.IsAsciiLetterOrDigit(c) && c is not ('-' or '_')))
        return Error(400, "X-Sornex-Session must contain a chat identifier");
    try {
        var reply = await manager.PromptAsync(chatId, prompt, context.RequestAborted);
        return Results.Ok(new {
            id = "acp-" + Guid.NewGuid().ToString("N"),
            @object = "chat.completion",
            created = DateTimeOffset.UtcNow.ToUnixTimeSeconds(),
            model = "acp-agent",
            choices = new[] { new { index = 0, message = new { role = "assistant", content = reply }, finish_reason = "stop" } }
        });
    } catch (OperationCanceledException) when (context.RequestAborted.IsCancellationRequested) {
        return Results.Empty;
    } catch (Exception e) {
        return Error(502, "ACP agent: " + e.Message[..Math.Min(e.Message.Length, 250)]);
    }
});
app.Lifetime.ApplicationStopping.Register(manager.Dispose);
app.Run();

static IResult Error(int status, string message) => Results.Json(new { error = new { message } }, statusCode: status);

sealed class AcpManager(string command, string[] args, string cwd) : IDisposable
{
    private readonly ConcurrentDictionary<string, AcpProcess> processes = new();
    private readonly SemaphoreSlim creation = new(1, 1);

    public async Task<string> PromptAsync(string chatId, string prompt, CancellationToken cancellation)
    {
        await creation.WaitAsync(cancellation);
        AcpProcess process;
        try {
            foreach (var (key, value) in processes) {
                if (DateTimeOffset.UtcNow - value.LastUsed > TimeSpan.FromMinutes(30) &&
                    processes.TryRemove(key, out var expired)) expired.Dispose();
            }
            if (!processes.TryGetValue(chatId, out process!)) {
                if (processes.Count >= 4) throw new InvalidOperationException("Maximum four active ACP chats; wait 30 minutes or restart bridge");
                process = await AcpProcess.CreateAsync(command, args, cwd, cancellation);
                processes[chatId] = process;
            }
        } finally { creation.Release(); }
        try { return await process.PromptAsync(prompt, cancellation); }
        catch {
            if (processes.TryRemove(chatId, out var broken)) broken.Dispose();
            throw;
        }
    }

    public void Dispose()
    {
        foreach (var value in processes.Values) value.Dispose();
        creation.Dispose();
    }
}

sealed class AcpProcess : IDisposable
{
    private readonly Process process;
    private readonly ConcurrentDictionary<long, TaskCompletionSource<JsonNode?>> pending = new();
    private readonly SemaphoreSlim writeGate = new(1, 1);
    private readonly SemaphoreSlim promptGate = new(1, 1);
    private readonly StringBuilder answer = new();
    private readonly CancellationTokenSource lifetime = new();
    private long nextId;
    private string sessionId = "";
    private bool collecting;
    public DateTimeOffset LastUsed { get; private set; } = DateTimeOffset.UtcNow;

    private AcpProcess(Process process)
    {
        this.process = process;
        _ = ReadAsync();
        _ = Task.Run(async () => {
            try { await process.StandardError.ReadToEndAsync(lifetime.Token); }
            catch (OperationCanceledException) { }
        });
    }

    public static async Task<AcpProcess> CreateAsync(string command, string[] args,
        string cwd, CancellationToken cancellation)
    {
        var info = new ProcessStartInfo(command) {
            WorkingDirectory = cwd,
            RedirectStandardInput = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            StandardOutputEncoding = Encoding.UTF8,
            StandardErrorEncoding = Encoding.UTF8,
            UseShellExecute = false,
            CreateNoWindow = true
        };
        foreach (var arg in args) info.ArgumentList.Add(arg);
        var child = Process.Start(info) ?? throw new InvalidOperationException("Could not start ACP agent");
        var instance = new AcpProcess(child);
        try {
            var init = await instance.RequestAsync("initialize", new {
                protocolVersion = 1,
                clientCapabilities = new { },
                clientInfo = new { name = "Sornex ACP Bridge", version = "1.0" }
            }, cancellation);
            if ((int?)init?["protocolVersion"] != 1)
                throw new InvalidOperationException("Agent does not support ACP v1");
            var session = await instance.RequestAsync("session/new", new { cwd, mcpServers = Array.Empty<object>() }, cancellation);
            instance.sessionId = (string?)session?["sessionId"] ?? throw new InvalidOperationException("Agent did not return sessionId");
            return instance;
        } catch { instance.Dispose(); throw; }
    }

    public async Task<string> PromptAsync(string prompt, CancellationToken cancellation)
    {
        await promptGate.WaitAsync(cancellation);
        try {
            LastUsed = DateTimeOffset.UtcNow;
            answer.Clear();
            collecting = true;
            using var timeout = CancellationTokenSource.CreateLinkedTokenSource(cancellation, lifetime.Token);
            timeout.CancelAfter(TimeSpan.FromMinutes(5));
            try {
                await RequestAsync("session/prompt", new {
                    sessionId,
                    prompt = new[] { new { type = "text", text = prompt } }
                }, timeout.Token);
            } catch (OperationCanceledException) {
                await SendAsync(new { jsonrpc = "2.0", method = "session/cancel", @params = new { sessionId } }, CancellationToken.None);
                throw;
            } finally { collecting = false; }
            return answer.Length == 0 ? "Агент не прислал текстовый ответ." : answer.ToString();
        } finally { promptGate.Release(); }
    }

    private async Task<JsonNode?> RequestAsync(string method, object parameters, CancellationToken cancellation)
    {
        var id = Interlocked.Increment(ref nextId);
        var completion = new TaskCompletionSource<JsonNode?>(TaskCreationOptions.RunContinuationsAsynchronously);
        pending[id] = completion;
        try {
            await SendAsync(new { jsonrpc = "2.0", id, method, @params = parameters }, cancellation);
            return await completion.Task.WaitAsync(cancellation);
        } finally { pending.TryRemove(id, out _); }
    }

    private async Task SendAsync(object message, CancellationToken cancellation)
    {
        await writeGate.WaitAsync(cancellation);
        try {
            await process.StandardInput.WriteLineAsync(JsonSerializer.Serialize(message).AsMemory(), cancellation);
            await process.StandardInput.FlushAsync(cancellation);
        } finally { writeGate.Release(); }
    }

    private async Task ReadAsync()
    {
        try {
            while (await process.StandardOutput.ReadLineAsync(lifetime.Token) is { } line) {
                JsonNode? message;
                try { message = JsonNode.Parse(line); } catch (JsonException) { continue; }
                if (message is null) continue;
                if (message["method"] is JsonValue methodValue) {
                    var method = methodValue.GetValue<string>();
                    if (method == "session/update") {
                        var update = message["params"]?["update"];
                        if (collecting && (string?)message["params"]?["sessionId"] == sessionId &&
                            (string?)update?["sessionUpdate"] == "agent_message_chunk" &&
                            update?["content"]?["text"] is JsonValue textValue &&
                            textValue.TryGetValue<string>(out var chunk) && answer.Length < 100_000)
                            answer.Append(chunk);
                    } else if (message["id"] is not null) {
                        var requestId = message["id"]!.DeepClone();
                        var response = method == "session/request_permission"
                            ? new JsonObject { ["jsonrpc"] = "2.0", ["id"] = requestId,
                                ["result"] = new JsonObject { ["outcome"] = new JsonObject { ["outcome"] = "cancelled" } } }
                            : new JsonObject { ["jsonrpc"] = "2.0", ["id"] = requestId,
                                ["error"] = new JsonObject { ["code"] = -32601, ["message"] = "Client capability unavailable" } };
                        await SendAsync(response, lifetime.Token);
                    }
                } else if (message["id"] is JsonValue idValue && idValue.TryGetValue<long>(out var id) &&
                    pending.TryRemove(id, out var completion)) {
                    if (message["error"] is JsonNode error)
                        completion.TrySetException(new InvalidOperationException((string?)error["message"] ?? "ACP request failed"));
                    else completion.TrySetResult(message["result"]?.DeepClone());
                }
            }
            throw new IOException("ACP agent disconnected");
        } catch (Exception error) {
            foreach (var item in pending.Values) item.TrySetException(error);
        }
    }

    public void Dispose()
    {
        lifetime.Cancel();
        if (!process.HasExited) process.Kill(entireProcessTree: true);
        process.Dispose();
        lifetime.Dispose();
    }
}
