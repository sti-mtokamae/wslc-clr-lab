using Microsoft.WSL.Containers;
using ClrClojure = clojure.clr.api.Clojure;

namespace WslcClrLab;

public static class Lab
{
    internal static readonly ManualResetEventSlim Shutdown = new(false);

    public static void Stop() => Shutdown.Set();

    public static string Probe()
    {
        var missing = WslcService.GetMissingComponents();
        return missing.Count == 0
            ? "WSLc prerequisites OK (0 missing components)"
            : $"WSLc missing components: {string.Join(", ", missing)}";
    }

    public static ProcessResult Run(Container container, string[] command)
    {
        using var exited = new ManualResetEventSlim(false);
        using var output = new MemoryStream();
        using var error = new MemoryStream();
        var sync = new object();
        int exitCode = -1;
        using var process = container.CreateProcess(new ProcessSettings
        {
            CommandLine = command,
            OutputMode = ProcessOutputMode.Event
        });
        process.OutputReceived += data =>
        {
            lock (sync) output.Write(data);
        };
        process.ErrorReceived += data =>
        {
            lock (sync) error.Write(data);
        };
        process.Exited += code =>
        {
            exitCode = code;
            exited.Set();
        };
        process.Start();
        if (!exited.Wait(TimeSpan.FromSeconds(30)))
            throw new TimeoutException("Linux process did not exit within 30 seconds.");
        lock (sync) return new ProcessResult(exitCode,
            System.Text.Encoding.UTF8.GetString(output.ToArray()),
            System.Text.Encoding.UTF8.GetString(error.ToArray()));
    }
}

public sealed record ProcessResult(int ExitCode, string StandardOutput, string StandardError);

internal static class Program
{
    private static int Main(string[] args)
    {
        try
        {
            if (args is ["--probe"])
            {
                Console.WriteLine(Lab.Probe());
                return 0;
            }

            // Load the projection before Clojure resolves CLR types by name.
            _ = typeof(WslcService).Assembly;
            var loadString = ClrClojure.var("clojure.core", "load-string");
            loadString.invoke("(ns user (:import [Microsoft.WSL.Containers WslcService SessionSettings] [WslcClrLab Lab]))");

            if (args is ["--eval", var expression])
            {
                var result = loadString.invoke("(in-ns 'user)\n" + expression);
                ClrClojure.var("clojure.core", "prn").invoke(result);
                return 0;
            }

            if (args is ["--nrepl", var portText] && int.TryParse(portText, out var port)
                && port is >= 0 and <= 65535)
            {
                var exitCode = RunNrepl(port, loadString);
                // The alpha nREPL package leaves client futures alive after
                // stopping its listener. This standalone host owns the process:
                // finish server/port-file/lock cleanup before ending all clients.
                Environment.Exit(exitCode);
                return exitCode;
            }

            if (args.Length != 0)
            {
                Console.Error.WriteLine("Usage: WslcClrLab [--probe | --eval <Clojure form> | --nrepl <port>]");
                return 2;
            }

            Console.WriteLine("ClojureCLR + WSLc lab (Windows .NET host). Try (Lab/Probe).");
            loadString.invoke("(require 'clojure.main)");
            ClrClojure.var("clojure.main", "main").invoke();
            return 0;
        }
        catch (Exception exception)
        {
            Console.Error.WriteLine(exception);
            return 1;
        }
    }

    private static int RunNrepl(int port, clojure.lang.IFn loadString)
    {
        Directory.CreateDirectory(".local");
        using var instanceLock = new FileStream(Path.Combine(".local", "nrepl-host.lock"),
            FileMode.OpenOrCreate, FileAccess.ReadWrite, FileShare.None);
        // ClojureCLR discovers source resources in loaded assemblies.
        System.Reflection.Assembly.Load("clojure.tools.reader");
        System.Reflection.Assembly.Load("clojure.tools.nrepl");
        loadString.invoke(File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "dev", "nrepl.clj")));
        var start = ClrClojure.var("wslc-clr-lab.nrepl", "start!");
        var stop = ClrClojure.var("wslc-clr-lab.nrepl", "stop!");
        ConsoleCancelEventHandler onCancel = (_, e) => { e.Cancel = true; Lab.Stop(); };
        Console.CancelKeyPress += onCancel;
        try
        {
            start.invoke(port);
            Lab.Shutdown.Wait();
            return 0;
        }
        finally
        {
            stop.invoke();
            Console.CancelKeyPress -= onCancel;
        }
    }
}
