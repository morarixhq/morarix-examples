using Amazon.Runtime;
using Amazon.S3;
using Amazon.S3.Model;

namespace DotnetMinimalApi;

/// <summary>
/// S3 (LocalStack) helpers for widget spec files. Connection info comes
/// from <c>MORARIX_ASSETS_HOST</c> / <c>MORARIX_ASSETS_PORT</c> only — per
/// morarix's schema, <c>s3</c> dependencies get no connection-string var
/// and no credential vars, so the endpoint URL is built by hand and
/// LocalStack's conventional dummy static credentials ("test"/"test") are
/// used directly. The bucket itself (<see cref="BucketName"/>) is created
/// by <c>morarix up</c> via the <c>resource.bucket_name</c> block in
/// morarix.graph.json — this app never creates it.
/// </summary>
public static class Storage
{
    public const string BucketName = "widget-assets";

    public static AmazonS3Client CreateS3Client()
    {
        var host = Environment.GetEnvironmentVariable("MORARIX_ASSETS_HOST")
            ?? throw new InvalidOperationException("MORARIX_ASSETS_HOST is not set — run `morarix up` first (see README.md)");
        var port = Environment.GetEnvironmentVariable("MORARIX_ASSETS_PORT")
            ?? throw new InvalidOperationException("MORARIX_ASSETS_PORT is not set — run `morarix up` first (see README.md)");

        var config = new AmazonS3Config
        {
            ServiceURL = $"http://{host}:{port}",
            ForcePathStyle = true,
            AuthenticationRegion = "us-east-1",
        };

        return new AmazonS3Client(new BasicAWSCredentials("test", "test"), config);
    }

    public static string SpecKey(int widgetId) => $"widgets/{widgetId}/spec.txt";

    public static async Task PutSpecAsync(IAmazonS3 s3, int widgetId, string content)
    {
        var request = new PutObjectRequest
        {
            BucketName = BucketName,
            Key = SpecKey(widgetId),
            ContentBody = content,
            ContentType = "text/plain",
        };
        await s3.PutObjectAsync(request);
    }

    /// <summary>Returns the spec text, or null if the object isn't there.</summary>
    public static async Task<string?> GetSpecAsync(IAmazonS3 s3, int widgetId)
    {
        try
        {
            using var response = await s3.GetObjectAsync(BucketName, SpecKey(widgetId));
            using var reader = new StreamReader(response.ResponseStream);
            return await reader.ReadToEndAsync();
        }
        catch (AmazonS3Exception ex) when (ex.StatusCode == System.Net.HttpStatusCode.NotFound)
        {
            return null;
        }
    }
}
