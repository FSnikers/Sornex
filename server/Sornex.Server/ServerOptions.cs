namespace Sornex.Server;

public sealed class ServerOptions
{
    public string DatabasePath { get; init; } = Environment.GetEnvironmentVariable("SORNEX_DB_PATH")
        ?? Path.Combine(AppContext.BaseDirectory, "data", "sornex.sqlite");
    public string PublicUrl { get; init; } = Environment.GetEnvironmentVariable("SORNEX_PUBLIC_URL")
        ?? "http://localhost:5000";
    public string PlayPackage { get; init; } = Environment.GetEnvironmentVariable("SORNEX_PLAY_PACKAGE")
        ?? "dev.phoneagent";
    public string PlayProductId { get; init; } = Environment.GetEnvironmentVariable("SORNEX_PLAY_PRODUCT_ID")
        ?? "";
    public string GoogleServiceAccountPath { get; init; } = Environment.GetEnvironmentVariable("SORNEX_GOOGLE_SERVICE_ACCOUNT_PATH")
        ?? "";
    public string YooShopId { get; init; } = Environment.GetEnvironmentVariable("SORNEX_YOO_SHOP_ID")
        ?? "";
    public string YooSecretKey { get; init; } = Environment.GetEnvironmentVariable("SORNEX_YOO_SECRET_KEY")
        ?? "";
    public int YooAmountKopecks { get; init; } = int.TryParse(
        Environment.GetEnvironmentVariable("SORNEX_YOO_AMOUNT_KOPECKS"), out var amount) ? amount : 0;
    public int YooVatCode { get; init; } = int.TryParse(
        Environment.GetEnvironmentVariable("SORNEX_YOO_VAT_CODE"), out var code) ? code : 0;
    public string AdminToken { get; init; } = Environment.GetEnvironmentVariable("SORNEX_ADMIN_TOKEN")
        ?? "";

    public bool PlayEnabled => !string.IsNullOrWhiteSpace(PlayProductId) &&
        File.Exists(GoogleServiceAccountPath);
    public bool YooEnabled => !string.IsNullOrWhiteSpace(YooShopId) &&
        !string.IsNullOrWhiteSpace(YooSecretKey) && YooAmountKopecks > 0 &&
        YooVatCode is >= 1 and <= 6 &&
        PublicUrl.StartsWith("https://", StringComparison.OrdinalIgnoreCase);
}
