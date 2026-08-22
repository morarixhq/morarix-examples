using Npgsql;

namespace DotnetMinimalApi;

/// <summary>
/// All Postgres access for this example lives here — mirrors the role of
/// <c>db.go</c> in go-postgres. Connection info comes from the discrete
/// <c>MORARIX_DB_HOST</c> / <c>MORARIX_DB_PORT</c> / <c>MORARIX_DB_DATABASE</c>
/// / <c>MORARIX_DB_USER</c> / <c>MORARIX_DB_PASSWORD</c> env vars morarix up
/// writes to <c>.env.morarix</c> — this graph declares postgres as discrete
/// host/port/credential vars, not a single connection string, so the
/// Npgsql connection string is built from those parts via
/// <see cref="NpgsqlConnectionStringBuilder"/> rather than parsed from a URI.
///
/// Since this graph declares no <c>seed_files</c>, <see cref="EnsureSchemaAsync"/>
/// creates the <c>widgets</c> table itself on startup — exactly the pattern
/// go-postgres's <c>ensureSchema()</c> uses.
/// </summary>
public static class Db
{
    public static NpgsqlDataSource CreateDataSource()
    {
        var host = RequireEnv("MORARIX_DB_HOST");
        var port = RequireEnv("MORARIX_DB_PORT");
        var database = RequireEnv("MORARIX_DB_DATABASE");
        var user = RequireEnv("MORARIX_DB_USER");
        var password = RequireEnv("MORARIX_DB_PASSWORD");

        var connectionStringBuilder = new NpgsqlConnectionStringBuilder
        {
            Host = host,
            Port = int.Parse(port),
            Database = database,
            Username = user,
            Password = password,
        };

        return NpgsqlDataSource.Create(connectionStringBuilder.ConnectionString);
    }

    public static async Task EnsureSchemaAsync(NpgsqlDataSource dataSource)
    {
        await using var conn = await dataSource.OpenConnectionAsync();
        await using var cmd = new NpgsqlCommand(
            """
            CREATE TABLE IF NOT EXISTS widgets (
                id SERIAL PRIMARY KEY,
                name TEXT NOT NULL,
                created_at TIMESTAMPTZ NOT NULL DEFAULT now()
            )
            """,
            conn);
        await cmd.ExecuteNonQueryAsync();
    }

    public static async Task<Widget> InsertWidgetAsync(NpgsqlDataSource dataSource, string name)
    {
        await using var conn = await dataSource.OpenConnectionAsync();
        await using var cmd = new NpgsqlCommand(
            "INSERT INTO widgets (name) VALUES ($1) RETURNING id, name", conn);
        cmd.Parameters.Add(new NpgsqlParameter { Value = name });

        await using var reader = await cmd.ExecuteReaderAsync();
        await reader.ReadAsync();
        return new Widget(reader.GetInt32(0), reader.GetString(1));
    }

    public static async Task<List<Widget>> ListWidgetsAsync(NpgsqlDataSource dataSource)
    {
        await using var conn = await dataSource.OpenConnectionAsync();
        await using var cmd = new NpgsqlCommand("SELECT id, name FROM widgets ORDER BY id", conn);
        await using var reader = await cmd.ExecuteReaderAsync();

        var widgets = new List<Widget>();
        while (await reader.ReadAsync())
        {
            widgets.Add(new Widget(reader.GetInt32(0), reader.GetString(1)));
        }
        return widgets;
    }

    public static async Task<bool> WidgetExistsAsync(NpgsqlDataSource dataSource, int id)
    {
        await using var conn = await dataSource.OpenConnectionAsync();
        await using var cmd = new NpgsqlCommand("SELECT 1 FROM widgets WHERE id = $1", conn);
        cmd.Parameters.Add(new NpgsqlParameter { Value = id });

        var result = await cmd.ExecuteScalarAsync();
        return result is not null;
    }

    private static string RequireEnv(string key) =>
        Environment.GetEnvironmentVariable(key)
        ?? throw new InvalidOperationException($"{key} is not set — run `morarix up` first (see README.md)");
}
