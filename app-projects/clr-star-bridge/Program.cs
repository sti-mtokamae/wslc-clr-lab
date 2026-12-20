using ClrClojure = clojure.clr.api.Clojure;

namespace ClrStarBridge;

public static class App
{
    internal static readonly ManualResetEventSlim Shutdown = new(false);
    public static void StopHost() => Shutdown.Set();
}

internal static class Program
{
    private static int Main(string[] args)
    {
        try
        {
            var load = ClrClojure.var("clojure.core", "load-string");
            var loadFile = ClrClojure.var("clojure.core", "load-file");
            loadFile.invoke(Path.GetFullPath(Path.Combine("notebooks", "recipes.clj")));
            if (args is ["--eval-file", var path])
            {
                try { loadFile.invoke(Path.GetFullPath(path)); }
                finally { Web.Stop(); }
                return 0;
            }
            if (args is ["--nrepl", var portText] && int.TryParse(portText, out var port)
                && port is >= 0 and <= 65535)
            {
                var exitCode = RunNrepl(port, load);
                Environment.Exit(exitCode); // Finish alpha nREPL client futures after cleanup.
                return exitCode;
            }
            if (args.Length != 0) throw new ArgumentException("Usage: ClrStarBridge [--nrepl <port> | --eval-file <file>]");
            Console.WriteLine("CLR Star Bridge. See notebooks/recipes.clj. HTTP is started from the recipe.");
            load.invoke("(require 'clojure.main)");
            try { ClrClojure.var("clojure.main", "main").invoke(); }
            finally { Web.Stop(); }
            return 0;
        }
        catch (Exception exception)
        {
            Console.Error.WriteLine(exception);
            return 1;
        }
    }

    private static int RunNrepl(int port, clojure.lang.IFn load)
    {
        Directory.CreateDirectory(".local");
        using var instanceLock = new FileStream(".local/nrepl-host.lock", FileMode.OpenOrCreate,
            FileAccess.ReadWrite, FileShare.None);
        System.Reflection.Assembly.Load("clojure.tools.reader");
        System.Reflection.Assembly.Load("clojure.tools.nrepl");
        load.invoke(File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "dev", "nrepl.clj")));
        ConsoleCancelEventHandler cancel = (_, e) => { e.Cancel = true; App.StopHost(); };
        Console.CancelKeyPress += cancel;
        try
        {
            ClrClojure.var("wslc-clr-lab.nrepl", "start!").invoke(port);
            App.Shutdown.Wait();
            return 0;
        }
        finally
        {
            try { Web.Stop(); }
            finally
            {
                ClrClojure.var("wslc-clr-lab.nrepl", "stop!").invoke();
                Console.CancelKeyPress -= cancel;
            }
        }
    }
}
