using System.Security.Cryptography;
using System.Text.Json;
using Npgsql;
using NpgsqlTypes;

internal static class ExplorationSample
{
    private const string Owner = "wslc-clr-lab";
    private const string Source = "notebooks/wslc_wait.clj";

    public static int Run(string[] args)
    {
        if (args is not [var mode, var portText, var id, var root] ||
            !int.TryParse(portText, out var port) || port is < 1024 or > 65535 ||
            string.IsNullOrWhiteSpace(id) || id.Length > 200)
        {
            Console.Error.WriteLine("Usage: XtdbSmoke <sample-put|sample-get> <port> <local-id> <repository-root>");
            return 2;
        }

        try
        {
            using var connection = new NpgsqlConnection(new NpgsqlConnectionStringBuilder
            {
                Host = "127.0.0.1", Port = port, Database = "xtdb", Username = "xtdb", Password = "xtdb",
                SslMode = SslMode.Disable, GssEncryptionMode = GssEncryptionMode.Disable,
                Pooling = false, Timeout = 20, CommandTimeout = 60
            }.ConnectionString);
            connection.Open();
            using (var check = Command(connection, "SELECT current_setting('xtdb.version')"))
                if (check.ExecuteScalar() is not "2.2.1") throw new InvalidOperationException("Expected XTDB 2.2.1.");

            var key = $"{Owner}:{id}";
            using var table = Command(connection, """
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name = 'lab_exploration_sample'
                """);
            var tableExists = table.ExecuteScalar() is string;
            var existing = tableExists ? Find(connection, key) : null;
            if (mode == "sample-get")
            {
                Emit(existing is null ? new { status = "not-found" } : new { status = "ok", sample = existing });
                return 0;
            }

            var hash = Convert.ToHexString(SHA256.HashData(File.ReadAllBytes(Path.Combine(root, Source)))).ToLowerInvariant();
            var expected = new Sample(Owner, id, "recipe", "Wait for a WSLc container state", Source, hash);
            if (existing is not null && existing != expected)
                throw new InvalidOperationException("Existing sample differs. Review the input before replacing it.");

            if (existing is null)
            {
                using var transaction = connection.BeginTransaction();
                using var guard = tableExists
                    ? Command(connection, "ASSERT NOT EXISTS (SELECT 1 FROM lab_exploration_sample WHERE _id = $1)", key)
                    : Command(connection, """
                        ASSERT NOT EXISTS (SELECT 1 FROM information_schema.tables
                        WHERE table_schema = 'public' AND table_name = 'lab_exploration_sample')
                        """);
                guard.Transaction = transaction;
                guard.ExecuteNonQuery();
                using var put = Command(connection, """
                    INSERT INTO lab_exploration_sample (_id, repo_key, local_id, kind, title, source_path, input_sha256)
                    VALUES ($1, $2, $3, $4, $5, $6, $7)
                    """, key, expected.RepoKey, expected.LocalId, expected.Kind, expected.Title, expected.SourcePath, expected.InputSha256);
                put.Transaction = transaction;
                put.ExecuteNonQuery();
                transaction.Commit();
            }
            if (Find(connection, key) != expected) throw new InvalidOperationException("Sample did not match after commit.");
            Emit(new { status = existing is null ? "inserted" : "unchanged", sample = expected });
            return 0;
        }
        catch (Exception error)
        {
            Console.Error.WriteLine(error.Message);
            return 1;
        }
    }

    private static Sample? Find(NpgsqlConnection connection, string key)
    {
        using var query = Command(connection, """
            SELECT repo_key, local_id, kind, title, source_path, input_sha256
            FROM lab_exploration_sample WHERE _id = $1
            """, key);
        using var row = query.ExecuteReader();
        if (!row.Read()) return null;
        var result = new Sample(row.GetString(0), row.GetString(1), row.GetString(2),
            row.GetString(3), row.GetString(4), row.GetString(5));
        if (row.Read()) throw new InvalidOperationException("Duplicate sample key.");
        return result;
    }

    private static NpgsqlCommand Command(NpgsqlConnection connection, string sql, params string[] values)
    {
        var command = new NpgsqlCommand(sql, connection);
        foreach (var value in values)
            command.Parameters.Add(new NpgsqlParameter { NpgsqlDbType = NpgsqlDbType.Text, Value = value });
        return command;
    }

    private static void Emit(object result) => Console.WriteLine(JsonSerializer.Serialize(result,
        new JsonSerializerOptions { PropertyNamingPolicy = JsonNamingPolicy.CamelCase }));

    private sealed record Sample(string RepoKey, string LocalId, string Kind, string Title, string SourcePath, string InputSha256);
}
