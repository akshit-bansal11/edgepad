using System.Text.Json;
using System.Text.Json.Serialization;
using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>A phone this laptop lets in from away.</summary>
/// <param name="Link">Its pairing id (<see cref="PairedLinks"/>).</param>
/// <param name="Dev">Its remote access device id.</param>
/// <param name="Pk">Its public key, base64url of 65 bytes.</param>
/// <param name="Listed">The server has listed it once: gone there now means removed.</param>
internal sealed record RemotePhone(string Link, string Dev, string Pk, bool Listed);

/// <summary>This laptop's remote access account.</summary>
internal sealed record RemoteRecord(int V, bool On, string AccountId, string Dev, IReadOnlyList<RemotePhone> Phones);

/// <summary>
/// Keeps the <see cref="RemoteRecord"/> in one file, sealed by <paramref name="protector"/> and never written
/// unsealed. A file that is missing, too long, cannot be opened or is not exactly a record this class would write
/// reads as null: remote access is off.
/// </summary>
internal sealed class RemoteStore(string path, IKeyProtector protector)
{
    public const string FileName = "remote.bin";

    public const int MaxPhones = 6;

    private const int MaxFileLength = 16 * 1024;

    private static readonly JsonSerializerOptions Json = new()
    {
        PropertyNamingPolicy = JsonNamingPolicy.CamelCase,
        UnmappedMemberHandling = JsonUnmappedMemberHandling.Disallow,
        AllowDuplicateProperties = false,
        RespectNullableAnnotations = true,
        RespectRequiredConstructorParameters = true,
    };

    public RemoteRecord? Load()
    {
        try
        {
            var file = new FileInfo(path);
            if (!file.Exists || file.Length > MaxFileLength || protector.Unprotect(File.ReadAllBytes(path)) is not { } plain)
            {
                return null;
            }

            var record = JsonSerializer.Deserialize<RemoteRecord>(plain, Json);
            return record is not null && IsValid(record) ? record : null;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or JsonException)
        {
            return null;
        }
    }

    /// <summary>False when the record is not well formed or could not be sealed or written; the old file stays.</summary>
    public bool Save(RemoteRecord record)
    {
        if (!IsValid(record) || protector.Protect(JsonSerializer.SerializeToUtf8Bytes(record, Json)) is not { } sealedBytes
            || sealedBytes.Length > MaxFileLength)
        {
            return false;
        }

        try
        {
            PrivateStorage.Replace(path, temp => File.WriteAllBytes(temp, sealedBytes));
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            return false;
        }
    }

    /// <summary>True when no record is left.</summary>
    public bool Wipe()
    {
        try
        {
            File.Delete(path);
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            return !File.Exists(path);
        }
    }

    private static bool IsValid(RemoteRecord record) =>
        record.V == 1
        && RemoteCrypto.IsId(record.AccountId)
        && RemoteCrypto.IsId(record.Dev)
        && record.Phones.Count <= MaxPhones
        && record.Phones.All(p => p is not null && RemoteCrypto.IsId(p.Link) && RemoteCrypto.IsId(p.Dev) && p.Dev != record.Dev && RemoteCrypto.IsPublicKey(p.Pk))
        && record.Phones.Select(p => p.Dev).Distinct(StringComparer.Ordinal).Count() == record.Phones.Count
        && record.Phones.Select(p => p.Link).Distinct(StringComparer.Ordinal).Count() == record.Phones.Count;
}
