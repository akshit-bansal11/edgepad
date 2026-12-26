using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// Setup as the app runs it: out of the exe's own files, elevated. It installs "Edgepad Camera" into Windows, so it runs
/// only when asked for by name, which camera.yml does on a runner.
/// </summary>
public sealed class CameraSetupRunTests
{
    [Fact(Explicit = true)]
    public async Task TheAppInstallsItsCamera()
    {
        var settings = Directory.CreateTempSubdirectory("edgepad-camera-setup");
        try
        {
            Assert.Equal(CameraSetupResult.Done, await CameraSetup.InstallAsync(settings.FullName, byOwner: true));
            Assert.True(CameraSetup.IsCurrent());
        }
        finally
        {
            settings.Delete(recursive: true);
        }
    }
}
