using System.Net.Http.Headers;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace Sornex.Server;

public sealed record PlayVerification(bool Purchased, string? OrderId, bool Acknowledged);

public sealed class GooglePlayClient(ServerOptions options, HttpClient http)
{
    private string? cachedToken;
    private DateTimeOffset tokenExpiry;
    private readonly SemaphoreSlim tokenGate = new(1, 1);

    public async Task<PlayVerification> VerifyAsync(string purchaseToken, CancellationToken cancellation)
    {
        if (!options.PlayEnabled) throw new InvalidOperationException("Play Billing is not configured");
        var url = ProductUrl(purchaseToken);
        using var response = await SendAsync(HttpMethod.Get, url, null, cancellation);
        if (!response.IsSuccessStatusCode) throw new HttpRequestException(
            $"Google Play verification failed: {(int)response.StatusCode}");
        using var document = JsonDocument.Parse(await response.Content.ReadAsStringAsync(cancellation));
        var root = document.RootElement;
        var purchased = root.TryGetProperty("purchaseState", out var state) && state.GetInt32() == 0;
        var orderId = root.TryGetProperty("orderId", out var order) ? order.GetString() : null;
        var acknowledged = root.TryGetProperty("acknowledgementState", out var ack) && ack.GetInt32() == 1;
        return new PlayVerification(purchased, orderId, acknowledged);
    }

    public async Task AcknowledgeAsync(string purchaseToken, CancellationToken cancellation)
    {
        using var response = await SendAsync(HttpMethod.Post, ProductUrl(purchaseToken) + ":acknowledge",
            new StringContent("{}", Encoding.UTF8, "application/json"), cancellation);
        if (!response.IsSuccessStatusCode) throw new HttpRequestException(
            $"Google Play acknowledgement failed: {(int)response.StatusCode}");
    }

    public async Task<int> ReconcileVoidsAsync(PurchaseStore store, CancellationToken cancellation)
    {
        if (!options.PlayEnabled) return 0;
        var revoked = 0;
        string? continuation = null;
        do {
            var url = $"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{Uri.EscapeDataString(options.PlayPackage)}/purchases/voidedpurchases?maxResults=1000";
            if (!string.IsNullOrWhiteSpace(continuation))
                url += "&token=" + Uri.EscapeDataString(continuation);
            using var response = await SendAsync(HttpMethod.Get, url, null, cancellation);
            if (!response.IsSuccessStatusCode) throw new HttpRequestException(
                $"Google Play voided purchases failed: {(int)response.StatusCode}");
            using var document = JsonDocument.Parse(await response.Content.ReadAsStringAsync(cancellation));
            var root = document.RootElement;
            if (root.TryGetProperty("voidedPurchases", out var purchases)) {
                foreach (var item in purchases.EnumerateArray()) {
                    if (item.TryGetProperty("purchaseToken", out var token) &&
                        !string.IsNullOrWhiteSpace(token.GetString()))
                        revoked += store.RevokePlay(token.GetString()!);
                }
            }
            continuation = root.TryGetProperty("tokenPagination", out var pagination) &&
                pagination.TryGetProperty("nextPageToken", out var next)
                ? next.GetString() : null;
        } while (!string.IsNullOrWhiteSpace(continuation));
        return revoked;
    }

    private string ProductUrl(string token) =>
        $"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{Uri.EscapeDataString(options.PlayPackage)}/purchases/products/{Uri.EscapeDataString(options.PlayProductId)}/tokens/{Uri.EscapeDataString(token)}";

    private async Task<HttpResponseMessage> SendAsync(HttpMethod method, string url,
        HttpContent? content, CancellationToken cancellation)
    {
        using var request = new HttpRequestMessage(method, url) { Content = content };
        request.Headers.Authorization = new AuthenticationHeaderValue("Bearer", await AccessTokenAsync(cancellation));
        return await http.SendAsync(request, cancellation);
    }

    private async Task<string> AccessTokenAsync(CancellationToken cancellation)
    {
        if (cachedToken is not null && tokenExpiry > DateTimeOffset.UtcNow.AddMinutes(2))
            return cachedToken;
        await tokenGate.WaitAsync(cancellation);
        try {
            if (cachedToken is not null && tokenExpiry > DateTimeOffset.UtcNow.AddMinutes(2))
                return cachedToken;
            using var account = JsonDocument.Parse(await File.ReadAllTextAsync(
                options.GoogleServiceAccountPath, cancellation));
            var root = account.RootElement;
            var email = root.GetProperty("client_email").GetString()!;
            var key = root.GetProperty("private_key").GetString()!;
            var tokenUri = root.GetProperty("token_uri").GetString()!;
            if (!Uri.TryCreate(tokenUri, UriKind.Absolute, out var parsed) ||
                parsed.Scheme != Uri.UriSchemeHttps || parsed.Host != "oauth2.googleapis.com")
                throw new InvalidOperationException("Unexpected service account token endpoint");
            var now = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
            var header = Base64Url(JsonSerializer.SerializeToUtf8Bytes(new { alg = "RS256", typ = "JWT" }));
            var claims = Base64Url(JsonSerializer.SerializeToUtf8Bytes(new Dictionary<string, object> {
                ["iss"] = email,
                ["scope"] = "https://www.googleapis.com/auth/androidpublisher",
                ["aud"] = tokenUri,
                ["iat"] = now,
                ["exp"] = now + 3600
            }));
            var unsigned = header + "." + claims;
            using var rsa = RSA.Create();
            rsa.ImportFromPem(key);
            var signature = Base64Url(rsa.SignData(Encoding.ASCII.GetBytes(unsigned),
                HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1));
            using var body = new FormUrlEncodedContent(new Dictionary<string, string> {
                ["grant_type"] = "urn:ietf:params:oauth:grant-type:jwt-bearer",
                ["assertion"] = unsigned + "." + signature
            });
            using var response = await http.PostAsync(tokenUri, body, cancellation);
            if (!response.IsSuccessStatusCode) throw new HttpRequestException(
                $"Google OAuth failed: {(int)response.StatusCode}");
            using var document = JsonDocument.Parse(await response.Content.ReadAsStringAsync(cancellation));
            cachedToken = document.RootElement.GetProperty("access_token").GetString()!;
            var expires = document.RootElement.GetProperty("expires_in").GetInt32();
            tokenExpiry = DateTimeOffset.UtcNow.AddSeconds(expires);
            return cachedToken;
        } finally {
            tokenGate.Release();
        }
    }

    private static string Base64Url(byte[] bytes) => Convert.ToBase64String(bytes)
        .TrimEnd('=').Replace('+', '-').Replace('/', '_');
}

public sealed class PlayVoidWorker(GooglePlayClient play, PurchaseStore store,
    ILogger<PlayVoidWorker> log) : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        using var timer = new PeriodicTimer(TimeSpan.FromHours(1));
        try {
            do {
                try {
                    var count = await play.ReconcileVoidsAsync(store, stoppingToken);
                    if (count > 0) log.LogInformation("Revoked {Count} voided Play purchases", count);
                } catch (Exception error) when (!stoppingToken.IsCancellationRequested) {
                    log.LogWarning("Play void reconciliation failed: {Message}", error.Message);
                }
            } while (await timer.WaitForNextTickAsync(stoppingToken));
        } catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested) { }
    }
}
