namespace Edgepad.Streaming;

/// <summary>
/// The colours a decoded stream says it is in (MF_MT_YUV_MATRIX 1 = BT.709, 2 = BT.601; MF_MT_VIDEO_NOMINAL_RANGE 1 =
/// full, 2 = limited). One that says nothing is taken as limited range, BT.709 from 720 lines up.
/// </summary>
internal readonly record struct ColourMatrix(bool Bt709, bool FullRange)
{
    public static ColourMatrix Of(uint? matrix, uint? range, int height) =>
        new(matrix is 1 or 2 ? matrix == 1 : height >= 720, range == 1);
}
