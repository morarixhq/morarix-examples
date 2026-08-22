using System.Net;
using System.Text;
using System.Text.Json;
using Microsoft.AspNetCore.Mvc.Testing;
using Xunit;

namespace DotnetMinimalApi.Tests;

// Layer 2 — the app running in-process (via WebApplicationFactory<Program>)
// and invoked exactly as an external client would: real HTTP requests,
// real JSON/text request and response bodies. This is the layer that
// proves routing, DTO (de)serialization, and the wiring to the real
// Postgres/Redis/LocalStack-S3 dependencies morarix up provisioned all
// work end-to-end — including the cache-aside behavior, which a Layer 1
// test talking to Db/Cache directly can't observe because it never goes
// through the /widgets handler. See go-postgres/api_test.go and
// node-postgres/test/api.test.js for the equivalent pattern.
public class ApiTests : IClassFixture<WebApplicationFactory<Program>>
{
    private readonly HttpClient _client;

    public ApiTests(WebApplicationFactory<Program> factory)
    {
        // Must run before the factory boots Program — WebApplicationFactory
        // executes Program's top-level statements (including its own
        // MorarixEnv.Load(".env.morarix") call) in this test process. That
        // relative path won't resolve from the test runner's working
        // directory, so pre-loading here (with a path we can find reliably)
        // makes Program's own load a harmless no-op.
        TestEnv.LoadMorarixEnv();
        _client = factory.CreateClient();
    }

    [Fact]
    public async Task PostThenGetWidgets_RoundTrips()
    {
        var createResponse = await _client.PostAsync(
            "/widgets",
            new StringContent("{\"name\":\"widget-api\"}", Encoding.UTF8, "application/json"));
        Assert.Equal(HttpStatusCode.Created, createResponse.StatusCode);

        var created = JsonSerializer.Deserialize<JsonElement>(await createResponse.Content.ReadAsStringAsync());
        Assert.Equal("widget-api", created.GetProperty("name").GetString());
        Assert.True(created.GetProperty("id").GetInt32() > 0);

        var rejectedResponse = await _client.PostAsync(
            "/widgets",
            new StringContent("{}", Encoding.UTF8, "application/json"));
        Assert.Equal(HttpStatusCode.BadRequest, rejectedResponse.StatusCode);

        var listResponse = await _client.GetAsync("/widgets");
        Assert.Equal(HttpStatusCode.OK, listResponse.StatusCode);
        var body1 = await listResponse.Content.ReadAsStringAsync();

        // Second call should be served from the widgets:list Redis key the
        // first call populated — an identical body proves the cache-hit
        // path returns the same data as the cache-miss path that just ran.
        var secondListResponse = await _client.GetAsync("/widgets");
        Assert.Equal(HttpStatusCode.OK, secondListResponse.StatusCode);
        var body2 = await secondListResponse.Content.ReadAsStringAsync();

        Assert.Equal(body1, body2);
    }

    [Fact]
    public async Task SpecUploadAndDownload_RoundTrips()
    {
        var createResponse = await _client.PostAsync(
            "/widgets",
            new StringContent("{\"name\":\"spec-widget\"}", Encoding.UTF8, "application/json"));
        Assert.Equal(HttpStatusCode.Created, createResponse.StatusCode);
        var created = JsonSerializer.Deserialize<JsonElement>(await createResponse.Content.ReadAsStringAsync());
        var id = created.GetProperty("id").GetInt32();

        var putResponse = await _client.PutAsync(
            $"/widgets/{id}/spec",
            new StringContent("dimensions: 10x10x5", Encoding.UTF8, "text/plain"));
        Assert.Equal(HttpStatusCode.OK, putResponse.StatusCode);

        var getResponse = await _client.GetAsync($"/widgets/{id}/spec");
        Assert.Equal(HttpStatusCode.OK, getResponse.StatusCode);
        Assert.Equal("dimensions: 10x10x5", await getResponse.Content.ReadAsStringAsync());

        var missingWidgetResponse = await _client.GetAsync("/widgets/999999/spec");
        Assert.Equal(HttpStatusCode.NotFound, missingWidgetResponse.StatusCode);

        var missingWidgetPutResponse = await _client.PutAsync(
            "/widgets/999999/spec",
            new StringContent("nope", Encoding.UTF8, "text/plain"));
        Assert.Equal(HttpStatusCode.NotFound, missingWidgetPutResponse.StatusCode);
    }
}
