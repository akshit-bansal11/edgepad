using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;
using Microsoft.Win32.SafeHandles;

namespace Edgepad.DesktopApp;

/// <summary>
/// A job object that ends what is put in it once its last handle closes, which Windows does even when the engine is killed
/// outright. What a member starts stays out of the job, so a program the app opens outlives it.
/// </summary>
internal static partial class KillOnClose
{
    private const int ExtendedLimitInformation = 9;
    private const uint SilentBreakawayOk = 0x1000;
    private const uint KillOnJobClose = 0x2000;

    /// <summary>A job that could not be made is invalid: the app then has only its closed input to tell it to leave.</summary>
    public static SafeFileHandle Create()
    {
        var job = CreateJobObject(0, 0);
        var limits = new Limits { Flags = KillOnJobClose | SilentBreakawayOk };
        if (job.IsInvalid || !SetInformationJobObject(job, ExtendedLimitInformation, in limits, Marshal.SizeOf<Limits>()))
        {
            Log.Write($"No job for the app: {Marshal.GetLastPInvokeError()}");
        }

        return job;
    }

    public static void Add(SafeFileHandle job, Process process)
    {
        try
        {
            if (!AssignProcessToJobObject(job, process.SafeHandle))
            {
                Log.Write($"The app is in no job: {Marshal.GetLastPInvokeError()}");
            }
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception or ObjectDisposedException)
        {
            Log.Write($"The app is in no job: {e.GetType().Name}");
        }
    }

    [LibraryImport("kernel32.dll", EntryPoint = "CreateJobObjectW", SetLastError = true)]
    private static partial SafeFileHandle CreateJobObject(nint attributes, nint name);

    [LibraryImport("kernel32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool SetInformationJobObject(SafeFileHandle job, int kind, in Limits limits, int length);

    [LibraryImport("kernel32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool AssignProcessToJobObject(SafeFileHandle job, SafeProcessHandle process);

    /// <summary>JOBOBJECT_EXTENDED_LIMIT_INFORMATION on 64 bits, of which only LimitFlags is set.</summary>
    [StructLayout(LayoutKind.Explicit, Size = 144)]
    private struct Limits
    {
        [FieldOffset(16)]
        public uint Flags;
    }
}
