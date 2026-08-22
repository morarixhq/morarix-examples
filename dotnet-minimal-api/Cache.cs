using StackExchange.Redis;

namespace DotnetMinimalApi;

/// <summary>
/// Redis cache-aside helpers for the <c>widgets:list</c> key used by
/// <c>GET /widgets</c>. Connection info comes from <c>MORARIX_CACHE_HOST</c>
/// / <c>MORARIX_CACHE_PORT</c> / (optionally) <c>MORARIX_CACHE_PASSWORD</c>.
/// StackExchange.Redis doesn't parse <c>redis://</c> URLs natively and this
/// graph declares no connection-string var for redis anyway, so the
/// connection string is built manually as <c>host:port[,password=...]</c>.
/// </summary>
public static class Cache
{
    public const string ListKey = "widgets:list";
    private static readonly TimeSpan ListTtl = TimeSpan.FromSeconds(30);

    public static ConnectionMultiplexer CreateConnectionMultiplexer()
    {
        var host = Environment.GetEnvironmentVariable("MORARIX_CACHE_HOST")
            ?? throw new InvalidOperationException("MORARIX_CACHE_HOST is not set — run `morarix up` first (see README.md)");
        var port = Environment.GetEnvironmentVariable("MORARIX_CACHE_PORT")
            ?? throw new InvalidOperationException("MORARIX_CACHE_PORT is not set — run `morarix up` first (see README.md)");
        var password = Environment.GetEnvironmentVariable("MORARIX_CACHE_PASSWORD");

        var configuration = $"{host}:{port}";
        if (!string.IsNullOrEmpty(password))
        {
            configuration += $",password={password}";
        }

        return ConnectionMultiplexer.Connect(configuration);
    }

    public static async Task<string?> GetListAsync(IConnectionMultiplexer mux)
    {
        var db = mux.GetDatabase();
        var value = await db.StringGetAsync(ListKey);
        return value.IsNullOrEmpty ? null : value.ToString();
    }

    public static async Task SetListAsync(IConnectionMultiplexer mux, string json)
    {
        var db = mux.GetDatabase();
        await db.StringSetAsync(ListKey, json, ListTtl);
    }

    public static async Task InvalidateListAsync(IConnectionMultiplexer mux)
    {
        var db = mux.GetDatabase();
        await db.KeyDeleteAsync(ListKey);
    }
}
