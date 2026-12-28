namespace Edgepad.Macros;

/// <summary>Macro search's second try, for a query that no name holds: one letter wrong, missing or extra.</summary>
internal static class NearName
{
    /// <summary>Shorter than this, one wrong letter would match nearly every name.</summary>
    private const int Least = 3;

    public static bool Holds(string name, string query)
    {
        if (query.Length < Least)
        {
            return false;
        }

        // Edit distance of the query to any stretch of the name: a row per character of the name, kept as one column.
        var cost = Enumerable.Range(0, query.Length + 1).ToArray();
        foreach (var letter in name)
        {
            var diagonal = 0;
            for (var i = 1; i <= query.Length; i++)
            {
                var same = char.ToUpperInvariant(query[i - 1]) == char.ToUpperInvariant(letter);
                var next = Math.Min(diagonal + (same ? 0 : 1), Math.Min(cost[i], cost[i - 1]) + 1);
                diagonal = cost[i];
                cost[i] = next;
            }

            if (cost[query.Length] <= 1)
            {
                return true;
            }
        }

        return false;
    }
}
