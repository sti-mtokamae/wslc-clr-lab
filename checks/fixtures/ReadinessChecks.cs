#nullable enable
using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using WslcClrLab;

public static class ReadinessChecks
{
    private static int assertions;
    private static void Check(bool value, string message)
    {
        assertions++;
        if (!value) throw new Exception(message);
    }
    private static ReadinessProcessResult Output(int code, string text = "", bool timeout = false)
        => new ReadinessProcessResult(code, text, "fixture-stderr", timeout, 0);
    private static ReadinessProcessResult Inspect(string id = "fixed-id", bool running = true)
        => Output(0, "[{\"Id\":\"" + id + "\",\"Name\":\"fixture\",\"State\":{\"Running\":"
            + (running ? "true" : "false") + ",\"Status\":\"fixture-state\"},\"Config\":{\"Secret\":\"not-retained\"}}]");
    private static ReadinessPlan Plan()
    {
        var plan = HostReadiness.PostgresPlan("alias");
        plan.TimeoutMs = 2000; plan.IntervalMs = 1; plan.ProbeTimeoutMs = 500;
        return plan;
    }
    private static bool IsInspect(ReadinessCommand command) => command.Arguments[0] == "inspect";

    public static int Synthetic()
    {
        assertions = 0;
        int probes = 0;
        var commands = new List<ReadinessCommand>();
        var result = HostReadiness.Wait(Plan(), command =>
        {
            commands.Add(command);
            return IsInspect(command) ? Inspect() : Output(++probes == 1 ? 2 : 0);
        });
        Check(result.Ok && result.Status == "succeeded" && result.Attempts == 2, "retry then ready");
        Check(commands[0].Arguments.Last() == "alias" && commands[2].Arguments.Last() == "fixed-id", "pin inspect ID");
        Check(commands.Where(c => !IsInspect(c)).All(c => c.Arguments[1] == "fixed-id"), "exec by pinned ID");
        Check(commands.All(c => c.TimeoutMs > 0 && c.TimeoutMs <= 500), "positive clipped probe budgets");
        Check(result.Observations[0].Retryable && result.Observations[0].Retried, "actual retry flag");
        Check(!result.LastCheck!.Retryable && !result.LastCheck.Retried && result.LastCheck.Ready, "success never retries");
        Check(result.LastCheck.Precheck!.Stdout == "", "inspect JSON not retained");
        Check(result.LastCheck.Stderr == "fixture-stderr", "probe stderr retained");
        Check(result.LastCheck.Command!.Arguments.Contains("pg_isready"), "readiness command");

        int calls = 0;
        result = HostReadiness.Wait(Plan(), _ => { calls++; return Inspect(running: false); });
        Check(calls == 1 && result.Status == "skipped" && result.Reason == "container-not-running", "stopped skip no exec");
        Check(result.LastCheck!.Command == null && result.LastCheck.ExitCode == null, "skipped has no exec exit code");
        result = HostReadiness.Wait(Plan(), _ => Output(7));
        Check(result.Reason == "inspection-failed" && result.Status == "failed" && result.Attempts == 1, "inspect failure terminal");
        foreach (var text in new[] { "not-json", "[]", "[{},{}]", "[{\"Id\":\"x\",\"State\":{}}]" })
        {
            result = HostReadiness.Wait(Plan(), _ => Output(0, text));
            Check(result.Reason == "invalid-inspection" && result.Attempts == 1, "invalid inspect " + text);
        }
        int inspections = 0;
        result = HostReadiness.Wait(Plan(), command => IsInspect(command)
            ? Inspect(++inspections == 1 ? "fixed-id" : "replacement") : Output(2));
        Check(result.Reason == "target-changed" && result.Attempts == 2, "target replacement rejected");
        result = HostReadiness.Wait(Plan(), command => IsInspect(command) ? Inspect() : Output(127));
        Check(result.Reason == "probe-failed" && result.Attempts == 1, "fatal pg exit no retry");
        Check(result.LastCheck!.ExitCode == 127, "probe failure exit retained");
        result = HostReadiness.Wait(Plan(), _ => throw new InvalidOperationException("runner-fixture"));
        Check(result.Reason == "inspection-failed" && result.LastCheck!.Error == "runner-fixture", "start exception as result");
        result = HostReadiness.Wait(Plan(), command => IsInspect(command) ? Inspect()
            : throw new InvalidOperationException("exec-fixture"));
        Check(result.Reason == "probe-failed" && result.LastCheck!.Error == "exec-fixture", "exec exception as result");

        var latePlan = Plan(); latePlan.TimeoutMs = 40;
        result = HostReadiness.Wait(latePlan, _ => { Thread.Sleep(70); return Inspect(); });
        Check(result.Reason == "timeout" && result.LastCheck!.Command == null, "inspect uses remaining per-probe budget");
        Check(!result.LastCheck!.Retried, "no claimed retry after deadline");
        var lateReady = Plan(); lateReady.TimeoutMs = 70;
        result = HostReadiness.Wait(lateReady, command =>
        { if (IsInspect(command)) return Inspect(); Thread.Sleep(100); return Output(0); });
        Check(!result.Ok && result.TimedOut && result.LastCheck!.Ready, "global deadline wins over late ready");

        var history = Plan(); history.TimeoutMs = 1300;
        result = HostReadiness.Wait(history, command => IsInspect(command) ? Inspect() : Output(2));
        Check(result.Attempts > 32 && result.Observations.Length == 32, "bounded history exercised");
        Check(result.DroppedObservations == result.Attempts - 32, "dropped count");
        Check(result.Observations.Take(31).All(c => c.Retried) && !result.LastCheck!.Retried, "history actual retry flags");

        var original = Plan();
        result = HostReadiness.Wait(original, command =>
        { original.TimeoutMs = 1; return IsInspect(command) ? Inspect() : Output(0); });
        Check(result.Ok && result.Plan.TimeoutMs == 2000, "plan snapshot independent of caller mutation");
        var bad = Plan(); bad.TimeoutMs = 0;
        calls = 0;
        try { HostReadiness.Wait(bad, _ => { calls++; return Inspect(); }); Check(false, "invalid plan accepted"); }
        catch (ArgumentOutOfRangeException) { Check(calls == 0, "validate before runner"); }
        foreach (var url in new[] { "relative", "ftp://localhost/", "http://user:pass@localhost/" })
        {
            try { HostReadiness.HttpPlan(url, new[] { 200 }); Check(false, "invalid url accepted"); }
            catch (ArgumentException) { Check(true, "invalid URL rejected"); }
        }
        foreach (var statuses in new[] { Array.Empty<int>(), new[] { 99 }, new[] { 600 } })
        {
            try { HostReadiness.HttpPlan("http://127.0.0.1/", statuses); Check(false, "invalid statuses accepted"); }
            catch (ArgumentException) { Check(true, "invalid status rejected"); }
        }
        return assertions;
    }
}
