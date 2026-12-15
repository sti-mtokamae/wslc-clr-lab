using System.Collections.Concurrent;
using System.Threading.Channels;
using Microsoft.Extensions.FileProviders;
using StarFederation.Datastar.DependencyInjection;
using ClrClojure = clojure.clr.api.Clojure;

namespace ClrStarBridge;

public static class Web
{
    private static WebApplication? app;
    private static CancellationTokenSource? stopping;
    private static readonly ConcurrentDictionary<Guid, Channel<string>> Subscribers = new();
    public static int Connections => Subscribers.Count;
    public static bool BrowserReplEnabled { get; private set; }

    public static string Start(int port) => StartCore(port, null);

    public static string StartWithBrowser(int port, string publicRoot) => StartCore(port, Path.GetFullPath(publicRoot));

    private static string StartCore(int port, string? publicRoot)
    {
        if (app != null) throw new InvalidOperationException("Web server already started. Call Web/Stop first.");
        if (publicRoot != null && (!File.Exists(Path.Combine(publicRoot, "js", "main.js"))
            || !File.Exists(Path.Combine(publicRoot, "react-host.js"))))
            throw new InvalidOperationException("Prepare browser/start.ps1 before starting the React island example.");
        var builder = WebApplication.CreateBuilder(new WebApplicationOptions { Args = [] });
        builder.WebHost.UseUrls($"http://127.0.0.1:{port}");
        builder.Services.AddDatastar();
        var candidate = builder.Build();
        if (publicRoot != null)
            candidate.UseStaticFiles(new StaticFileOptions
            {
                FileProvider = new PhysicalFileProvider(publicRoot), RequestPath = "/__browser-repl",
                OnPrepareResponse = c => c.Context.Response.Headers.CacheControl = "no-store"
            });
        stopping = new CancellationTokenSource();
        // Hold the Var, not its current function: REPL redefinition stays visible.
        var handler = ClrClojure.var("clr-star-bridge.recipes", "handle-request");
        candidate.Run(async context => await (Task)handler.invoke(context));
        try { candidate.StartAsync().GetAwaiter().GetResult(); }
        catch
        {
            candidate.DisposeAsync().GetAwaiter().GetResult();
            stopping.Dispose(); stopping = null;
            throw;
        }
        app = candidate;
        BrowserReplEnabled = publicRoot != null;
        return candidate.Urls.Single();
    }

    public static void Stop()
    {
        if (app == null) return;
        stopping!.Cancel();
        try
        {
            using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(5));
            app.StopAsync(timeout.Token).GetAwaiter().GetResult();
        }
        finally
        {
            app.DisposeAsync().GetAwaiter().GetResult();
            app = null; stopping.Dispose(); stopping = null; BrowserReplEnabled = false;
        }
    }

    public static Task Html(HttpContext context, string html)
    {
        context.Response.ContentType = "text/html; charset=utf-8";
        return context.Response.WriteAsync(html, context.RequestAborted);
    }

    public static Task NoContent(HttpContext context)
    {
        context.Response.StatusCode = 204;
        return Task.CompletedTask;
    }

    public static Task NotFound(HttpContext context)
    {
        context.Response.StatusCode = 404;
        return context.Response.WriteAsync("Not found", context.RequestAborted);
    }

    public static async Task Stream(HttpContext context, string initialHtml)
    {
        using var cancellation = CancellationTokenSource.CreateLinkedTokenSource(
            context.RequestAborted, stopping!.Token);
        var id = Guid.NewGuid();
        var channel = Channel.CreateUnbounded<string>(new UnboundedChannelOptions { SingleReader = true });
        Subscribers[id] = channel;
        try
        {
            var datastar = context.RequestServices.GetRequiredService<IDatastarService>();
            await datastar.PatchElementsAsync(initialHtml, cancellation.Token);
            await foreach (var html in channel.Reader.ReadAllAsync(cancellation.Token))
                await datastar.PatchElementsAsync(html, cancellation.Token);
        }
        catch (OperationCanceledException) when (cancellation.IsCancellationRequested) { }
        finally
        {
            Subscribers.TryRemove(id, out _);
            channel.Writer.TryComplete();
        }
    }

    public static int Publish(string html) => Subscribers.Values.Count(channel => channel.Writer.TryWrite(html));
}
