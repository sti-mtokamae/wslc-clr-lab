#nullable enable
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Linq;
using System.Net.Http;
using System.Text.Json;
using System.Threading;

namespace WslcClrLab;

// No dependency on the host executable: PowerShell can compile this source alone.
// The caller supplies process execution; all deadlines, probes and retry policy live here.
public sealed class ReadinessPlan
{
    public string Kind { get; set; } = "http";
    public string Container { get; set; } = "";
    public string Host { get; set; } = "127.0.0.1";
    public int Port { get; set; } = 5432;
    public string User { get; set; } = "postgres";
    public string Database { get; set; } = "postgres";
    public string Url { get; set; } = "";
    public int[] ExpectedStatuses { get; set; } = Array.Empty<int>();
    public string Executable { get; set; } = "wslc.exe";
    public int TimeoutMs { get; set; } = 5000;
    public int IntervalMs { get; set; } = 250;
    public int ProbeTimeoutMs { get; set; } = 1000;

    internal ReadinessPlan Snapshot() => new ReadinessPlan
    {
        Kind = Kind, Container = Container, Host = Host, Port = Port, User = User,
        Database = Database, Url = Url, Executable = Executable,
        ExpectedStatuses = ExpectedStatuses?.ToArray() ?? Array.Empty<int>(),
        TimeoutMs = TimeoutMs, IntervalMs = IntervalMs, ProbeTimeoutMs = ProbeTimeoutMs
    };
}

public sealed record ReadinessCommand(string Executable, string[] Arguments, int TimeoutMs);
public sealed record ReadinessProcessResult(
    int ExitCode, string Stdout, string Stderr, bool TimedOut, long ElapsedMs)
{
    public bool Ok => !TimedOut && ExitCode == 0;
}
public sealed record ReadinessContainer(string Id, string Name, string State);

public sealed class ReadinessCheck
{
    public bool Ready { get; internal set; }
    public bool Retryable { get; internal set; }
    public bool Retried { get; internal set; }
    public string Reason { get; internal set; } = "";
    public long ElapsedMs { get; internal set; }
    public ReadinessContainer? Container { get; internal set; }
    public ReadinessProcessResult? Precheck { get; internal set; }
    public ReadinessCommand? Command { get; internal set; }
    public int? ExitCode { get; internal set; }
    public string Stdout { get; internal set; } = "";
    public string Stderr { get; internal set; } = "";
    public bool TimedOut { get; internal set; }
    public int? StatusCode { get; internal set; }
    public string? Error { get; internal set; }
}

public sealed class ReadinessResult
{
    public ReadinessPlan Plan { get; }
    public string Status { get; }
    public bool Ok => Reason == "ready";
    public string Reason { get; }
    public bool TimedOut => Reason == "timeout";
    public int Attempts { get; }
    public long ElapsedMs { get; }
    public ReadinessCheck[] Observations { get; }
    public ReadinessCheck? LastCheck => Observations.LastOrDefault();
    public int DroppedObservations => Attempts - Observations.Length;

    internal ReadinessResult(ReadinessPlan plan, string reason, int attempts,
        long elapsedMs, List<ReadinessCheck> observations)
    {
        Plan = plan; Reason = reason; Attempts = attempts; ElapsedMs = elapsedMs;
        Observations = observations.ToArray();
        Status = reason == "ready" ? "succeeded" : reason == "timeout" ? "timed-out"
            : reason == "container-not-running" ? "skipped" : "failed";
    }
}

public static class HostReadiness
{
    public static ReadinessPlan HttpPlan(string url, int[] expectedStatuses)
    {
        var plan = new ReadinessPlan { Url = url, ExpectedStatuses = expectedStatuses };
        Validate(plan);
        return plan;
    }

    public static ReadinessPlan PostgresPlan(string container)
    {
        var plan = new ReadinessPlan { Kind = "postgres", Container = container, ProbeTimeoutMs = 2000 };
        Validate(plan);
        return plan;
    }

    private static void Token(string value, string name)
    {
        if (string.IsNullOrWhiteSpace(value) || value.StartsWith("-", StringComparison.Ordinal))
            throw new ArgumentException("Specify a nonempty value that is not an option", name);
    }

    private static void Validate(ReadinessPlan plan)
    {
        ArgumentNullException.ThrowIfNull(plan);
        if (plan.TimeoutMs <= 0 || plan.IntervalMs <= 0 || plan.ProbeTimeoutMs <= 0)
            throw new ArgumentOutOfRangeException(nameof(plan), "Timeouts and interval must be positive Int32 values");
        if (plan.Kind == "http")
        {
            if (!Uri.TryCreate(plan.Url, UriKind.Absolute, out var uri)
                || !(uri.Scheme == "http" || uri.Scheme == "https") || uri.UserInfo.Length != 0)
                throw new ArgumentException("Specify an absolute http(s) URL without embedded credentials");
            if (plan.ExpectedStatuses == null || plan.ExpectedStatuses.Length == 0
                || plan.ExpectedStatuses.Any(code => code < 100 || code > 599))
                throw new ArgumentException("Specify expected HTTP status codes in 100..599");
        }
        else if (plan.Kind == "postgres")
        {
            Token(plan.Container, nameof(plan.Container));
            Token(plan.Host, nameof(plan.Host)); Token(plan.User, nameof(plan.User));
            Token(plan.Database, nameof(plan.Database));
            ArgumentException.ThrowIfNullOrWhiteSpace(plan.Executable);
            if (plan.Port < 1 || plan.Port > 65535) throw new ArgumentOutOfRangeException(nameof(plan.Port));
        }
        else throw new ArgumentException("Unknown readiness kind", nameof(plan.Kind));
    }

    public static ReadinessResult Wait(ReadinessPlan plan) => Wait(plan, null);

    public static ReadinessResult Wait(ReadinessPlan plan,
        Func<ReadinessCommand, ReadinessProcessResult>? runner)
    {
        ArgumentNullException.ThrowIfNull(plan);
        plan = plan.Snapshot();
        Validate(plan);
        if (plan.Kind == "postgres" && runner == null) throw new ArgumentNullException(nameof(runner));
        using var handler = new HttpClientHandler { AllowAutoRedirect = false, UseCookies = false,
            UseDefaultCredentials = false };
        using var client = new HttpClient(handler) { Timeout = System.Threading.Timeout.InfiniteTimeSpan };
        var timer = Stopwatch.StartNew();
        var observations = new List<ReadinessCheck>();
        string? pinnedId = null;
        int attempts = 0;
        ReadinessResult Finish(string reason) => new ReadinessResult(plan, reason, attempts,
            timer.ElapsedMilliseconds, observations);
        while (true)
        {
            long remaining = plan.TimeoutMs - timer.ElapsedMilliseconds;
            if (remaining <= 0) return Finish("timeout");
            if (observations.Count > 0) observations[observations.Count - 1].Retried = true;
            int budget = (int)Math.Min(remaining, plan.ProbeTimeoutMs);
            var check = plan.Kind == "http" ? CheckHttp(client, plan, budget)
                : CheckPostgres(plan, pinnedId, budget, runner!);
            attempts++;
            check.ElapsedMs = timer.ElapsedMilliseconds;
            observations.Add(check);
            if (observations.Count > 32) observations.RemoveAt(0);
            pinnedId ??= check.Container?.Id;
            remaining = plan.TimeoutMs - timer.ElapsedMilliseconds;
            if (remaining <= 0) return Finish("timeout");
            if (check.Ready) return Finish("ready");
            if (!check.Retryable) return Finish(check.Reason);
            Thread.Sleep((int)Math.Min(remaining, plan.IntervalMs));
        }
    }

    private static ReadinessCheck CheckHttp(HttpClient client, ReadinessPlan plan, int budget)
    {
        try
        {
            using var timeout = new CancellationTokenSource(budget);
            using var response = client.GetAsync(plan.Url, HttpCompletionOption.ResponseHeadersRead,
                timeout.Token).GetAwaiter().GetResult();
            int code = (int)response.StatusCode;
            bool ready = plan.ExpectedStatuses.Contains(code);
            return new ReadinessCheck { Ready = ready, Retryable = !ready,
                Reason = "http-response", StatusCode = code };
        }
        catch (OperationCanceledException)
        {
            return new ReadinessCheck { Retryable = true, TimedOut = true, Reason = "probe-timeout" };
        }
        catch (HttpRequestException error)
        {
            return new ReadinessCheck { Retryable = true, Reason = "http-request-failed", Error = error.Message };
        }
    }

    private static ReadinessCheck CheckPostgres(ReadinessPlan plan, string? pinnedId, int budget,
        Func<ReadinessCommand, ReadinessProcessResult> runner)
    {
        var timer = Stopwatch.StartNew();
        var check = new ReadinessCheck();
        var inspectCommand = new ReadinessCommand(plan.Executable,
            new[] { "inspect", "--type", "container", pinnedId ?? plan.Container }, budget);
        ReadinessProcessResult inspection;
        try { inspection = runner(inspectCommand) ?? throw new InvalidOperationException("Null process result"); }
        catch (Exception error)
        {
            check.Reason = "inspection-failed"; check.Error = error.Message; return check;
        }
        // Inspect stdout may contain environment values. Retain only the selected summary.
        check.Precheck = inspection with { Stdout = "" };
        if (inspection.TimedOut)
        {
            check.Reason = "probe-timeout"; check.TimedOut = check.Retryable = true; return check;
        }
        if (!inspection.Ok) { check.Reason = "inspection-failed"; return check; }
        bool running;
        try
        {
            using var document = JsonDocument.Parse(inspection.Stdout);
            var root = document.RootElement;
            if (root.ValueKind != JsonValueKind.Array || root.GetArrayLength() != 1)
                throw new FormatException("Inspect must return exactly one container");
            var item = root[0];
            var id = item.GetProperty("Id").GetString();
            if (string.IsNullOrWhiteSpace(id)) throw new FormatException("Inspect returned no ID");
            var state = item.GetProperty("State");
            running = state.GetProperty("Running").GetBoolean();
            var name = item.TryGetProperty("Name", out var nameValue) ? nameValue.GetString() ?? "" : "";
            var status = state.TryGetProperty("Status", out var statusValue) ? statusValue.GetString() ?? "" : "";
            check.Container = new ReadinessContainer(id, name, status);
        }
        catch (Exception error) when (error is JsonException || error is FormatException
            || error is KeyNotFoundException || error is InvalidOperationException)
        {
            check.Reason = "invalid-inspection"; check.Error = error.Message; return check;
        }
        if (pinnedId != null && check.Container.Id != pinnedId)
        { check.Reason = "target-changed"; return check; }
        if (!running) { check.Reason = "container-not-running"; return check; }
        long remaining = budget - timer.ElapsedMilliseconds;
        if (remaining <= 0)
        { check.Reason = "probe-timeout"; check.TimedOut = check.Retryable = true; return check; }
        check.Command = new ReadinessCommand(plan.Executable,
            new[] { "exec", check.Container.Id, "pg_isready", "-h", plan.Host, "-p", plan.Port.ToString(),
                "-U", plan.User, "-d", plan.Database, "-t", "1" }, (int)remaining);
        ReadinessProcessResult result;
        try { result = runner(check.Command) ?? throw new InvalidOperationException("Null process result"); }
        catch (Exception error)
        { check.Reason = "probe-failed"; check.Error = error.Message; return check; }
        check.ExitCode = result.ExitCode; check.Stdout = result.Stdout; check.Stderr = result.Stderr;
        check.TimedOut = result.TimedOut; check.Ready = result.Ok;
        check.Retryable = result.TimedOut || result.ExitCode == 1 || result.ExitCode == 2;
        check.Reason = result.TimedOut ? "probe-timeout" : result.Ok ? "accepting-connections"
            : result.ExitCode == 1 ? "rejecting-connections" : result.ExitCode == 2 ? "no-response" : "probe-failed";
        return check;
    }
}
