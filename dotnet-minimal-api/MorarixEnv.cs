namespace DotnetMinimalApi;

/// <summary>
/// Reads <c>.env.morarix</c> — the KEY=VALUE file <c>morarix up</c> writes —
/// into the process environment. This plays exactly the same role as
/// <c>loadDotEnv</c> in <c>env.go</c> in the go-postgres example, or the
/// <c>dotenv</c> package in the node-postgres example: a tiny,
/// Morarix-unaware bridge so the rest of the app only ever reads plain
/// environment variables (<c>MORARIX_DB_HOST</c>, etc.) via
/// <see cref="Environment.GetEnvironmentVariable(string)"/> or
/// <c>builder.Configuration</c> — nothing downstream of this class knows
/// Morarix exists.
///
/// <c>Load</c> must run before <c>WebApplication.CreateBuilder</c> so
/// ASP.NET Core's built-in environment-variable configuration provider
/// picks the values up automatically — see the first line of Program.cs.
/// </summary>
public static class MorarixEnv
{
    /// <summary>
    /// Loads KEY=VALUE pairs from <paramref name="path"/> into the process
    /// environment, skipping blank lines and lines starting with '#'. If
    /// the file doesn't exist this is a harmless no-op — the values may
    /// already be present in the environment via other means.
    /// </summary>
    public static void Load(string path)
    {
        if (!File.Exists(path))
        {
            return;
        }

        foreach (var rawLine in File.ReadAllLines(path))
        {
            var line = rawLine.Trim();
            if (line.Length == 0 || line.StartsWith('#'))
            {
                continue;
            }

            var separatorIndex = line.IndexOf('=');
            if (separatorIndex < 0)
            {
                continue;
            }

            var key = line[..separatorIndex];
            var value = line[(separatorIndex + 1)..];
            Environment.SetEnvironmentVariable(key, value);
        }
    }
}
