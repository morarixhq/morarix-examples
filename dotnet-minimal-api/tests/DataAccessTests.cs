using Xunit;

namespace DotnetMinimalApi.Tests;

// Layer 1 — dependency-only tests, no app process involved at all. These
// talk to the Postgres, Redis, and S3 (LocalStack) clients directly, using
// the exact same connection-building helpers Program.cs uses (Db, Cache,
// Storage), proving the data-access layer itself is correct against the
// real containers `morarix up` provisioned. See go-postgres/main_test.go /
// node-postgres/test/widgets.test.js for the equivalent pattern in those
// examples — this class is never invoking application HTTP routing at all.
public class DataAccessTests
{
    public DataAccessTests()
    {
        TestEnv.LoadMorarixEnv();
    }

    [Fact]
    public async Task InsertAndListWidgets_RoundTrips()
    {
        var db = Db.CreateDataSource();
        await Db.EnsureSchemaAsync(db);

        var inserted = await Db.InsertWidgetAsync(db, "gizmo");
        Assert.True(inserted.Id > 0);
        Assert.Equal("gizmo", inserted.Name);

        var widgets = await Db.ListWidgetsAsync(db);
        Assert.Contains(widgets, w => w.Id == inserted.Id && w.Name == "gizmo");

        Assert.True(await Db.WidgetExistsAsync(db, inserted.Id));
        Assert.False(await Db.WidgetExistsAsync(db, -1));
    }

    [Fact]
    public async Task Cache_SetGetInvalidate_RoundTrips()
    {
        var redis = Cache.CreateConnectionMultiplexer();

        await Cache.InvalidateListAsync(redis);
        Assert.Null(await Cache.GetListAsync(redis));

        const string json = "[{\"id\":1,\"name\":\"gizmo\"}]";
        await Cache.SetListAsync(redis, json);
        Assert.Equal(json, await Cache.GetListAsync(redis));

        await Cache.InvalidateListAsync(redis);
        Assert.Null(await Cache.GetListAsync(redis));
    }

    [Fact]
    public async Task S3_PutGetSpec_RoundTrips()
    {
        var s3 = Storage.CreateS3Client();

        // widget-assets is created by `morarix up` via this graph's
        // resource.bucket_name block — this test relies on that, exactly
        // as the app itself does.
        const int widgetId = 999001;
        await Storage.PutSpecAsync(s3, widgetId, "spec contents");

        var content = await Storage.GetSpecAsync(s3, widgetId);
        Assert.Equal("spec contents", content);
    }
}
