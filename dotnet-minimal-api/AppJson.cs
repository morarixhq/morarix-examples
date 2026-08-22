using System.Text.Json;

namespace DotnetMinimalApi;

/// <summary>
/// Shared JSON options so JSON that's manually serialized (the cache-aside
/// path in Program.cs, which stringifies a widget list to store in Redis)
/// matches exactly what ASP.NET Core's own minimal-API JSON serialization
/// produces for a normal (non-cached) response. Both use
/// <see cref="JsonSerializerDefaults.Web"/> (camelCase property names) —
/// otherwise a cache hit could return differently-shaped JSON than a cache
/// miss.
/// </summary>
public static class AppJson
{
    public static readonly JsonSerializerOptions Options = new(JsonSerializerDefaults.Web);
}
