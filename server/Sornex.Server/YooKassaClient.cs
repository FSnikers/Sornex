using System.Globalization;
using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;

namespace Sornex.Server;

public sealed record YooPayment(string Id, string OrderId, string Status, bool Paid,
    int AmountKopecks, string Currency, int RefundedKopecks, string? ConfirmationUrl);

public sealed class YooKassaClient(ServerOptions options, HttpClient http)
{
    public async Task<YooPayment> CreateAsync(Purchase order, string email, CancellationToken cancellation)
    {
        if (!options.YooEnabled) throw new InvalidOperationException("YooKassa is not configured");
        var value = Money(order.AmountMinor);
        var body = new {
            amount = new { value, currency = "RUB" },
            capture = true,
            confirmation = new {
                type = "redirect",
                return_url = options.PublicUrl.TrimEnd('/') + "/payment/return?order=" + order.Id
            },
            description = "Sornex Pro",
            metadata = new { order_id = order.Id },
            receipt = new {
                customer = new { email },
                items = new[] { new {
                    description = "Sornex Pro",
                    quantity = "1.00",
                    amount = new { value, currency = "RUB" },
                    vat_code = options.YooVatCode,
                    payment_subject = "service",
                    payment_mode = "full_payment"
                } }
            }
        };
        using var request = NewRequest(HttpMethod.Post, "https://api.yookassa.ru/v3/payments");
        request.Headers.Add("Idempotence-Key", order.Id);
        request.Content = new StringContent(JsonSerializer.Serialize(body), Encoding.UTF8, "application/json");
        using var response = await http.SendAsync(request, cancellation);
        if (!response.IsSuccessStatusCode) throw new HttpRequestException(
            $"YooKassa checkout failed: {(int)response.StatusCode}");
        return Parse(await response.Content.ReadAsStringAsync(cancellation));
    }

    public async Task<YooPayment> GetAsync(string paymentId, CancellationToken cancellation)
    {
        if (!options.YooEnabled || paymentId.Length is < 8 or > 80 ||
            paymentId.Any(c => !char.IsAsciiLetterOrDigit(c) && c != '-'))
            throw new ArgumentException("Invalid payment identifier", nameof(paymentId));
        using var request = NewRequest(HttpMethod.Get,
            "https://api.yookassa.ru/v3/payments/" + paymentId);
        using var response = await http.SendAsync(request, cancellation);
        if (!response.IsSuccessStatusCode) throw new HttpRequestException(
            $"YooKassa status failed: {(int)response.StatusCode}");
        return Parse(await response.Content.ReadAsStringAsync(cancellation));
    }

    private HttpRequestMessage NewRequest(HttpMethod method, string url)
    {
        var request = new HttpRequestMessage(method, url);
        var raw = Convert.ToBase64String(Encoding.UTF8.GetBytes(
            options.YooShopId + ":" + options.YooSecretKey));
        request.Headers.Authorization = new AuthenticationHeaderValue("Basic", raw);
        return request;
    }

    private static YooPayment Parse(string body)
    {
        using var document = JsonDocument.Parse(body);
        var root = document.RootElement;
        var metadata = root.GetProperty("metadata");
        var amount = root.GetProperty("amount");
        var refunded = root.TryGetProperty("refunded_amount", out var amountRefunded)
            ? ParseMoney(amountRefunded.GetProperty("value").GetString()) : 0;
        var confirmationUrl = root.TryGetProperty("confirmation", out var confirmation) &&
            confirmation.TryGetProperty("confirmation_url", out var link)
            ? link.GetString() : null;
        return new YooPayment(
            root.GetProperty("id").GetString()!,
            metadata.GetProperty("order_id").GetString()!,
            root.GetProperty("status").GetString()!,
            root.GetProperty("paid").GetBoolean(),
            ParseMoney(amount.GetProperty("value").GetString()),
            amount.GetProperty("currency").GetString()!,
            refunded,
            confirmationUrl);
    }

    public static string Money(int kopecks) => (kopecks / 100m)
        .ToString("0.00", CultureInfo.InvariantCulture);
    private static int ParseMoney(string? value) => checked((int)(decimal.Parse(
        value ?? "0", CultureInfo.InvariantCulture) * 100m));
}
