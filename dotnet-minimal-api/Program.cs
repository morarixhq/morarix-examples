using System.Text.Json;
using Amazon.S3;
using DotnetMinimalApi;
using Npgsql;
using StackExchange.Redis;

// .env.morarix may already be loaded into the shell environment by the
// engineer's own tooling; if not, load it directly here — before
// WebApplication.CreateBuilder runs, so ASP.NET Core's built-in
// environment-variable configuration provider (and every
// Environment.GetEnvironmentVariable call below) sees the values. Harmless
// either way. See MorarixEnv.cs.
MorarixEnv.Load(".env.morarix");

var builder = WebApplication.CreateBuilder(args);

builder.Services.ConfigureHttpJsonOptions(options =>
{
    options.SerializerOptions.PropertyNamingPolicy = JsonNamingPolicy.CamelCase;
});

builder.Services.AddSingleton(_ => Db.CreateDataSource());
builder.Services.AddSingleton<IConnectionMultiplexer>(_ => Cache.CreateConnectionMultiplexer());
builder.Services.AddSingleton<IAmazonS3>(_ => Storage.CreateS3Client());

var app = builder.Build();

// Since morarix.graph.json declares no seed_files for "db", the app
// bootstraps its own schema on startup — mirrors go-postgres's main()
// calling ensureSchema() before it starts listening.
using (var scope = app.Services.CreateScope())
{
    var dataSource = scope.ServiceProvider.GetRequiredService<NpgsqlDataSource>();
    await Db.EnsureSchemaAsync(dataSource);
}

app.MapGet("/health", async (NpgsqlDataSource db) =>
{
    await using var conn = await db.OpenConnectionAsync();
    return Results.Ok(new { status = "ok" });
});

app.MapPost("/widgets", async (WidgetCreateRequest? request, NpgsqlDataSource db, IConnectionMultiplexer redis) =>
{
    if (request is null || string.IsNullOrWhiteSpace(request.Name))
    {
        return Results.BadRequest(new { error = "name is required" });
    }

    var widget = await Db.InsertWidgetAsync(db, request.Name);

    // Invalidate the cached list so GET /widgets doesn't keep serving a
    // stale snapshot after this insert.
    await Cache.InvalidateListAsync(redis);

    return Results.Created($"/widgets/{widget.Id}", widget);
});

app.MapGet("/widgets", async (NpgsqlDataSource db, IConnectionMultiplexer redis) =>
{
    // Cache-aside: serve the cached JSON verbatim on a hit.
    var cached = await Cache.GetListAsync(redis);
    if (cached is not null)
    {
        return Results.Text(cached, "application/json");
    }

    var widgets = await Db.ListWidgetsAsync(db);
    var json = JsonSerializer.Serialize(widgets, AppJson.Options);
    await Cache.SetListAsync(redis, json);
    return Results.Text(json, "application/json");
});

app.MapPut("/widgets/{id:int}/spec", async (int id, HttpRequest request, NpgsqlDataSource db, IAmazonS3 s3) =>
{
    if (!await Db.WidgetExistsAsync(db, id))
    {
        return Results.NotFound();
    }

    using var reader = new StreamReader(request.Body);
    var content = await reader.ReadToEndAsync();
    await Storage.PutSpecAsync(s3, id, content);
    return Results.Ok();
});

app.MapGet("/widgets/{id:int}/spec", async (int id, NpgsqlDataSource db, IAmazonS3 s3) =>
{
    if (!await Db.WidgetExistsAsync(db, id))
    {
        return Results.NotFound();
    }

    var content = await Storage.GetSpecAsync(s3, id);
    if (content is null)
    {
        return Results.NotFound();
    }

    return Results.Text(content, "text/plain");
});

app.Run();

// Exposes the compiler-generated Program class to the test project so
// WebApplicationFactory<Program> can boot this exact app in-process — see
// tests/ApiTests.cs.
public partial class Program { }
