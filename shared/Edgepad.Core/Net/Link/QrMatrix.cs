using QRCoder;

namespace Edgepad.Net;

/// <summary>
/// The modules of a QR code for the Windows and Linux "Pair a phone" windows, which each draw them their own way.
/// QRCoder only encodes here; none of its renderers is used, so no imaging library comes with it.
/// </summary>
internal static class QrMatrix
{
    /// <summary>Row by row, true for a dark module, the four-module quiet zone included. Error correction M.</summary>
    public static bool[][] Of(string text)
    {
        using var generator = new QRCodeGenerator();
        using var data = generator.CreateQrCode(text, QRCodeGenerator.ECCLevel.M);
        return [.. data.ModuleMatrix.Select(row => Enumerable.Range(0, row.Length).Select(x => row[x]).ToArray())];
    }
}
