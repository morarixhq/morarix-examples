namespace DotnetMinimalApi.Tests;

/// <summary>
/// Both test layers need <see cref="MorarixEnv.Load"/> called before
/// anything else, exactly like main_test.go/api_test.go call loadDotEnv in
/// go-postgres. The one wrinkle vs. the Go/Node examples: `dotnet test`
/// runs with a working directory inside this test project's build output
/// (tests/bin/&lt;Configuration&gt;/net8.0/), not the repo root, so a bare
/// relative path of ".env.morarix" wouldn't resolve. This walks up from the
/// test binary's directory to find the example root (identified by
/// morarix.graph.json) and loads .env.morarix from there instead.
/// </summary>
internal static class TestEnv
{
    public static void LoadMorarixEnv()
    {
        MorarixEnv.Load(Path.Combine(FindExampleRoot(), ".env.morarix"));
    }

    private static string FindExampleRoot()
    {
        var dir = new DirectoryInfo(AppContext.BaseDirectory);
        while (dir is not null && !File.Exists(Path.Combine(dir.FullName, "morarix.graph.json")))
        {
            dir = dir.Parent;
        }

        if (dir is null)
        {
            throw new InvalidOperationException(
                "could not locate morarix.graph.json above the test output directory " +
                "— run tests from within the dotnet-minimal-api example");
        }

        return dir.FullName;
    }
}
