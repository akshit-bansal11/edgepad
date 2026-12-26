using System.Text;
using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>
/// The relay's address, in <c>relay.txt</c> beside the pairings and protected as their keys are. No file, or one that
/// cannot be opened, is off.
/// </summary>
internal sealed class RelaySetting(string path, IKeyProtector protector)
{
    public const string FileName = "relay.txt";

    public static RelaySetting In(string folder, IKeyProtector protector) => new(Path.Combine(folder, FileName), protector);

    public RelayAddress? Load()
    {
        try
        {
            return File.Exists(path) && protector.Unprotect(Convert.FromBase64String(File.ReadAllText(path).Trim())) is { } plain
                ? RelayAddress.Parse(Encoding.ASCII.GetString(plain))
                : null;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or FormatException)
        {
            Log.Write($"Remote access is off: its setting could not be read ({e.GetType().Name})");
            return null;
        }
    }

    /// <summary>Null turns it off. False, logged, when the disk would not take it.</summary>
    public bool Save(RelayAddress? address)
    {
        try
        {
            if (address is null)
            {
                File.Delete(path);
                return true;
            }

            if (protector.Protect(Encoding.ASCII.GetBytes(address.Text)) is not { } stored)
            {
                Log.Write("The relay address could not be protected, so it was not saved");
                return false;
            }

            PrivateStorage.Replace(path, temp => File.WriteAllText(temp, Convert.ToBase64String(stored)));
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // Deleting a file in a folder that is not there is already off.
            Log.Write($"The relay address could not be saved ({e.GetType().Name})");
            return address is null && e is DirectoryNotFoundException;
        }
    }
}
