using System.Buffers.Binary;

namespace Edgepad.Transfer;

/// <summary>
/// The block digests of a part file, kept beside it as <c>name.size.part.blocks</c> so a resume re-reads only the unfinished
/// tail block. A 16-byte header (the part's length and last-write time in ticks, little-endian), then 32 bytes per finished
/// block. The header is written only when the part is closed; while it is open it says "unsealed", so a part left by a crash,
/// or changed since it was closed, does not match and is hashed again in full.
/// <para>
/// The digests are trusted as they were taken when the blocks first arrived: the link's encryption covered them in transit,
/// and the length and time catch a part that was written to since. A part damaged on disk without either changing is not caught.
/// </para>
/// </summary>
internal sealed class PartSidecar : IDisposable
{
    public const string Extension = ".blocks";

    private const int HeaderBytes = 16;
    private const int DigestBytes = 32;
    private const long Unsealed = -1;

    private readonly string partPath;
    private FileStream? file;

    private PartSidecar(string partPath, FileStream file)
    {
        this.partPath = partPath;
        this.file = file;
    }

    private string SidecarPath => partPath + Extension;

    /// <summary>
    /// The digests of the whole blocks of the part at <paramref name="partPath"/>, or null when there is no sidecar or it does
    /// not match the part as it is now. Read before the part is opened.
    /// </summary>
    public static List<byte[]>? Load(string partPath, int blockBytes)
    {
        try
        {
            var part = new FileInfo(partPath);
            var bytes = File.ReadAllBytes(partPath + Extension);
            if (!part.Exists || bytes.Length < HeaderBytes || (bytes.Length - HeaderBytes) % DigestBytes != 0)
            {
                return null;
            }

            var count = (bytes.Length - HeaderBytes) / DigestBytes;
            if (BinaryPrimitives.ReadInt64LittleEndian(bytes) != part.Length
                || BinaryPrimitives.ReadInt64LittleEndian(bytes.AsSpan(8)) != part.LastWriteTimeUtc.Ticks
                || count != part.Length / blockBytes)
            {
                return null;
            }

            return [.. Enumerable.Range(0, count).Select(i => bytes.AsSpan(HeaderBytes + (i * DigestBytes), DigestBytes).ToArray())];
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            return null;
        }
    }

    /// <summary>
    /// A new, unsealed sidecar for the part, holding <paramref name="digests"/> so far. Null when it cannot be written: the
    /// transfer goes on without one, and a later resume hashes the part in full.
    /// </summary>
    public static PartSidecar? Create(string partPath, IEnumerable<byte[]> digests)
    {
        FileStream? file = null;
        try
        {
            file = new FileStream(partPath + Extension, FileMode.Create, FileAccess.Write, FileShare.None);
            Span<byte> header = stackalloc byte[HeaderBytes];
            header.Clear();
            BinaryPrimitives.WriteInt64LittleEndian(header, Unsealed);
            file.Write(header);
            foreach (var digest in digests)
            {
                file.Write(digest);
            }

            return new PartSidecar(partPath, file);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            file?.Dispose();
            return null;
        }
    }

    /// <summary>Appends the digest of the next finished block. A write that fails drops the sidecar.</summary>
    public void Add(byte[] digest)
    {
        try
        {
            file?.Write(digest);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Delete();
        }
    }

    /// <summary>The part is closed and kept: the header now vouches for its length and time. A write that fails drops the sidecar.</summary>
    public void Seal()
    {
        if (file is null)
        {
            return;
        }

        try
        {
            var part = new FileInfo(partPath);
            Span<byte> header = stackalloc byte[HeaderBytes];
            BinaryPrimitives.WriteInt64LittleEndian(header, part.Length);
            BinaryPrimitives.WriteInt64LittleEndian(header[8..], part.LastWriteTimeUtc.Ticks);

            // The digests reach the disk before the header that vouches for them.
            file.Flush(flushToDisk: true);
            file.Position = 0;
            file.Write(header);
            file.Dispose();
            file = null;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Delete();
        }
    }

    /// <summary>The part is gone (saved or deleted), or the sidecar failed: it goes too.</summary>
    public void Delete()
    {
        Dispose();
        try
        {
            File.Delete(SidecarPath);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // A sidecar that will not delete is purged by age with the parts.
        }
    }

    public void Dispose()
    {
        try
        {
            file?.Dispose();
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // A full disk refused the last of the buffer; the file is closed all the same.
        }

        file = null;
    }
}
