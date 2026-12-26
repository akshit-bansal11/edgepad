using System.Diagnostics;
using System.Security.AccessControl;
using System.Security.Principal;
using Edgepad.DesktopApp;
using Xunit;

namespace Edgepad.Tests;

public sealed class AppFilesTests : IDisposable
{
    private static readonly string[] Names = ["edgepad-camera-host.exe", "edgepad-camera-setup.exe", "edgepad_camera.dll"];

    private static readonly SecurityIdentifier Administrators = new(WellKnownSidType.BuiltinAdministratorsSid, null);
    private static readonly SecurityIdentifier Users = new(WellKnownSidType.BuiltinUsersSid, null);

    private readonly string root = Directory.CreateTempSubdirectory("edgepad-appfiles").FullName;

    private string File1 => Path.Combine(root, "app", "1", Names[0]);

    /// <summary>A fresh folder, made only by the tests that run elevated.</summary>
    private readonly string programFiles = Path.Combine(AppFiles.Anchor(elevated: true), $"EdgepadTest-{Guid.NewGuid():N}");

    public void Dispose()
    {
        Directory.Delete(root, recursive: true);
        if (Directory.Exists(programFiles))
        {
            Directory.Delete(programFiles, recursive: true);
        }
    }

    [Theory]
    [InlineData(@"C:\other\setup.exe")]
    // Where a link on the way would really lead.
    [InlineData(@"\\?\D:\real\app\setup.exe")]
    public void AFileThatIsNotWhereItWasPutIsRefused(string final) =>
        Assert.Throws<InvalidDataException>(() => AppFiles.Same(final, @"C:\app\setup.exe"));

    [Fact]
    public void TheSamePathPassesInAnyCaseWithoutItsPrefix() =>
        Assert.Equal(@"C:\APP\Setup.exe", AppFiles.Same(@"\\?\C:\APP\Setup.exe", @"C:\app\setup.exe"));

    [Fact]
    public void WindowsNamesAHeldFileByItsRealPath()
    {
        var path = Path.Combine(root, "held.bin");
        File.WriteAllText(path, "x");
        using var held = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.Read);

        Assert.EndsWith("held.bin", AppFiles.RealPath(held, path), StringComparison.OrdinalIgnoreCase);
    }

    private static MemoryStream Resource(string name) => new("the app"u8.ToArray());

    private IReadOnlyList<FileStream> Prepare(bool adminOnly = false, string relative = @"app\1") =>
        AppFiles.Prepare(Resource, Names, root, relative, adminOnly);

    private static void Close(IReadOnlyList<FileStream> held)
    {
        foreach (var stream in held)
        {
            stream.Dispose();
        }
    }

    private static DirectorySecurity Security(SecurityIdentifier owner, SecurityIdentifier who, FileSystemRights rights, PropagationFlags flags)
    {
        var security = new DirectorySecurity();
        security.SetOwner(owner);
        security.AddAccessRule(new FileSystemAccessRule(who, rights, InheritanceFlags.ContainerInherit, flags, AccessControlType.Allow));
        return security;
    }

    [Fact]
    public void AMissingFileIsWritten()
    {
        Close(Prepare());

        Assert.Equal("the app", File.ReadAllText(File1));
        var written = Directory.GetFiles(Path.GetDirectoryName(File1)!).Select(Path.GetFileName).Order(StringComparer.Ordinal);
        Assert.Equal(Names, written);
    }

    [Fact]
    public void AChangedSetupFileIsReplacedAndThenHeld()
    {
        Close(Prepare());
        var setup = Path.Combine(root, "app", "1", Names[1]);
        File.WriteAllText(setup, "something else");

        var held = Prepare();

        Assert.Equal("the app", File.ReadAllText(setup));
        Assert.Throws<IOException>(() => File.WriteAllText(setup, "swapped"));
        Close(held);
    }

    [Fact]
    public void ATamperedFileIsReplaced()
    {
        Close(Prepare());
        File.WriteAllText(File1, "something else");

        Close(Prepare());

        Assert.Equal("the app", File.ReadAllText(File1));
    }

    [Fact]
    public void AHeldFileCannotBeSwappedBeforeItStarts()
    {
        var held = Prepare();

        Assert.Throws<IOException>(() => File.WriteAllText(File1, "swapped"));
        Assert.Throws<IOException>(() => File.Delete(File1));
        Assert.Throws<IOException>(() => Directory.Move(Path.Combine(root, "app"), Path.Combine(root, "moved")));
        Close(held);
    }

    [Fact]
    public void AJunctionIsRefused()
    {
        var target = Directory.CreateDirectory(Path.Combine(root, "target")).FullName;
        var link = Path.Combine(root, "link");
        var cmd = Path.Combine(Environment.SystemDirectory, "cmd.exe");
        using (var mklink = Process.Start(new ProcessStartInfo(cmd, $"/d /c mklink /J \"{link}\" \"{target}\"") { CreateNoWindow = true })!)
        {
            mklink.WaitForExit();
        }

        Assert.Throws<UnauthorizedAccessException>(() => Prepare(relative: "link"));
        Assert.Empty(Directory.GetFiles(target));
        Directory.Delete(link);
    }

    [Fact]
    public void WhatIsMadeWhenElevatedIsLockedToAdministrators()
    {
        SkipUnlessElevated();

        Close(PrepareUnderProgramFiles());
        var held = PrepareUnderProgramFiles();

        AssertLocked(new DirectoryInfo(programFiles).GetAccessControl());
        AssertLocked(new DirectoryInfo(Path.Combine(programFiles, "app")).GetAccessControl());
        AssertLocked(new DirectoryInfo(Path.Combine(programFiles, "app", "1")).GetAccessControl());
        Assert.All(held, stream => AssertLocked(stream.GetAccessControl()));
        Close(held);
    }

    [Theory]
    [InlineData("")]
    [InlineData("app")]
    [InlineData(@"app\1")]
    public void AFolderUsersCanWriteToIsRefusedAndNotRepaired(string level)
    {
        SkipUnlessElevated();
        Close(PrepareUnderProgramFiles());
        var folder = new DirectoryInfo(Path.Combine(programFiles, level));
        var security = folder.GetAccessControl();
        security.AddAccessRule(new FileSystemAccessRule(Users, FileSystemRights.Modify, AccessControlType.Allow));
        folder.SetAccessControl(security);

        Assert.Throws<UnauthorizedAccessException>(() => PrepareUnderProgramFiles());

        Assert.False(AppFiles.OnlyAdminsCanWrite(folder.GetAccessControl()));
    }

    private static void SkipUnlessElevated() =>
        Assert.SkipUnless(Environment.IsPrivilegedProcess, "Needs an elevated process, to write under Program Files.");

    private IReadOnlyList<FileStream> PrepareUnderProgramFiles() => AppFiles.Prepare(
        Resource, Names, AppFiles.Anchor(elevated: true), Path.Combine(Path.GetFileName(programFiles), "app", "1"), adminOnly: true);

    private static void AssertLocked(FileSystemSecurity security)
    {
        var rules = security.GetAccessRules(true, true, typeof(SecurityIdentifier)).Cast<FileSystemAccessRule>()
            .Select(rule => (rule.IdentityReference.Value, rule.FileSystemRights, rule.AccessControlType, rule.IsInherited))
            .OrderBy(rule => rule.Value, StringComparer.Ordinal);

        Assert.Equal(Administrators, security.GetOwner(typeof(SecurityIdentifier)));
        Assert.True(security.AreAccessRulesProtected);
        Assert.Equal(
            [
                ("S-1-5-18", FileSystemRights.FullControl, AccessControlType.Allow, false),
                (Administrators.Value, FileSystemRights.FullControl, AccessControlType.Allow, false),
                (Users.Value, FileSystemRights.ReadAndExecute | FileSystemRights.Synchronize, AccessControlType.Allow, false),
            ],
            rules);
    }

    [Theory]
    [InlineData(FileSystemRights.ReadAndExecute, true)]
    [InlineData(FileSystemRights.CreateFiles, false)]
    [InlineData(FileSystemRights.ChangePermissions, false)]
    public void UsersMayReadOnly(FileSystemRights rights, bool expected) =>
        Assert.Equal(expected, AppFiles.OnlyAdminsCanWrite(Security(Administrators, Users, rights, PropagationFlags.None)));

    [Fact]
    public void AFolderAUserOwnsIsNotTrusted() =>
        Assert.False(AppFiles.OnlyAdminsCanWrite(Security(Users, Administrators, FileSystemRights.FullControl, PropagationFlags.None)));

    [Fact]
    public void AnInheritOnlyEntryDoesNotCount() =>
        Assert.True(AppFiles.OnlyAdminsCanWrite(Security(Administrators, Users, FileSystemRights.FullControl, PropagationFlags.InheritOnly)));

    [Theory]
    [InlineData(@"..\evil.exe")]
    [InlineData("..")]
    [InlineData("")]
    public void ANameThatLeadsElsewhereIsRefused(string name) =>
        Assert.Throws<ArgumentException>(() => AppFiles.Prepare(Resource, [name], root, "app", false));

    [Fact]
    public void PruneKeepsTheRunningVersion()
    {
        var app = Path.Combine(root, "app");
        Directory.CreateDirectory(Path.Combine(app, "1"));
        Directory.CreateDirectory(Path.Combine(app, "2"));

        AppFiles.Prune(app, "2");

        Assert.Equal("2", Path.GetFileName(Assert.Single(Directory.GetDirectories(app))));
    }
}
