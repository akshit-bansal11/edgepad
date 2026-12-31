using System.Runtime.InteropServices;

namespace Edgepad.Ui;

/// <summary>
/// A window that appears by itself, above the others, without taking the keyboard. It is topmost by its style, never by
/// <see cref="Form.TopMost"/>: showing a form that has that set, WinForms gives it the focus, which takes the keyboard from
/// another Edgepad window in front, <see cref="Form.ShowWithoutActivation"/> or not.
/// </summary>
internal partial class TopmostForm : Form
{
    private const int WsExTopMost = 0x00000008;
    private const nint TopMostWindow = -1; // HWND_TOPMOST
    private const uint NoSize = 0x0001;
    private const uint NoMove = 0x0002;
    private const uint NoActivate = 0x0010;

    protected override bool ShowWithoutActivation => true;

    protected override CreateParams CreateParams
    {
        get
        {
            var parameters = base.CreateParams;
            parameters.ExStyle |= WsExTopMost;
            return parameters;
        }
    }

    // Shown again, a window keeps its old place: it goes back above the topmost windows that have appeared since.
    protected override void OnVisibleChanged(EventArgs e)
    {
        base.OnVisibleChanged(e);
        if (Visible && IsHandleCreated)
        {
            _ = SetWindowPos(Handle, TopMostWindow, 0, 0, 0, 0, NoSize | NoMove | NoActivate);
        }
    }

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool SetWindowPos(nint window, nint after, int x, int y, int width, int height, uint flags);
}
