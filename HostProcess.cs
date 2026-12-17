using System;
using System.Diagnostics;
using System.Text;
using System.Threading;
using System.Threading.Tasks;

namespace WslcClrLab;

// Windows-side commands, independent of WSLc SDK sessions and application names.
public static class HostProcess
{
    public static HostProcessResult Run(string executable, string[] arguments, int timeoutMs)
        => RunAsync(executable, arguments, timeoutMs).GetAwaiter().GetResult();

    private static async Task<HostProcessResult> RunAsync(
        string executable, string[] arguments, int timeoutMs)
    {
        ArgumentException.ThrowIfNullOrWhiteSpace(executable);
        ArgumentNullException.ThrowIfNull(arguments);
        ArgumentOutOfRangeException.ThrowIfNegativeOrZero(timeoutMs);

        var start = new ProcessStartInfo(executable)
        {
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            StandardOutputEncoding = Encoding.UTF8,
            StandardErrorEncoding = Encoding.UTF8
        };
        foreach (var argument in arguments)
        {
            ArgumentNullException.ThrowIfNull(argument);
            start.ArgumentList.Add(argument);
        }

        var timer = Stopwatch.StartNew();
        using var process = Process.Start(start)
            ?? throw new InvalidOperationException("Unable to start host command.");
        // Drain both streams concurrently; large stderr must not block stdout.
        var stdout = process.StandardOutput.ReadToEndAsync();
        var stderr = process.StandardError.ReadToEndAsync();
        using var timeout = new CancellationTokenSource(timeoutMs);
        var timedOut = false;
        try
        {
            await process.WaitForExitAsync(timeout.Token).ConfigureAwait(false);
        }
        catch (OperationCanceledException) when (timeout.IsCancellationRequested)
        {
            timedOut = true;
            try { process.Kill(entireProcessTree: true); }
            catch (InvalidOperationException) when (process.HasExited) { }
            await process.WaitForExitAsync().ConfigureAwait(false);
        }

        var output = await stdout.ConfigureAwait(false);
        var error = await stderr.ConfigureAwait(false);
        return new HostProcessResult(process.ExitCode, output, error, timedOut,
            timer.ElapsedMilliseconds);
    }
}

public sealed record HostProcessResult(
    int ExitCode, string StandardOutput, string StandardError, bool TimedOut, long ElapsedMs);
