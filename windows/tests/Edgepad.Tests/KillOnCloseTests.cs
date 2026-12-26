using System.Diagnostics;
using System.Globalization;
using Edgepad.DesktopApp;
using Xunit;

namespace Edgepad.Tests;

public sealed class KillOnCloseTests
{
    [Fact]
    public void ClosingTheJobEndsTheProgramButNotWhatItOpened()
    {
        var start = new ProcessStartInfo(Path.Combine(Environment.SystemDirectory, @"WindowsPowerShell\v1.0\powershell.exe"))
        {
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardInput = true,
            RedirectStandardOutput = true,
        };

        // Waits for a line, so that what it opens starts after it is in the job.
        foreach (var argument in new[]
        {
            "-NoProfile",
            "-NonInteractive",
            "-Command",
            "$null = [Console]::ReadLine(); $i = New-Object Diagnostics.ProcessStartInfo("
                + $"'{Path.Combine(Environment.SystemDirectory, "ping.exe")}', '-n 60 127.0.0.1'); $i.UseShellExecute = $false; "
                + "$i.RedirectStandardOutput = $true; [Console]::Out.WriteLine([Diagnostics.Process]::Start($i).Id); Start-Sleep 60",
        })
        {
            start.ArgumentList.Add(argument);
        }

        using var program = Process.Start(start)!;
        var job = KillOnClose.Create();
        KillOnClose.Add(job, program);
        program.StandardInput.WriteLine();
        program.StandardInput.Flush();
        using var opened = Process.GetProcessById(int.Parse(program.StandardOutput.ReadLine()!, CultureInfo.InvariantCulture));
        _ = opened.SafeHandle;

        job.Dispose();

        Assert.True(program.WaitForExit(TimeSpan.FromSeconds(30)));
        Assert.False(opened.WaitForExit(TimeSpan.FromSeconds(1)));
        opened.Kill();
    }
}
