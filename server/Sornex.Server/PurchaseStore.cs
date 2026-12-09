using System.Security.Cryptography;
using System.Text;
using Microsoft.Data.Sqlite;

namespace Sornex.Server;

public sealed record Installation(string Id, string Token);
public sealed record Purchase(string Id, string InstallationId, string Provider, string? ProviderRef,
    string? TokenHash, string Status, int AmountMinor, string Currency);
public sealed record Entitlement(bool Active, string? Source);

public sealed class PurchaseStore
{
    private readonly string connectionString;
    private readonly object writeGate = new();

    public PurchaseStore(ServerOptions options)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(Path.GetFullPath(options.DatabasePath))!);
        connectionString = new SqliteConnectionStringBuilder {
            DataSource = options.DatabasePath,
            Mode = SqliteOpenMode.ReadWriteCreate,
            Cache = SqliteCacheMode.Shared
        }.ToString();
        using var connection = Open();
        using var command = connection.CreateCommand();
        command.CommandText = """
            PRAGMA journal_mode=WAL;
            CREATE TABLE IF NOT EXISTS installations (
                id TEXT PRIMARY KEY,
                token_hash TEXT NOT NULL UNIQUE,
                created_at TEXT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS purchases (
                id TEXT PRIMARY KEY,
                installation_id TEXT NOT NULL REFERENCES installations(id),
                provider TEXT NOT NULL,
                provider_ref TEXT,
                token_hash TEXT,
                status TEXT NOT NULL,
                amount_minor INTEGER NOT NULL,
                currency TEXT NOT NULL,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            );
            CREATE UNIQUE INDEX IF NOT EXISTS purchases_provider_ref
                ON purchases(provider, provider_ref) WHERE provider_ref IS NOT NULL;
            CREATE UNIQUE INDEX IF NOT EXISTS purchases_token_hash
                ON purchases(token_hash) WHERE token_hash IS NOT NULL;
            CREATE INDEX IF NOT EXISTS purchases_install_status
                ON purchases(installation_id, status);
            """;
        command.ExecuteNonQuery();
    }

    public Installation Register()
    {
        var id = Guid.NewGuid().ToString("N");
        var token = "snx_" + Convert.ToHexString(RandomNumberGenerator.GetBytes(32)).ToLowerInvariant();
        lock (writeGate) {
            using var connection = Open();
            using var command = connection.CreateCommand();
            command.CommandText = "INSERT INTO installations VALUES ($id,$hash,$now)";
            command.Parameters.AddWithValue("$id", id);
            command.Parameters.AddWithValue("$hash", Hash(token));
            command.Parameters.AddWithValue("$now", DateTimeOffset.UtcNow.ToString("O"));
            command.ExecuteNonQuery();
        }
        return new Installation(id, token);
    }

    public string? Authenticate(string? bearer)
    {
        if (string.IsNullOrWhiteSpace(bearer) || bearer.Length > 256) return null;
        using var connection = Open();
        using var command = connection.CreateCommand();
        command.CommandText = "SELECT id FROM installations WHERE token_hash=$hash";
        command.Parameters.AddWithValue("$hash", Hash(bearer));
        return command.ExecuteScalar() as string;
    }

    public Entitlement GetEntitlement(string installationId)
    {
        using var connection = Open();
        using var command = connection.CreateCommand();
        command.CommandText = """
            SELECT provider FROM purchases
            WHERE installation_id=$install AND status='paid'
            ORDER BY updated_at DESC LIMIT 1
            """;
        command.Parameters.AddWithValue("$install", installationId);
        var provider = command.ExecuteScalar() as string;
        return new Entitlement(provider is not null, provider);
    }

    public Purchase CreateYooOrder(string installationId, int amountKopecks)
    {
        var order = new Purchase(Guid.NewGuid().ToString("N"), installationId, "yookassa",
            null, null, "pending", amountKopecks, "RUB");
        lock (writeGate) {
            using var connection = Open();
            using var command = connection.CreateCommand();
            command.CommandText = """
                INSERT INTO purchases VALUES
                    ($id,$install,$provider,NULL,NULL,$status,$amount,$currency,$now,$now)
                """;
            command.Parameters.AddWithValue("$id", order.Id);
            command.Parameters.AddWithValue("$install", order.InstallationId);
            command.Parameters.AddWithValue("$provider", order.Provider);
            command.Parameters.AddWithValue("$status", order.Status);
            command.Parameters.AddWithValue("$amount", order.AmountMinor);
            command.Parameters.AddWithValue("$currency", order.Currency);
            command.Parameters.AddWithValue("$now", DateTimeOffset.UtcNow.ToString("O"));
            command.ExecuteNonQuery();
        }
        return order;
    }

    public Purchase? GetOrder(string id)
    {
        using var connection = Open();
        using var command = connection.CreateCommand();
        command.CommandText = "SELECT id,installation_id,provider,provider_ref,token_hash,status,amount_minor,currency FROM purchases WHERE id=$id";
        command.Parameters.AddWithValue("$id", id);
        using var reader = command.ExecuteReader();
        return reader.Read() ? ReadPurchase(reader) : null;
    }

    public Purchase? GetYooByPaymentId(string paymentId)
    {
        using var connection = Open();
        using var command = connection.CreateCommand();
        command.CommandText = "SELECT id,installation_id,provider,provider_ref,token_hash,status,amount_minor,currency FROM purchases WHERE provider='yookassa' AND provider_ref=$ref";
        command.Parameters.AddWithValue("$ref", paymentId);
        using var reader = command.ExecuteReader();
        return reader.Read() ? ReadPurchase(reader) : null;
    }

    public void SetYooState(string orderId, string paymentId, string state)
    {
        if (state is not ("pending" or "paid" or "refunded" or "cancelled"))
            throw new ArgumentOutOfRangeException(nameof(state));
        lock (writeGate) {
            using var connection = Open();
            using var command = connection.CreateCommand();
            command.CommandText = """
                UPDATE purchases SET provider_ref=$ref,status=$state,updated_at=$now
                WHERE id=$id AND provider='yookassa'
                AND (provider_ref IS NULL OR provider_ref=$ref)
                AND (
                    (status='pending' AND $state IN ('pending','paid','cancelled','refunded')) OR
                    (status='paid' AND $state IN ('paid','refunded')) OR
                    (status='cancelled' AND $state='cancelled') OR
                    (status='refunded' AND $state='refunded')
                )
                """;
            command.Parameters.AddWithValue("$ref", paymentId);
            command.Parameters.AddWithValue("$state", state);
            command.Parameters.AddWithValue("$now", DateTimeOffset.UtcNow.ToString("O"));
            command.Parameters.AddWithValue("$id", orderId);
            if (command.ExecuteNonQuery() != 1) throw new InvalidOperationException("Order state transition rejected");
        }
    }

    public void GrantPlay(string installationId, string token, string? orderId)
    {
        var hash = Hash(token);
        lock (writeGate) {
            using var connection = Open();
            using var command = connection.CreateCommand();
            command.CommandText = """
                INSERT INTO purchases
                    (id,installation_id,provider,provider_ref,token_hash,status,amount_minor,currency,created_at,updated_at)
                VALUES ($id,$install,'google_play',$ref,$hash,'paid',0,'', $now,$now)
                ON CONFLICT(token_hash) DO UPDATE SET
                    installation_id=excluded.installation_id,
                    status='paid',updated_at=excluded.updated_at
                WHERE purchases.status!='refunded'
                """;
            command.Parameters.AddWithValue("$id", Guid.NewGuid().ToString("N"));
            command.Parameters.AddWithValue("$install", installationId);
            command.Parameters.AddWithValue("$ref", (object?)orderId ?? DBNull.Value);
            command.Parameters.AddWithValue("$hash", hash);
            command.Parameters.AddWithValue("$now", DateTimeOffset.UtcNow.ToString("O"));
            if (command.ExecuteNonQuery() != 1)
                throw new InvalidOperationException("Voided Play purchase cannot be restored");
        }
    }

    public int RevokePlay(string purchaseToken)
    {
        lock (writeGate) {
            using var connection = Open();
            using var command = connection.CreateCommand();
            command.CommandText = """
                UPDATE purchases SET status='refunded',updated_at=$now
                WHERE provider='google_play' AND token_hash=$hash AND status='paid'
                """;
            command.Parameters.AddWithValue("$hash", Hash(purchaseToken));
            command.Parameters.AddWithValue("$now", DateTimeOffset.UtcNow.ToString("O"));
            return command.ExecuteNonQuery();
        }
    }

    public static string Hash(string value) => Convert.ToHexString(
        SHA256.HashData(Encoding.UTF8.GetBytes(value))).ToLowerInvariant();

    private SqliteConnection Open()
    {
        var connection = new SqliteConnection(connectionString);
        connection.Open();
        return connection;
    }

    private static Purchase ReadPurchase(SqliteDataReader reader) => new(
        reader.GetString(0), reader.GetString(1), reader.GetString(2),
        reader.IsDBNull(3) ? null : reader.GetString(3),
        reader.IsDBNull(4) ? null : reader.GetString(4),
        reader.GetString(5), reader.GetInt32(6), reader.GetString(7));
}
