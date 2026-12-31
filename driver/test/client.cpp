// Test client of the installed driver, for the CI runner. With no argument it runs every check and exits with the number
// that failed; "hold" adds a monitor and pings until it is killed. MIT, as the repository.
#include <windows.h>
#include <winioctl.h>
#include <initguid.h>

#include <cfgmgr32.h>

#include <atomic>
#include <cstdio>
#include <cwchar>
#include <functional>
#include <map>
#include <string>
#include <thread>
#include <vector>

#include "../include/edgepad_display_control.h"

static int failed = 0;

// The slowest of each step, over all the rounds.
static std::map<std::string, double> slowest;

static void Took(const char* step, double seconds)
{
    double& worst = slowest[step];
    worst = seconds < 0 ? 99 : seconds > worst ? seconds : worst;
}

static bool Check(bool ok, const char* what)
{
    std::printf("%s  %s\n", ok ? "ok  " : "FAIL", what);
    failed += ok ? 0 : 1;
    return ok;
}

static std::wstring InterfacePath()
{
    std::vector<wchar_t> list(4096);
    const CONFIGRET result = CM_Get_Device_Interface_ListW(const_cast<GUID*>(&GUID_DEVINTERFACE_EDGEPAD_DISPLAY), nullptr,
        list.data(), static_cast<ULONG>(list.size()), CM_GET_DEVICE_INTERFACE_LIST_PRESENT);
    return result == CR_SUCCESS ? std::wstring(list.data()) : std::wstring();
}

static HANDLE Open(DWORD access)
{
    return CreateFileW(InterfacePath().c_str(), access, FILE_SHARE_READ | FILE_SHARE_WRITE, nullptr, OPEN_EXISTING, 0, nullptr);
}

// 0, or the Win32 error.
static DWORD Control(HANDLE device, DWORD code, const void* in = nullptr, DWORD inSize = 0, void* out = nullptr, DWORD outSize = 0)
{
    DWORD returned = 0;
    return DeviceIoControl(device, code, const_cast<void*>(in), inSize, out, outSize, &returned, nullptr) ? 0 : GetLastError();
}

static DWORD Add(HANDLE device, UINT32 width, UINT32 height, UINT32 refresh, EdgepadDisplayAdded& added)
{
    const EdgepadDisplayMode mode = { width, height, refresh };
    DWORD error = 0;
    // The adapter finishes setting itself up shortly after the install.
    for (int i = 0; i < 100; i++)
    {
        error = Control(device, IOCTL_EDGEPAD_DISPLAY_ADD, &mode, sizeof(mode), &added, sizeof(added));
        if (error != ERROR_NOT_READY)
        {
            break;
        }
        Sleep(200);
    }
    return error;
}

struct Paths
{
    std::vector<DISPLAYCONFIG_PATH_INFO> paths;
    std::vector<DISPLAYCONFIG_MODE_INFO> modes;
};

static Paths Query(UINT32 flags)
{
    Paths result;
    UINT32 paths = 0;
    UINT32 modes = 0;
    LONG error = GetDisplayConfigBufferSizes(flags, &paths, &modes);
    if (error == ERROR_SUCCESS)
    {
        result.paths.resize(paths);
        result.modes.resize(modes);
        error = QueryDisplayConfig(flags, &paths, result.paths.data(), &modes, result.modes.data(), nullptr);
    }
    if (error != ERROR_SUCCESS)
    {
        std::printf("display query failed: %ld\n", error);
        paths = modes = 0;
    }
    result.paths.resize(paths);
    result.modes.resize(modes);
    return result;
}

static std::wstring MonitorPath(const DISPLAYCONFIG_PATH_INFO& path)
{
    DISPLAYCONFIG_TARGET_DEVICE_NAME name = {};
    name.header.type = DISPLAYCONFIG_DEVICE_INFO_GET_TARGET_NAME;
    name.header.size = sizeof(name);
    name.header.adapterId = path.targetInfo.adapterId;
    name.header.id = path.targetInfo.id;
    return DisplayConfigGetDeviceInfo(&name.header) == ERROR_SUCCESS ? std::wstring(name.monitorDevicePath) : std::wstring();
}

// Whether Windows lists our monitor at all, active or not. "EPD0001" is the vendor and product of its EDID.
static bool OursListed()
{
    for (const auto& path : Query(QDC_ALL_PATHS).paths)
    {
        if (path.targetInfo.targetAvailable && MonitorPath(path).find(L"EPD0001") != std::wstring::npos)
        {
            return true;
        }
    }
    return false;
}

// Our monitor, showing part of the desktop, driven at this size. The size of the desktop on it is a Windows setting that
// is remembered for the monitor, as its place is: only with desktopToo, for the first ADD ever, is it checked as well.
static bool Active(const EdgepadDisplayAdded& added, UINT32 width, UINT32 height, bool desktopToo = false)
{
    const Paths now = Query(QDC_ONLY_ACTIVE_PATHS);
    for (const auto& path : now.paths)
    {
        if (path.targetInfo.id == added.TargetId && path.targetInfo.adapterId.LowPart == added.AdapterLuid.LowPart &&
            path.targetInfo.adapterId.HighPart == added.AdapterLuid.HighPart && path.sourceInfo.modeInfoIdx < now.modes.size() &&
            path.targetInfo.modeInfoIdx < now.modes.size())
        {
            const auto& signal = now.modes[path.targetInfo.modeInfoIdx].targetMode.targetVideoSignalInfo.activeSize;
            const auto& desktop = now.modes[path.sourceInfo.modeInfoIdx].sourceMode;
            return signal.cx == width && signal.cy == height && (!desktopToo || (desktop.width == width && desktop.height == height));
        }
    }
    return false;
}

static void Dump()
{
    const Paths now = Query(QDC_ALL_PATHS);
    for (const auto& path : now.paths)
    {
        if (path.targetInfo.targetAvailable)
        {
            const bool active = (path.flags & DISPLAYCONFIG_PATH_ACTIVE) != 0;
            const bool sized = active && path.sourceInfo.modeInfoIdx < now.modes.size();
            const bool timed = active && path.targetInfo.modeInfoIdx < now.modes.size();
            const SIZE signal = timed ? SIZE{ static_cast<LONG>(now.modes[path.targetInfo.modeInfoIdx].targetMode.targetVideoSignalInfo.activeSize.cx),
                static_cast<LONG>(now.modes[path.targetInfo.modeInfoIdx].targetMode.targetVideoSignalInfo.activeSize.cy) } : SIZE{};
            std::printf("  target %u active %d signal %ldx%ld desktop %ux%u %ls\n", path.targetInfo.id, active, signal.cx, signal.cy,
                sized ? now.modes[path.sourceInfo.modeInfoIdx].sourceMode.width : 0,
                sized ? now.modes[path.sourceInfo.modeInfoIdx].sourceMode.height : 0, MonitorPath(path).c_str());
        }
    }
}

// Seconds until the condition holds, or -1 after the limit.
static double Within(double seconds, const std::function<bool()>& condition)
{
    const ULONGLONG start = GetTickCount64();
    for (;;)
    {
        const bool holds = condition();
        const double passed = (GetTickCount64() - start) / 1000.0;
        if (holds)
        {
            return passed;
        }
        if (passed >= seconds)
        {
            Dump();
            return -1;
        }
        Sleep(50);
    }
}

class Pinger
{
public:
    explicit Pinger(HANDLE device) : m_thread([this, device] {
        while (!m_stop)
        {
            Control(device, IOCTL_EDGEPAD_DISPLAY_PING);
            Sleep(100);
        }
    }) {}

    ~Pinger()
    {
        m_stop = true;
        m_thread.join();
    }

private:
    std::atomic<bool> m_stop{ false };
    std::thread m_thread;
};

static int Hold()
{
    const HANDLE device = Open(GENERIC_READ | GENERIC_WRITE);
    EdgepadDisplayAdded added = {};
    if (Add(device, 1280, 720, 60, added) != 0)
    {
        return 1;
    }
    // The parent reads the answer to know which monitor to watch.
    std::printf("%lu %ld %u\n", added.AdapterLuid.LowPart, added.AdapterLuid.HighPart, added.TargetId);
    std::fflush(stdout);
    for (;;)
    {
        Control(device, IOCTL_EDGEPAD_DISPLAY_PING);
        Sleep(100);
    }
}

static void KillTheClient()
{
    wchar_t self[MAX_PATH] = {};
    GetModuleFileNameW(nullptr, self, MAX_PATH);
    std::wstring command = L"\"" + std::wstring(self) + L"\" hold";

    SECURITY_ATTRIBUTES inherit = { sizeof(inherit), nullptr, TRUE };
    HANDLE read = nullptr;
    HANDLE write = nullptr;
    CreatePipe(&read, &write, &inherit, 0);
    SetHandleInformation(read, HANDLE_FLAG_INHERIT, 0);
    STARTUPINFOW startup = {};
    startup.cb = sizeof(startup);
    startup.dwFlags = STARTF_USESTDHANDLES;
    startup.hStdOutput = write;
    startup.hStdError = write;
    PROCESS_INFORMATION child = {};
    const BOOL started = CreateProcessW(nullptr, &command[0], nullptr, nullptr, TRUE, 0, nullptr, nullptr, &startup, &child);
    CloseHandle(write);
    if (!Check(started != FALSE, "second client started"))
    {
        CloseHandle(read);
        return;
    }

    char line[128] = {};
    DWORD got = 0;
    ReadFile(read, line, sizeof(line) - 1, &got, nullptr);
    EdgepadDisplayAdded added = {};
    const bool answered = sscanf_s(line, "%lu %ld %u", &added.AdapterLuid.LowPart, &added.AdapterLuid.HighPart, &added.TargetId) == 3;
    const double shown = answered ? Within(15, [&] { return Active(added, 1280, 720); }) : -1;
    Took("second client: ADD answered -> active", shown);
    const bool appeared = shown >= 0;
    Check(appeared, "the second client's monitor is there");

    TerminateProcess(child.hProcess, 1);
    const double gone = Within(5, [] { return !OursListed(); });
    Took("kill -> gone", gone);
    std::printf("MEASURED kill the client -> monitor gone: %.2f s\n", gone);
    Check(gone >= 0, "gone within 5 s of the client being killed");
    // The watchdog alone cannot be this fast after a ping 0.1 s old: this is the closing of the handle.
    Check(gone >= 0 && gone < 2.0, "gone because the handle closed, before the watchdog could");

    WaitForSingleObject(child.hProcess, 5000);
    CloseHandle(child.hThread);
    CloseHandle(child.hProcess);
    CloseHandle(read);
}

// The add, the kill, the add again, over and over: the host must survive and every ADD must be taken.
static int Rounds(int rounds)
{
    const HANDLE device = Open(GENERIC_READ | GENERIC_WRITE);
    int good = 0;
    for (int round = 1; round <= rounds; round++)
    {
        const int before = failed;
        std::printf("round %d of %d\n", round, rounds);
        KillTheClient();
        EdgepadDisplayAdded added = {};
        ULONGLONG start = GetTickCount64();
        const DWORD error = Add(device, 1280, 720, 60, added);
        const double took = (GetTickCount64() - start) / 1000.0;
        std::printf("ADD after kill -> error %lu in %.2f s\n", error, took);
        Took("ADD after kill", took);
        if (Check(error == 0, "ADD after kill"))
        {
            {
                Pinger pinger(device);
                const double shown = Within(15, [&] { return Active(added, 1280, 720); });
                Took("ADD again -> active", shown);
                Check(shown >= 0, "there again");
            }
            start = GetTickCount64();
            Check(Control(device, IOCTL_EDGEPAD_DISPLAY_REMOVE) == 0, "REMOVE");
            Took("REMOVE answered", (GetTickCount64() - start) / 1000.0);
            const double gone = Within(5, [] { return !OursListed(); });
            Took("REMOVE -> gone", gone);
            Check(gone >= 0, "gone after REMOVE");
        }
        good += failed == before ? 1 : 0;
    }
    CloseHandle(device);
    for (const auto& step : slowest)
    {
        std::printf("SLOWEST %s: %.2f s\n", step.first.c_str(), step.second);
    }
    std::printf("ROUNDS %d of %d good\n", good, rounds);
    return rounds - good;
}

int wmain(int argc, wchar_t** argv)
{
    SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
    if (argc > 1 && std::wcscmp(argv[1], L"hold") == 0)
    {
        return Hold();
    }

    if (argc > 2 && std::wcscmp(argv[1], L"rounds") == 0)
    {
        return Rounds(_wtoi(argv[2]));
    }

    DWORD session = 0;
    ProcessIdToSessionId(GetCurrentProcessId(), &session);
    std::printf("session %lu, displays at start:\n", session);
    Dump();

    if (!Check(Within(30, [] { return !InterfacePath().empty(); }) >= 0, "the device interface is there"))
    {
        return failed;
    }
    Check(!OursListed(), "no extra monitor at start");

    const HANDLE device = Open(GENERIC_READ | GENERIC_WRITE);
    const HANDLE other = Open(GENERIC_READ | GENERIC_WRITE);
    const HANDLE readOnly = Open(GENERIC_READ);
    if (!Check(device != INVALID_HANDLE_VALUE && other != INVALID_HANDLE_VALUE && readOnly != INVALID_HANDLE_VALUE, "handles open"))
    {
        return failed;
    }

    UINT32 version = 0;
    Check(Control(device, IOCTL_EDGEPAD_DISPLAY_GET_VERSION, nullptr, 0, &version, sizeof(version)) == 0 && version == EDGEPAD_DISPLAY_VERSION,
        "version");
    Check(Control(device, IOCTL_EDGEPAD_DISPLAY_GET_VERSION, nullptr, 0, &version, 2) != 0, "short output buffer refused");
    Check(Control(readOnly, IOCTL_EDGEPAD_DISPLAY_PING) == ERROR_ACCESS_DENIED, "a handle without write access is refused");

    EdgepadDisplayAdded added = {};
    const EdgepadDisplayMode good = { 1280, 720, 60 };
    Check(Control(device, IOCTL_EDGEPAD_DISPLAY_ADD, &good, sizeof(good) - 4, &added, sizeof(added)) != 0, "short input buffer refused");
    Check(Control(device, IOCTL_EDGEPAD_DISPLAY_ADD, &good, sizeof(good), &added, sizeof(added) - 4) != 0, "short answer buffer refused");

    const EdgepadDisplayMode bad[] = { { 638, 360, 60 }, { 3842, 2160, 60 }, { 1281, 720, 60 }, { 1280, 358, 60 },
        { 1280, 2402, 60 }, { 1280, 721, 60 }, { 1280, 720, 29 }, { 1280, 720, 121 }, { 0, 0, 0 } };
    for (const auto& mode : bad)
    {
        const DWORD error = Add(device, mode.Width, mode.Height, mode.Refresh, added);
        std::printf("bad %ux%u@%u -> error %lu\n", mode.Width, mode.Height, mode.Refresh, error);
        Check(error == ERROR_INVALID_PARAMETER, "bad size refused");
    }
    Check(!OursListed(), "no monitor after refusals");

    DWORD error = Add(device, 1600, 900, 60, added);
    std::printf("ADD -> error %lu, target %u\n", error, added.TargetId);
    if (Check(error == 0, "ADD"))
    {
        Pinger pinger(device);
        const double there = Within(15, [&] { return Active(added, 1600, 900, true); });
        std::printf("MEASURED ADD -> monitor active at 1600x900: %.2f s\n", there);
        Check(there >= 0, "the monitor appears at the asked size");
        EdgepadDisplayAdded second = {};
        Check(Add(device, 1280, 720, 60, second) != 0, "a second ADD fails");
        Check(Add(other, 1280, 720, 60, second) != 0, "ADD from another handle fails");
        Check(Control(other, IOCTL_EDGEPAD_DISPLAY_PING) != 0, "PING from another handle fails");
        Check(Control(other, IOCTL_EDGEPAD_DISPLAY_REMOVE) != 0, "REMOVE from another handle fails");
        Sleep(5000);
        Check(Active(added, 1600, 900), "still there after 5 s of pings");
        Check(Control(device, IOCTL_EDGEPAD_DISPLAY_REMOVE) == 0, "REMOVE");
        const double gone = Within(5, [] { return !OursListed(); });
        std::printf("MEASURED REMOVE -> monitor gone: %.2f s\n", gone);
        Check(gone >= 0, "REMOVE takes it away");
    }

    KillTheClient();

    error = Add(device, 1280, 720, 60, added);
    std::printf("ADD again -> error %lu\n", error);
    if (Check(error == 0, "ADD again"))
    {
        {
            Pinger pinger(device);
            Check(Within(15, [&] { return Active(added, 1280, 720); }) >= 0, "there again");
        }
        const double gone = Within(5, [] { return !OursListed(); });
        std::printf("MEASURED last ping, handle open -> monitor gone: %.2f s\n", gone);
        Check(gone >= 0, "gone within 5 s of the last ping");
        Check(Control(device, IOCTL_EDGEPAD_DISPLAY_PING) != 0, "a late PING is refused");
    }

    CloseHandle(readOnly);
    CloseHandle(other);
    CloseHandle(device);
    std::printf("%d failed\n", failed);
    return failed;
}
