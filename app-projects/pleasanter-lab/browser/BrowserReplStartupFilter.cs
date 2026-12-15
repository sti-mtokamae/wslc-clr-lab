using System.Text;
using System.Text.Encodings.Web;
using Microsoft.Extensions.FileProviders;

namespace PleasanterLab;

// Only registered by the experimental host with an explicit opt-in.
internal sealed class BrowserReplStartupFilter(string publicRoot) : IStartupFilter
{
    public Action<IApplicationBuilder> Configure(Action<IApplicationBuilder> next) => app =>
    {
        app.UseStaticFiles(new StaticFileOptions
        {
            FileProvider = new PhysicalFileProvider(publicRoot),
            RequestPath = "/__browser-repl",
            OnPrepareResponse = context => context.Context.Response.Headers.CacheControl = "no-store"
        });
        app.Use(async (context, nextRequest) =>
        {
            if (!HttpMethods.IsGet(context.Request.Method)
                || !context.Request.Headers.Accept.ToString().Contains("text/html", StringComparison.OrdinalIgnoreCase))
            {
                await nextRequest(context);
                return;
            }
            var original = context.Response.Body;
            using var buffer = new MemoryStream();
            context.Response.Body = buffer;
            try
            {
                await nextRequest(context);
                if (context.Response.StatusCode == 200
                    && context.Response.ContentType?.StartsWith("text/html", StringComparison.OrdinalIgnoreCase) == true
                    && !context.Response.Headers.ContainsKey("Content-Encoding"))
                {
                    var html = Encoding.UTF8.GetString(buffer.ToArray());
                    var nonce = context.Items.TryGetValue("Nonce", out var value)
                        ? $" nonce=\"{HtmlEncoder.Default.Encode(value?.ToString() ?? "")}\"" : "";
                    var script = $"<script{nonce} src=\"/__browser-repl/js/main.js\"></script>";
                    var end = html.LastIndexOf("</body>", StringComparison.OrdinalIgnoreCase);
                    html = end >= 0 ? html.Insert(end, script) : html + script;
                    var bytes = Encoding.UTF8.GetBytes(html);
                    context.Response.ContentLength = bytes.Length;
                    context.Response.Headers.CacheControl = "no-store";
                    await original.WriteAsync(bytes, context.RequestAborted);
                }
                else
                {
                    buffer.Position = 0;
                    await buffer.CopyToAsync(original, context.RequestAborted);
                }
            }
            finally { context.Response.Body = original; }
        });
        next(app);
    };
}
