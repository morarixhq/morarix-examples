namespace DotnetMinimalApi;

/// <summary>The widget DTO returned by the API and stored in the cache.</summary>
public record Widget(int Id, string Name);

/// <summary>The request body for <c>POST /widgets</c>.</summary>
public record WidgetCreateRequest(string? Name);
