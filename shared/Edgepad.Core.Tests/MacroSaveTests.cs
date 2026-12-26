using Edgepad.Macros;
using Xunit;

namespace Edgepad.Tests;

public sealed class MacroSaveTests : IDisposable
{
    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly MacroStore store;

    public MacroSaveTests()
    {
        Directory.CreateDirectory(dir);
        store = new MacroStore(Path.Combine(dir, "macros.txt"), new Launcher(), work => work());
    }

    public void Dispose() => Directory.Delete(dir, recursive: true);

    [Fact]
    public void TheEditorKeepsAPhonesMacro()
    {
        IReadOnlyList<Macro> opened = [.. store.Macros];
        _ = store.TryAdd(new Macro("Phone", "phone.exe", null));

        var refused = MacroSave.Save(store, opened, [new Macro("Mine", "mine.exe", null)], []);

        Assert.Null(refused);
        Assert.Equal(["Mine", "Phone"], store.Macros.Select(macro => macro.Name));
    }

    [Fact]
    public void TheEditorIsToldWhichMacroHasNothingToRun()
    {
        var refused = MacroSave.Save(store, [], [new Macro("a", "a", null), new Macro("b", " ", null)], []);

        Assert.Equal(new MacroSaveRefusal(MacroSaveFault.NoTarget, 1), refused);
        Assert.Empty(store.Macros);
    }

    private sealed class Launcher : IMacroLauncher
    {
        public void Launch(string target, string? arguments)
        {
        }

        public void Run(string commandLine)
        {
        }
    }
}
