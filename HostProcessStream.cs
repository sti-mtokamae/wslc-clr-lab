#nullable enable
using System;
using System.Collections.Concurrent;
using System.Diagnostics;
using System.IO;
using System.Text;
using System.Threading.Tasks;

namespace WslcClrLab;

// Owns only the Windows client process, never the container/server it talks to.
public sealed class HostProcessStream : IDisposable
{
    private static readonly ConcurrentDictionary<int, HostProcessStream> Active = new();
    private readonly Process process;
    private readonly int processId;
    private readonly int maxChars;
    private readonly object sync = new();
    private readonly StringBuilder stdout = new(), stderr = new();
    private readonly Task completion;
    private long stdoutDropped, stderrDropped;
    private bool cancelled, completed;
    private int? exitCode;
    private string? error;

    static HostProcessStream()
    {
        AppDomain.CurrentDomain.ProcessExit += (_, _) => StopAll();
    }

    public static HostProcessStream Start(string executable, string[] arguments, int maxChars)
    {
        ArgumentException.ThrowIfNullOrWhiteSpace(executable);
        ArgumentNullException.ThrowIfNull(arguments);
        if (maxChars is < 1 or > 1_000_000)
            throw new ArgumentOutOfRangeException(nameof(maxChars), "Use 1..1000000 chars per stream.");
        var start = new ProcessStartInfo(executable)
        {
            UseShellExecute = false, CreateNoWindow = true,
            RedirectStandardOutput = true, RedirectStandardError = true,
            StandardOutputEncoding = Encoding.UTF8, StandardErrorEncoding = Encoding.UTF8
        };
        foreach (var argument in arguments)
        {
            ArgumentNullException.ThrowIfNull(argument);
            start.ArgumentList.Add(argument);
        }
        var child = Process.Start(start)
            ?? throw new InvalidOperationException("Unable to start host command.");
        return new HostProcessStream(child, maxChars);
    }

    private HostProcessStream(Process process, int maxChars)
    {
        this.process = process;
        this.maxChars = maxChars;
        processId = process.Id;
        Active[processId] = this;
        completion = Task.Run(ObserveAsync);
    }

    private async Task DrainAsync(StreamReader reader, bool isError)
    {
        var buffer = new char[4096];
        int count;
        while ((count = await reader.ReadAsync(buffer.AsMemory()).ConfigureAwait(false)) != 0)
        {
            lock (sync)
            {
                var target = isError ? stderr : stdout;
                target.Append(buffer, 0, count);
                var remove = Math.Max(0, target.Length - maxChars);
                // Do not leave half a surrogate pair at the start of a tail.
                if (remove > 0 && remove < target.Length && char.IsLowSurrogate(target[remove])) remove++;
                if (remove > 0)
                {
                    target.Remove(0, remove);
                    if (isError) stderrDropped += remove; else stdoutDropped += remove;
                }
            }
        }
    }

    private async Task ObserveAsync()
    {
        var output = DrainAsync(process.StandardOutput, false);
        var errors = DrainAsync(process.StandardError, true);
        try
        {
            await process.WaitForExitAsync().ConfigureAwait(false);
            lock (sync) exitCode = process.ExitCode;
            await Task.WhenAll(output, errors).ConfigureAwait(false);
        }
        catch (Exception exception)
        {
            lock (sync) error = exception.GetType().Name + ": " + exception.Message;
        }
        finally
        {
            process.Dispose();
            lock (sync) completed = true;
            Active.TryRemove(processId, out _);
        }
    }

    public HostStreamSnapshot Snapshot()
    {
        lock (sync)
            return new HostStreamSnapshot(processId, completed, cancelled, exitCode,
                stdout.ToString(), stderr.ToString(), stdoutDropped, stderrDropped, error);
    }

    // Bounded cleanup; repeated calls retain the same final result.
    public HostStreamSnapshot Stop(int timeoutMs)
    {
        ArgumentOutOfRangeException.ThrowIfNegativeOrZero(timeoutMs);
        lock (sync)
        {
            if (!completed && exitCode is null)
            {
                try
                {
                    if (!process.HasExited)
                    {
                        process.Kill(entireProcessTree: true);
                        cancelled = true;
                    }
                }
                catch (InvalidOperationException) { /* Exit/dispose raced with Stop. */ }
            }
        }
        if (!completion.Wait(timeoutMs))
            throw new TimeoutException("Client cleanup is still pending; keep the handle and inspect/retry Stop.");
        return Snapshot();
    }

    public static int ActiveCount => Active.Count;

    public static void StopAll()
    {
        foreach (var stream in Active.Values)
            try { stream.Stop(5000); } catch { /* Best effort during host exit. */ }
    }

    public void Dispose() => Stop(5000);
}

public sealed record HostStreamSnapshot(int ProcessId, bool Completed, bool Cancelled,
    int? ExitCode, string StandardOutput, string StandardError,
    long DroppedOutputChars, long DroppedErrorChars, string? Error);
