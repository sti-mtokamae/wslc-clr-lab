using System.Reflection;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Hosting.Server;
using Microsoft.AspNetCore.Hosting.Server.Features;
using NLog;
using NLog.Web;
using ClrClojure = clojure.clr.api.Clojure;
using UpstreamProgram = Implem.Pleasanter.NetCore.Program;
using Warmup = Implem.Pleasanter.Libraries.BackgroundServices.ApplicationWarmupHostedService;

namespace PleasanterLab;

public static class App
{
    private static IHost? host;
    private static clojure.lang.IFn? beforeRequest;
    public static string ProjectRoot { get; private set; } = "";
    public static IHost Host => host ?? throw new InvalidOperationException("Host is not running.");
    public static IServiceProvider Services => Host.Services;
    public static int ProcessId => Environment.ProcessId;
    public static string[] Addresses => Services.GetRequiredService<IServer>()
        .Features.Get<IServerAddressesFeature>()?.Addresses.ToArray() ?? [];

    public static object Service(Type type) => Services.GetRequiredService(type);
    public static object Service(IServiceProvider provider, Type type) => provider.GetRequiredService(type);
    public static IServiceScope CreateScope() => Services.CreateScope();
    public static void Stop() => Services.GetRequiredService<IHostApplicationLifetime>().StopApplication();
    public static void ResponseHeader(HttpContext context, string name, string value) =>
        context.Response.Headers[name] = value;

    internal static void Attach(IHost value, string projectRoot)
    {
        host = value;
        ProjectRoot = projectRoot;
    }
    internal static void LoadRecipe(clojure.lang.IFn load)
    {
        ClrClojure.var("clojure.core", "load-file").invoke(Path.Combine(ProjectRoot, "notebooks", "recipes.clj"));
        beforeRequest = ClrClojure.var("pleasanter-lab.recipes", "before-request");
        load.invoke("(in-ns 'user) (require '[pleasanter-lab.recipes :as r])");
    }
    internal static void BeforeRequest(HttpContext context) => beforeRequest?.invoke(context);
    internal static void Detach() { beforeRequest = null; host = null; }
}

// A standard ASP.NET Core startup filter adds one synchronous recipe hook.
// Keep the Var, so redefining the function changes subsequent HTTP requests.
internal sealed class RecipeStartupFilter : IStartupFilter
{
    public Action<IApplicationBuilder> Configure(Action<IApplicationBuilder> next) => app =>
    {
        app.Use((context, nextRequest) =>
        {
            App.BeforeRequest(context);
            return nextRequest(context);
        });
        next(app);
    };
}

internal static class Program
{
    private static int Main(string[] args)
    {
        var result = 0;
        try { Run(args).GetAwaiter().GetResult(); }
        catch (Exception exception) { Console.Error.WriteLine(exception); result = 1; }
        // alpha2 nREPL retains client futures. Finish all host/port-file cleanup
        // before ending this standalone process, including idle Calva clients.
        Environment.Exit(result);
        return result;
    }

    private static async Task Run(string[] args)
    {
        if (args is not ["--project-root", var root, "--nrepl", var text, .. var webArgs]
            || !int.TryParse(text, out var port) || port is < 0 or > 65535)
            throw new ArgumentException("Usage: PleasanterLab --project-root <directory> --nrepl <port> [Web host arguments]");
        var projectRoot = Path.GetFullPath(root);
        Directory.CreateDirectory(Path.Combine(projectRoot, ".local"));
        using var instanceLock = new FileStream(Path.Combine(projectRoot, ".local", "nrepl-host.lock"),
            FileMode.OpenOrCreate, FileAccess.ReadWrite, FileShare.None);
        Environment.SetEnvironmentVariable("JACK_IN_NREPL_PORT_FILE", Path.Combine(projectRoot, ".nrepl-port"));
        var logger = LogManager.Setup().LoadConfigurationFromAppSettings().GetCurrentClassLogger();
        IHost? host = null;
        clojure.lang.IFn? stopRepl = null;
        try
        {
            var browserRoot = Environment.GetEnvironmentVariable("PLEASANTER_LAB_BROWSER_ROOT");
            if (string.IsNullOrWhiteSpace(browserRoot)) browserRoot = null;
            if (browserRoot is not null && !File.Exists(Path.Combine(browserRoot, "js", "main.js")))
                throw new InvalidOperationException("Compile/watch browser/shadow-cljs.edn before enabling BrowserRepl.");
            host = UpstreamProgram.CreateHostBuilder(webArgs)
                .ConfigureWebHost(web => web.UseSetting(WebHostDefaults.ApplicationKey, typeof(UpstreamProgram).Assembly.GetName().Name))
                .ConfigureServices((_, services) =>
                {
                    services.AddSingleton<IStartupFilter>(new RecipeStartupFilter());
                    if (browserRoot is not null)
                        services.AddSingleton<IStartupFilter>(new BrowserReplStartupFilter(browserRoot));
                })
                .Build();
            App.Attach(host, projectRoot);
            // Preserve the extra startup step in upstream Program.Main (1.5.11.0).
            // Fail explicitly if an upstream update changes this integration point.
            var clearRestart = typeof(UpstreamProgram).GetMethod("ClearRestartScheduledTime",
                BindingFlags.Static | BindingFlags.NonPublic)
                ?? throw new MissingMethodException("Review the updated upstream Program.Main startup steps.");
            clearRestart.Invoke(null, null);

            Assembly.Load("clojure.tools.reader");
            Assembly.Load("clojure.tools.nrepl");
            var load = ClrClojure.var("clojure.core", "load-string");
            App.LoadRecipe(load);
            await host.StartAsync();
            using var warmupTimeout = new CancellationTokenSource(TimeSpan.FromMinutes(3));
            await Warmup.WaitForCompletionAsync(warmupTimeout.Token);

            load.invoke(File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "dev", "nrepl.clj")));
            stopRepl = ClrClojure.var("wslc-clr-lab.nrepl", "stop!");
            ClrClojure.var("wslc-clr-lab.nrepl", "start!").invoke(port);
            Console.WriteLine($"Pleasanter + ClojureCLR share process {Environment.ProcessId}.");
            await host.WaitForShutdownAsync();
        }
        catch (Exception exception)
        {
            logger.Error(exception, "Pleasanter lab host stopped with an error.");
            throw;
        }
        finally
        {
            try { stopRepl?.invoke(); }
            finally
            {
                if (host is not null)
                {
                    try { await host.StopAsync(TimeSpan.FromSeconds(30)); }
                    finally
                    {
                        if (host is IAsyncDisposable asyncHost) await asyncHost.DisposeAsync();
                        else host.Dispose();
                        App.Detach();
                    }
                }
                LogManager.Shutdown();
            }
        }
    }
}
