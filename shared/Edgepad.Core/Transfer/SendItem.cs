namespace Edgepad.Transfer;

/// <summary>One file to send: where it is on this device, and the name the other device gets (<c>Top/sub/file.txt</c> in a folder).</summary>
internal readonly record struct SendItem(string Path, string WireName)
{
    /// <summary>A single file: its own name goes on the wire.</summary>
    public static SendItem Of(string path) => new(path, System.IO.Path.GetFileName(path));
}
