using System.Collections.Concurrent;
using System.Dynamic;
using System.Security.Cryptography;
using System.Text;
using RazorLight;

namespace ClrStarBridge;

// Clojure supplies templates and model data. Razor handles compilation/encoding.
public static class Views
{
    private static readonly RazorLightEngine Engine = new RazorLightEngineBuilder()
        .UseEmbeddedResourcesProject(typeof(Views))
        .SetOperatingAssembly(typeof(Views).Assembly)
        .UseMemoryCachingProvider().Build();
    private static readonly ConcurrentDictionary<string, string> Definitions = new();
    private static readonly SemaphoreSlim Compilation = new(1, 1);

    public static string Define(string name, string source)
    {
        Compilation.Wait();
        try
        {
            // Versioned keys avoid both the engine and compiler's stale caches.
            var key = name + ":" + Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(source)));
            Engine.Options.DynamicTemplates[key] = source;
            Engine.CompileTemplateAsync(key).GetAwaiter().GetResult();
            Definitions[name] = key; // Keep the last good definition on failure.
            return name;
        }
        finally { Compilation.Release(); }
    }

    public static Task<string> RenderAsync(string name, object[] pairs)
    {
        if (pairs.Length % 2 != 0) throw new ArgumentException("Expected alternating model names and values.");
        var model = new ExpandoObject();
        var fields = (IDictionary<string, object?>)model;
        for (var i = 0; i < pairs.Length; i += 2) fields[(string)pairs[i]] = pairs[i + 1];
        return Engine.CompileRenderAsync(Definitions[name], model);
    }

    // Convenient at the REPL; request handlers can return/await RenderAsync.
    public static string Render(string name, object[] pairs) => RenderAsync(name, pairs).GetAwaiter().GetResult();

    public static string CompiledIdentity(string name) =>
        Engine.Handler.Cache.RetrieveTemplate(Definitions[name]).Template.TemplatePageFactory()
            .GetType().Assembly.FullName!;
}
