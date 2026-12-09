using System.Text.Json;
using System.Threading.RateLimiting;
using System.Net;
using Microsoft.AspNetCore.HttpOverrides;
using Microsoft.AspNetCore.RateLimiting;
using Sornex.Server;

var builder = WebApplication.CreateBuilder(args);
builder.Services.Configure<ForwardedHeadersOptions>(forwarded => {
    forwarded.ForwardedHeaders = ForwardedHeaders.XForwardedFor | ForwardedHeaders.XForwardedProto;
    forwarded.KnownProxies.Add(IPAddress.Parse("10.10.10.100"));
    forwarded.ForwardLimit = 1;
});
var options = new ServerOptions();
builder.Services.AddSingleton(options);
builder.Services.AddSingleton<PurchaseStore>();
builder.Services.AddHttpClient<GooglePlayClient>(client => client.Timeout = TimeSpan.FromSeconds(35));
builder.Services.AddHttpClient<YooKassaClient>(client => client.Timeout = TimeSpan.FromSeconds(35));
builder.Services.AddHostedService<PlayVoidWorker>();
builder.Services.AddRateLimiter(limits => {
    limits.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
    limits.AddPolicy("register", context => RateLimitPartition.GetFixedWindowLimiter(
        context.Connection.RemoteIpAddress?.ToString() ?? "unknown",
        _ => new FixedWindowRateLimiterOptions {
            PermitLimit = 20, Window = TimeSpan.FromHours(1), QueueLimit = 0
        }));
    limits.AddPolicy("payments", context => RateLimitPartition.GetFixedWindowLimiter(
        context.Connection.RemoteIpAddress?.ToString() ?? "unknown",
        _ => new FixedWindowRateLimiterOptions {
            PermitLimit = 40, Window = TimeSpan.FromMinutes(1), QueueLimit = 0
        }));
});

var app = builder.Build();
app.UseForwardedHeaders();
app.Use(async (context, next) => {
    context.Response.Headers["X-Content-Type-Options"] = "nosniff";
    context.Response.Headers["Referrer-Policy"] = "strict-origin-when-cross-origin";
    context.Response.Headers["Content-Security-Policy"] =
        "default-src 'self'; img-src 'self' data:; style-src 'self'; script-src 'self'; " +
        "connect-src 'self'; font-src 'self'; object-src 'none'; frame-ancestors 'none'";
    await next();
});
app.UseRateLimiter();
app.UseDefaultFiles();
app.UseStaticFiles();

app.MapGet("/api/healthz", () => Results.Ok(new { status = "ok", service = "sornex" }));
app.MapGet("/api/v1/config", (ServerOptions settings) => Results.Ok(new {
    playBilling = settings.PlayEnabled,
    externalCheckout = settings.YooEnabled,
    externalCheckoutAmountKopecks = settings.YooEnabled ? settings.YooAmountKopecks : (int?)null,
    currency = settings.YooEnabled ? "RUB" : null
}));

app.MapPost("/api/v1/installations", (PurchaseStore store) => Results.Ok(store.Register()))
    .RequireRateLimiting("register");

app.MapGet("/api/v1/entitlement", (HttpContext context, PurchaseStore store) => {
    var install = Authenticate(context, store);
    return install is null ? Results.Unauthorized() : Results.Ok(store.GetEntitlement(install));
});

app.MapPost("/api/v1/play/verify", async (HttpContext context, PlayTokenRequest request,
    PurchaseStore store, ServerOptions settings, GooglePlayClient play) => {
    var install = Authenticate(context, store);
    if (install is null) return Results.Unauthorized();
    if (!settings.PlayEnabled) return Results.StatusCode(StatusCodes.Status503ServiceUnavailable);
    if (string.IsNullOrWhiteSpace(request.PurchaseToken) || request.PurchaseToken.Length > 2048)
        return Results.BadRequest(new { error = "invalid_purchase_token" });
    try {
        var result = await play.VerifyAsync(request.PurchaseToken, context.RequestAborted);
        if (!result.Purchased) return Results.BadRequest(new { error = "purchase_not_active" });
        if (!result.Acknowledged) await play.AcknowledgeAsync(request.PurchaseToken, context.RequestAborted);
        store.GrantPlay(install, request.PurchaseToken, result.OrderId);
        return Results.Ok(store.GetEntitlement(install));
    } catch (InvalidOperationException) {
        return Results.BadRequest(new { error = "purchase_voided" });
    } catch (HttpRequestException) {
        return Results.StatusCode(StatusCodes.Status502BadGateway);
    }
}).RequireRateLimiting("payments");

app.MapPost("/api/v1/yoo/checkout", async (HttpContext context, CheckoutRequest request,
    PurchaseStore store, ServerOptions settings, YooKassaClient yoo) => {
    var install = Authenticate(context, store);
    if (install is null) return Results.Unauthorized();
    if (!settings.YooEnabled) return Results.StatusCode(StatusCodes.Status503ServiceUnavailable);
    if (request.Email is null || request.Email.Length > 254 || !request.Email.Contains('@'))
        return Results.BadRequest(new { error = "valid_email_required" });
    if (store.GetEntitlement(install).Active) return Results.Conflict(new { error = "already_pro" });
    var order = store.CreateYooOrder(install, settings.YooAmountKopecks);
    try {
        var payment = await yoo.CreateAsync(order, request.Email.Trim(), context.RequestAborted);
        if (!Matches(order, payment) || payment.ConfirmationUrl is null ||
            !payment.ConfirmationUrl.StartsWith("https://", StringComparison.OrdinalIgnoreCase))
            return Results.StatusCode(StatusCodes.Status502BadGateway);
        store.SetYooState(order.Id, payment.Id, "pending");
        return Results.Ok(new { orderId = order.Id, confirmationUrl = payment.ConfirmationUrl });
    } catch (HttpRequestException) {
        return Results.StatusCode(StatusCodes.Status502BadGateway);
    }
}).RequireRateLimiting("payments");

app.MapGet("/api/v1/yoo/orders/{orderId}", async (HttpContext context, string orderId,
    PurchaseStore store, YooKassaClient yoo) => {
    var install = Authenticate(context, store);
    if (install is null) return Results.Unauthorized();
    var order = store.GetOrder(orderId);
    if (order is null || order.Provider != "yookassa" || order.InstallationId != install)
        return Results.NotFound();
    if (order.ProviderRef is not null && order.Status is "pending" or "paid") {
        try {
            var payment = await yoo.GetAsync(order.ProviderRef, context.RequestAborted);
            ApplyYooStatus(store, order, payment);
            order = store.GetOrder(orderId)!;
        } catch (HttpRequestException) {
            return Results.StatusCode(StatusCodes.Status502BadGateway);
        }
    }
    return Results.Ok(new { status = order.Status, entitlement = store.GetEntitlement(install) });
}).RequireRateLimiting("payments");

app.MapPost("/api/v1/yoo/webhook", async (HttpContext context, PurchaseStore store,
    ServerOptions settings, YooKassaClient yoo) => {
    if (!settings.YooEnabled) return Results.NotFound();
    if (context.Request.ContentLength is > 8192) return Results.StatusCode(413);
    var requestLimit = context.Features.Get<Microsoft.AspNetCore.Http.Features.IHttpMaxRequestBodySizeFeature>();
    if (requestLimit is { IsReadOnly: false }) requestLimit.MaxRequestBodySize = 8192;
    try {
        using var notification = await JsonDocument.ParseAsync(context.Request.Body,
            cancellationToken: context.RequestAborted);
        var root = notification.RootElement;
        var eventName = root.GetProperty("event").GetString() ?? "";
        var subject = root.GetProperty("object");
        var paymentId = eventName.StartsWith("refund.", StringComparison.Ordinal)
            ? subject.GetProperty("payment_id").GetString()
            : subject.GetProperty("id").GetString();
        if (string.IsNullOrWhiteSpace(paymentId)) return Results.BadRequest();
        // YooKassa notifications have no shared signature. Re-read via authenticated API.
        var payment = await yoo.GetAsync(paymentId, context.RequestAborted);
        var order = store.GetYooByPaymentId(payment.Id) ?? store.GetOrder(payment.OrderId);
        if (order is null || !Matches(order, payment)) return Results.Ok();
        ApplyYooStatus(store, order, payment);
        return Results.Ok();
    } catch (JsonException) {
        return Results.BadRequest();
    } catch (BadHttpRequestException error) when (error.StatusCode == 413) {
        return Results.StatusCode(413);
    } catch (HttpRequestException) {
        return Results.StatusCode(StatusCodes.Status502BadGateway);
    }
}).RequireRateLimiting("payments");

app.MapGet("/payment/return", () => Results.Redirect("/?payment=return"));
app.Run();

static string? Authenticate(HttpContext context, PurchaseStore store)
{
    var value = context.Request.Headers.Authorization.ToString();
    return value.StartsWith("Bearer ", StringComparison.OrdinalIgnoreCase)
        ? store.Authenticate(value[7..].Trim()) : null;
}

static bool Matches(Purchase order, YooPayment payment) =>
    order.Provider == "yookassa" && order.Id == payment.OrderId &&
    (order.ProviderRef is null || order.ProviderRef == payment.Id) &&
    order.AmountMinor == payment.AmountKopecks && order.Currency == payment.Currency;

static void ApplyYooStatus(PurchaseStore store, Purchase order, YooPayment payment)
{
    if (!Matches(order, payment)) return;
    var state = payment.RefundedKopecks >= order.AmountMinor ? "refunded"
        : payment.Status == "succeeded" && payment.Paid ? "paid"
        : payment.Status == "canceled" ? "cancelled" : "pending";
    if (order.Status != state) store.SetYooState(order.Id, payment.Id, state);
}

public sealed record PlayTokenRequest(string PurchaseToken);
public sealed record CheckoutRequest(string? Email);
