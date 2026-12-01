using System.Globalization;
using System.Runtime.CompilerServices;

namespace Edgepad.Tests;

/// <summary>
/// Pins the culture every test runs in to the invariant one, which is the one CI runs in and shows the untranslated
/// English strings. .NET reads the desktop's language, so on a French desktop the tests that look for English words
/// found French ones and failed (issue #126). The tests that check a translation name their locale themselves.
/// </summary>
internal static class TestCulture
{
    [ModuleInitializer]
    internal static void Pin()
    {
        CultureInfo.CurrentCulture = CultureInfo.CurrentUICulture = CultureInfo.InvariantCulture;
        CultureInfo.DefaultThreadCurrentCulture = CultureInfo.DefaultThreadCurrentUICulture = CultureInfo.InvariantCulture;
    }
}
