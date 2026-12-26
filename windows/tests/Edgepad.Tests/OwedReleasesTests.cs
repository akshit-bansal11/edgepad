using Edgepad.Injection;
using Xunit;

namespace Edgepad.Tests;

public sealed class OwedReleasesTests
{
    private readonly List<NativeInput[]> taken = [];
    private bool refusing;

    [Fact]
    public void AReleaseRefusedIsSentAgainOnceInputIsTaken()
    {
        var owed = new OwedReleases(Send, timed: false);
        using var injector = new InputInjector(Send, owed);
        injector.Key(0x41, true);

        refusing = true;
        injector.Key(0x41, false);
        owed.Retry();
        Assert.Single(taken);

        refusing = false;
        owed.Retry();
        Assert.Equal(2, taken.Count);
        owed.Retry();
        Assert.Equal(2, taken.Count);
    }

    [Fact]
    public void ANewPressIsNotLiftedByAnOldRelease()
    {
        var owed = new OwedReleases(Send, timed: false);
        using var injector = new InputInjector(Send, owed);
        injector.Button(0, true);
        refusing = true;
        injector.ReleaseButtons();
        refusing = false;

        injector.Button(0, true);
        owed.Retry();
        Assert.Equal(2, taken.Count);
    }

    private bool Send(NativeInput[] batch)
    {
        if (refusing)
        {
            return false;
        }

        taken.Add(batch);
        return true;
    }
}
