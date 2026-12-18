using System.Security.Cryptography;

namespace Edgepad.Transfer;

/// <summary>
/// The file digest with <c>bigfiles</c> in force: SHA-256 over the SHA-256 of each <see cref="BlockBytes"/> block, joined in
/// order, the last block short. A file is then checked a block at a time, so a resume trusts the blocks it already has
/// digests for and re-reads only the unfinished tail. Held to <c>protocol/transfer-vectors.txt</c>, which the Kotlin and Swift twins read too.
/// </summary>
internal static class BlockDigest
{
    public const int BlockBytes = 8 * 1024 * 1024;

    /// <summary>The file digest from the block digests, in order. No blocks (an empty file) is SHA-256 of nothing.</summary>
    public static byte[] Combine(IEnumerable<byte[]> blockDigests)
    {
        using var hash = IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
        foreach (var digest in blockDigests)
        {
            hash.AppendData(digest);
        }

        return hash.GetHashAndReset();
    }

    /// <summary>
    /// The digest of each block of <paramref name="stream"/> from where it stands to its end, or to <paramref name="size"/>
    /// bytes when that comes first (a file that grew after its size was announced), read one block at a time.
    /// </summary>
    public static IEnumerable<byte[]> Of(Stream stream, int blockBytes, long size = long.MaxValue)
    {
        var buffer = new byte[blockBytes];
        while (size > 0)
        {
            var want = (int)Math.Min(blockBytes, size);
            var read = stream.ReadAtLeast(buffer.AsSpan(0, want), want, throwOnEndOfStream: false);
            if (read == 0)
            {
                yield break;
            }

            size -= read;
            yield return SHA256.HashData(buffer.AsSpan(0, read));
        }
    }
}

/// <summary>
/// Takes a file's bytes as they come, in any pieces, and keeps the digest of each block as it fills. <see cref="Final"/> is the
/// <see cref="BlockDigest"/> of all of it, the unfinished block included.
/// </summary>
internal sealed class BlockHasher(int blockBytes) : IDisposable
{
    private readonly IncrementalHash block = IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
    private int filled;

    /// <summary>The digests of the finished blocks, in order.</summary>
    public List<byte[]> Done { get; } = [];

    /// <summary>Takes the next bytes; <paramref name="finished"/> hears each block digest as its block fills.</summary>
    public void Append(ReadOnlySpan<byte> data, Action<byte[]>? finished = null)
    {
        while (!data.IsEmpty)
        {
            var take = Math.Min(data.Length, blockBytes - filled);
            block.AppendData(data[..take]);
            filled += take;
            data = data[take..];
            if (filled == blockBytes)
            {
                var digest = block.GetHashAndReset();
                filled = 0;
                Done.Add(digest);
                finished?.Invoke(digest);
            }
        }
    }

    public byte[] Final() => BlockDigest.Combine(filled > 0 ? [.. Done, block.GetCurrentHash()] : Done);

    public void Dispose() => block.Dispose();
}
