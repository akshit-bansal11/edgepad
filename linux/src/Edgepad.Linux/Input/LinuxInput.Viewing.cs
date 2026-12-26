namespace Edgepad.Input;

internal sealed partial class LinuxInput
{
    /// <summary>Lets go of every mouse button the phone holds down.</summary>
    public void ReleaseButtons()
    {
        lock (gate)
        {
            foreach (var button in held.Where(code => code is >= ButtonLeft and <= ButtonExtra).ToArray())
            {
                Press(button, down: false);
            }
        }
    }
}
