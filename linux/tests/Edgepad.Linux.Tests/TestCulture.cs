using System.Globalization;
using System.Runtime.CompilerServices;

namespace Edgepad.Tests;

/// <summary>
/// Pins the culture every test runs in to the invariant one, which is the one CI runs in (LANG=C.UTF-8) and shows the
/// untranslated English strings. .NET reads the desktop's language from LANG and LC_ALL, so on a French desktop the
/// tests that look for English words found French ones and 24 of them failed (issue #126). The app picks its own
/// language in Program.Main, which the tests never run; the ones that test that choice name their locale themselves.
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
