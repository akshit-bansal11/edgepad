namespace Edgepad.Streaming;

/// <summary>
/// Scales a BGRA picture (bilinear) into NV12, limited range: BT.709 from 720 lines up, BT.601 below, which is what a
/// decoder assumes for those sizes.
/// </summary>
internal static class Nv12
{
    // Y, U and V weights of red, green and blue, times 65536.
    private static readonly int[] Bt601 = [16829, 33039, 6416, -9714, -19071, 28784, 28784, -24103, -4681];
    private static readonly int[] Bt709 = [11966, 40254, 4064, -6596, -22189, 28784, 28784, -26145, -2639];

    public static unsafe void FromBgra(ReadOnlySpan<byte> bgra, int stride, int sw, int sh, Span<byte> nv12, int dw, int dh)
    {
        ArgumentOutOfRangeException.ThrowIfLessThan(stride, sw * 4);
        ArgumentOutOfRangeException.ThrowIfLessThan(bgra.Length, (stride * (sh - 1)) + (sw * 4));
        ArgumentOutOfRangeException.ThrowIfLessThan(nv12.Length, dw * dh * 3 / 2);
        ArgumentOutOfRangeException.ThrowIfNotEqual((dw | dh) & 1, 0);

        var k = dh >= 720 ? Bt709 : Bt601;

        // Source columns in 24.8 fixed point, sampled at pixel centres.
        var columns = new int[dw];
        for (var x = 0; x < dw; x++)
        {
            columns[x] = Position(x, sw, dw);
        }

        fixed (byte* source = bgra)
        fixed (byte* target = nv12)
        {
            for (var y = 0; y < dh; y += 2)
            {
                var chroma = target + (dw * dh) + (y / 2 * dw);
                for (var x = 0; x < dw; x += 2)
                {
                    int red = 0, green = 0, blue = 0;
                    for (var j = 0; j < 2; j++)
                    {
                        var at = Position(y + j, sh, dh);
                        var top = source + ((at >> 8) * stride);
                        var below = source + (Math.Min((at >> 8) + 1, sh - 1) * stride);
                        var fy = at & 255;
                        for (var i = 0; i < 2; i++)
                        {
                            var column = columns[x + i];
                            var left = (column >> 8) * 4;
                            var right = Math.Min((column >> 8) + 1, sw - 1) * 4;
                            var fx = column & 255;
                            var b = Mix(top, below, left, right, fx, fy);
                            var g = Mix(top, below, left + 1, right + 1, fx, fy);
                            var r = Mix(top, below, left + 2, right + 2, fx, fy);
                            target[((y + j) * dw) + x + i] = (byte)(16 + (((k[0] * r) + (k[1] * g) + (k[2] * b) + 32768) >> 16));
                            red += r;
                            green += g;
                            blue += b;
                        }
                    }

                    chroma[x] = (byte)(128 + (((k[3] * red) + (k[4] * green) + (k[5] * blue) + 131072) >> 18));
                    chroma[x + 1] = (byte)(128 + (((k[6] * red) + (k[7] * green) + (k[8] * blue) + 131072) >> 18));
                }
            }
        }
    }

    private static int Position(int i, int from, int to) =>
        (int)Math.Clamp((((2L * i) + 1) * from * 128 / to) - 128, 0, (from - 1) * 256L);

    private static unsafe int Mix(byte* top, byte* below, int left, int right, int fx, int fy)
    {
        var upper = (top[left] * (256 - fx)) + (top[right] * fx);
        var lower = (below[left] * (256 - fx)) + (below[right] * fx);
        return ((upper * (256 - fy)) + (lower * fy) + 32768) >> 16;
    }

    /// <summary>
    /// The top left <paramref name="width"/> by <paramref name="height"/> of an NV12 picture whose planes are
    /// <paramref name="stride"/> wide and <paramref name="rows"/> high, as tightly packed BGRA. The same matrices as
    /// <see cref="FromBgra"/>.
    /// </summary>
    public static unsafe void ToBgra(ReadOnlySpan<byte> nv12, int stride, int rows, Span<byte> bgra, int width, int height, ColourMatrix colour)
    {
        ArgumentOutOfRangeException.ThrowIfGreaterThan(width, stride);
        ArgumentOutOfRangeException.ThrowIfGreaterThan(height, rows);
        ArgumentOutOfRangeException.ThrowIfNotEqual((width | height) & 1, 0);
        ArgumentOutOfRangeException.ThrowIfLessThan(nv12.Length, stride * rows * 3 / 2);
        ArgumentOutOfRangeException.ThrowIfLessThan(bgra.Length, width * height * 4);

        // V to red, U and V to green, U to blue, times 65536; then what luma is scaled by and where its black is.
        var (redV, greenU, greenV, blueU) = colour switch
        {
            { Bt709: true, FullRange: false } => (117489, 13975, 34925, 138438),
            { Bt709: false, FullRange: false } => (104597, 25675, 53279, 132201),
            { Bt709: true } => (103206, 12276, 30679, 121609),
            _ => (91881, 22554, 46802, 116130),
        };
        var (luminance, black) = colour.FullRange ? (65536, 0) : (76309, 16);

        fixed (byte* source = nv12)
        fixed (byte* target = bgra)
        {
            for (var y = 0; y < height; y++)
            {
                var luma = source + (y * stride);
                var chroma = source + (rows * stride) + (y / 2 * stride);
                var pixel = target + (y * width * 4);
                for (var x = 0; x < width; x++)
                {
                    var l = (luminance * (luma[x] - black)) + 32768;
                    var u = chroma[x & ~1] - 128;
                    var v = chroma[(x & ~1) + 1] - 128;
                    pixel[0] = Clamp((l + (blueU * u)) >> 16);
                    pixel[1] = Clamp((l - (greenU * u) - (greenV * v)) >> 16);
                    pixel[2] = Clamp((l + (redV * v)) >> 16);
                    pixel[3] = 255;
                    pixel += 4;
                }
            }
        }

        static byte Clamp(int value) => (byte)Math.Clamp(value, 0, 255);
    }
}
