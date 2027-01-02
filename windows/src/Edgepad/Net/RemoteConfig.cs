using System.Reflection;

namespace Edgepad.Net;

/// <summary>Build-time switch and signalling server endpoint for direct remote access.</summary>
internal static class RemoteConfig
{
    /// <summary>
    /// The production signalling server origin (<c>wss://...</c>). Stays <see langword="null"/> until a production
    /// server is configured; null means remote access is off and nothing is constructed.
    /// </summary>
    public static readonly Uri? Server = null;

    /// <summary>True only when the executing assembly carries <c>AssemblyMetadata("Remote", "1")</c>.</summary>
    public static bool Enabled => IsEnabled(typeof(RemoteConfig).Assembly);

    /// <summary>True only when <paramref name="assembly"/> carries <c>AssemblyMetadata("Remote", "1")</c>.</summary>
    internal static bool IsEnabled(Assembly assembly) =>
        assembly.GetCustomAttributes<AssemblyMetadataAttribute>()
            .Any(attr => string.Equals(attr.Key, "Remote", StringComparison.Ordinal)
                && string.Equals(attr.Value, "1", StringComparison.Ordinal));
}
