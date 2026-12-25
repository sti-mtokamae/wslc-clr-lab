using ClrClojure = clojure.clr.api.Clojure;

if (args.Length > 0 && args[0] is "sample-put" or "sample-get")
    return ExplorationSample.Run(args);

if (args is not [var mode, var portText] || mode is not ("ready" or "query")
    || !int.TryParse(portText, out var port) || port is < 1 or > 65535)
{
    Console.Error.WriteLine("Usage: XtdbSmoke <ready|query> <loopback-port>");
    return 2;
}

try
{
    _ = typeof(Npgsql.NpgsqlConnection).Assembly;
    ClrClojure.var("clojure.core", "load-file")
        .invoke(Path.Combine(AppContext.BaseDirectory, "query.clj"));
    var result = ClrClojure.var("xtdb-smoke.query", "run!").invoke(port, mode);
    ClrClojure.var("clojure.core", "prn").invoke(result);
    return 0;
}
catch (Exception exception)
{
    Console.Error.WriteLine(exception.GetBaseException().Message);
    return 1;
}
