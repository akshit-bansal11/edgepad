// Edgepad's virtual monitor: an indirect display driver (IddCx, UMDF).
// Derived from microsoft/Windows-driver-samples video/IndirectDisplay/IddSampleDriver/Driver.cpp.
// Copyright (c) Microsoft Corporation. MS-PL, see ..\LICENSE-MS-PL.txt.
//
// No monitor until a client asks, at most one, and it goes when the client removes it, closes its handle, or stops
// pinging. The picture is drained and never read.

#include "Driver.h"

#include <initguid.h>

#include "../include/edgepad_display_control.h"

using namespace std;
using namespace Microsoft::IndirectDisp;
using namespace Microsoft::WRL;

// Status and timing only, for whoever listens (the CI test does); nothing about the picture.
TRACELOGGING_DEFINE_PROVIDER(g_Trace, "Edgepad.Display", (0x7a9d1e52, 0x3c8b, 0x4f0e, 0x9c, 0x41, 0x5b, 0x2d, 0x8e, 0x6a, 0x1f, 0x30));

// {5F0B3C9E-6E0A-4B57-9B9D-2C9B7E1F4A21}: the same every time, so Windows knows the monitor again.
static const GUID s_MonitorContainerId = { 0x5f0b3c9e, 0x6e0a, 0x4b57, { 0x9b, 0x9d, 0x2c, 0x9b, 0x7e, 0x1f, 0x4a, 0x21 } };
static constexpr auto s_Edid = edgepad::MakeEdid();
static constexpr DWORD WatchdogPollMs = 200;

// The mode of the monitor being added, packed. Apart from the lock on purpose: Windows asks for it while
// IddCxMonitorArrival, called under that lock, has not returned yet.
static atomic<uint64_t> s_Mode{ 0 };

static EdgepadDisplayMode CurrentMode()
{
    const uint64_t packed = s_Mode.load();
    return { static_cast<UINT32>(packed >> 32), static_cast<UINT32>((packed >> 16) & 0xFFFF), static_cast<UINT32>(packed & 0xFFFF) };
}

#pragma region helpers

static inline void FillSignalInfo(DISPLAYCONFIG_VIDEO_SIGNAL_INFO& Mode, DWORD Width, DWORD Height, DWORD VSync, bool bMonitorMode)
{
    Mode.totalSize.cx = Mode.activeSize.cx = Width;
    Mode.totalSize.cy = Mode.activeSize.cy = Height;

    // See https://docs.microsoft.com/en-us/windows/win32/api/wingdi/ns-wingdi-displayconfig_video_signal_info
    Mode.AdditionalSignalInfo.vSyncFreqDivider = bMonitorMode ? 0 : 1;
    Mode.AdditionalSignalInfo.videoStandard = 255;

    Mode.vSyncFreq.Numerator = VSync;
    Mode.vSyncFreq.Denominator = 1;
    Mode.hSyncFreq.Numerator = VSync * Height;
    Mode.hSyncFreq.Denominator = 1;

    Mode.scanLineOrdering = DISPLAYCONFIG_SCANLINE_ORDERING_PROGRESSIVE;

    Mode.pixelRate = ((UINT64) VSync) * ((UINT64) Width) * ((UINT64) Height);
}

static IDDCX_MONITOR_MODE CreateIddCxMonitorMode(DWORD Width, DWORD Height, DWORD VSync, IDDCX_MONITOR_MODE_ORIGIN Origin = IDDCX_MONITOR_MODE_ORIGIN_DRIVER)
{
    IDDCX_MONITOR_MODE Mode = {};

    Mode.Size = sizeof(Mode);
    Mode.Origin = Origin;
    FillSignalInfo(Mode.MonitorVideoSignalInfo, Width, Height, VSync, true);

    return Mode;
}

static IDDCX_TARGET_MODE CreateIddCxTargetMode(DWORD Width, DWORD Height, DWORD VSync)
{
    IDDCX_TARGET_MODE Mode = {};

    Mode.Size = sizeof(Mode);
    FillSignalInfo(Mode.TargetVideoSignalInfo.targetVideoSignalInfo, Width, Height, VSync, false);

    return Mode;
}

#pragma endregion

extern "C" DRIVER_INITIALIZE DriverEntry;

EVT_WDF_DRIVER_DEVICE_ADD EdgepadDeviceAdd;
EVT_WDF_DEVICE_D0_ENTRY EdgepadDeviceD0Entry;
EVT_WDF_FILE_CLEANUP EdgepadFileCleanup;

EVT_IDD_CX_DEVICE_IO_CONTROL EdgepadIoControl;
EVT_IDD_CX_ADAPTER_INIT_FINISHED EdgepadAdapterInitFinished;
EVT_IDD_CX_ADAPTER_COMMIT_MODES EdgepadAdapterCommitModes;
EVT_IDD_CX_PARSE_MONITOR_DESCRIPTION EdgepadParseMonitorDescription;
EVT_IDD_CX_MONITOR_GET_DEFAULT_DESCRIPTION_MODES EdgepadMonitorGetDefaultModes;
EVT_IDD_CX_MONITOR_QUERY_TARGET_MODES EdgepadMonitorQueryModes;
EVT_IDD_CX_MONITOR_ASSIGN_SWAPCHAIN EdgepadMonitorAssignSwapChain;
EVT_IDD_CX_MONITOR_UNASSIGN_SWAPCHAIN EdgepadMonitorUnassignSwapChain;

struct IndirectDeviceContextWrapper
{
    IndirectDeviceContext* pContext;

    void Cleanup()
    {
        delete pContext;
        pContext = nullptr;
    }
};

// Windows does not say that its swap chain callbacks and a departing monitor's cleanup take turns, so a callback holds
// the context for as long as it runs. This lock outlives every context and guards only the pointer to it.
static mutex s_Contexts;

struct IndirectMonitorContextWrapper
{
    shared_ptr<IndirectMonitorContext>* pContext;

    void Create()
    {
        auto context = new (std::nothrow) shared_ptr<IndirectMonitorContext>(make_shared<IndirectMonitorContext>());
        lock_guard<mutex> Lock(s_Contexts);
        pContext = context;
    }

    // Empty once the monitor's cleanup has run.
    shared_ptr<IndirectMonitorContext> Get()
    {
        lock_guard<mutex> Lock(s_Contexts);
        return pContext ? *pContext : nullptr;
    }

    void Cleanup()
    {
        shared_ptr<IndirectMonitorContext> context;
        {
            lock_guard<mutex> Lock(s_Contexts);
            if (pContext)
            {
                context = move(*pContext);
                delete pContext;
                pContext = nullptr;
            }
        }
        // Outside the lock: this waits for the frame thread.
        if (context)
        {
            context->Depart();
        }
    }
};

WDF_DECLARE_CONTEXT_TYPE(IndirectDeviceContextWrapper);

WDF_DECLARE_CONTEXT_TYPE(IndirectMonitorContextWrapper);

extern "C" BOOL WINAPI DllMain(_In_ HINSTANCE, _In_ UINT, _In_opt_ LPVOID)
{
    return TRUE;
}

_Use_decl_annotations_
extern "C" NTSTATUS DriverEntry(PDRIVER_OBJECT pDriverObject, PUNICODE_STRING pRegistryPath)
{
    WDF_DRIVER_CONFIG Config;
    WDF_DRIVER_CONFIG_INIT(&Config, EdgepadDeviceAdd);
    Config.EvtDriverUnload = [](WDFDRIVER) { TraceLoggingUnregister(g_Trace); };
    TraceLoggingRegister(g_Trace);
    const NTSTATUS Status = WdfDriverCreate(pDriverObject, pRegistryPath, WDF_NO_OBJECT_ATTRIBUTES, &Config, WDF_NO_HANDLE);
    if (!NT_SUCCESS(Status))
    {
        TraceLoggingUnregister(g_Trace);
    }
    return Status;
}

// A device that does not start says nothing else about why.
static NTSTATUS TraceDeviceAdd(const char* Step, NTSTATUS Status)
{
    TraceLoggingWrite(g_Trace, "DeviceAdd", TraceLoggingString(Step, "step"), TraceLoggingNTStatus(Status, "status"));
    return Status;
}

_Use_decl_annotations_
NTSTATUS EdgepadDeviceAdd(WDFDRIVER, PWDFDEVICE_INIT pDeviceInit)
{
    WDF_PNPPOWER_EVENT_CALLBACKS PnpPowerCallbacks;
    WDF_PNPPOWER_EVENT_CALLBACKS_INIT(&PnpPowerCallbacks);
    PnpPowerCallbacks.EvtDeviceD0Entry = EdgepadDeviceD0Entry;
    // The watchdog must be gone before the device's objects, its queue among them, are deleted.
    PnpPowerCallbacks.EvtDeviceSelfManagedIoCleanup = [](WDFDEVICE Device)
    {
        auto* pContext = WdfObjectGet_IndirectDeviceContextWrapper(Device)->pContext;
        if (pContext)
        {
            pContext->StopWatching();
        }
    };
    WdfDeviceInitSetPnpPowerEventCallbacks(pDeviceInit, &PnpPowerCallbacks);

    // The last handle of a client closing, also when the process dies, takes its monitor away.
    WDF_FILEOBJECT_CONFIG FileConfig;
    WDF_FILEOBJECT_CONFIG_INIT(&FileConfig, WDF_NO_EVENT_CALLBACK, WDF_NO_EVENT_CALLBACK, EdgepadFileCleanup);
    WdfDeviceInitSetFileObjectConfig(pDeviceInit, &FileConfig, WDF_NO_OBJECT_ATTRIBUTES);

    IDD_CX_CLIENT_CONFIG IddConfig;
    IDD_CX_CLIENT_CONFIG_INIT(&IddConfig);
    IddConfig.EvtIddCxDeviceIoControl = EdgepadIoControl;
    IddConfig.EvtIddCxAdapterInitFinished = EdgepadAdapterInitFinished;
    IddConfig.EvtIddCxParseMonitorDescription = EdgepadParseMonitorDescription;
    IddConfig.EvtIddCxMonitorGetDefaultDescriptionModes = EdgepadMonitorGetDefaultModes;
    IddConfig.EvtIddCxMonitorQueryTargetModes = EdgepadMonitorQueryModes;
    IddConfig.EvtIddCxAdapterCommitModes = EdgepadAdapterCommitModes;
    IddConfig.EvtIddCxMonitorAssignSwapChain = EdgepadMonitorAssignSwapChain;
    IddConfig.EvtIddCxMonitorUnassignSwapChain = EdgepadMonitorUnassignSwapChain;

    NTSTATUS Status = IddCxDeviceInitConfig(pDeviceInit, &IddConfig);
    if (!NT_SUCCESS(Status))
    {
        return TraceDeviceAdd("IddCxDeviceInitConfig", Status);
    }

    WDF_OBJECT_ATTRIBUTES Attr;
    WDF_OBJECT_ATTRIBUTES_INIT_CONTEXT_TYPE(&Attr, IndirectDeviceContextWrapper);
    Attr.EvtCleanupCallback = [](WDFOBJECT Object)
    {
        auto* pContext = WdfObjectGet_IndirectDeviceContextWrapper(Object);
        if (pContext)
        {
            pContext->Cleanup();
        }
    };

    WDFDEVICE Device = nullptr;
    Status = WdfDeviceCreate(&pDeviceInit, &Attr, &Device);
    if (!NT_SUCCESS(Status))
    {
        return TraceDeviceAdd("WdfDeviceCreate", Status);
    }

    Status = WdfDeviceCreateDeviceInterface(Device, &GUID_DEVINTERFACE_EDGEPAD_DISPLAY, nullptr);
    if (!NT_SUCCESS(Status))
    {
        return TraceDeviceAdd("WdfDeviceCreateDeviceInterface", Status);
    }

    Status = IddCxDeviceInitialize(Device);
    if (!NT_SUCCESS(Status))
    {
        return TraceDeviceAdd("IddCxDeviceInitialize", Status);
    }

    auto* pContext = WdfObjectGet_IndirectDeviceContextWrapper(Device);
    pContext->pContext = new (std::nothrow) IndirectDeviceContext(Device);

    return TraceDeviceAdd("context", pContext->pContext ? STATUS_SUCCESS : STATUS_INSUFFICIENT_RESOURCES);
}

_Use_decl_annotations_
NTSTATUS EdgepadDeviceD0Entry(WDFDEVICE Device, WDF_POWER_DEVICE_STATE)
{
    WdfObjectGet_IndirectDeviceContextWrapper(Device)->pContext->InitAdapter();
    return STATUS_SUCCESS;
}

_Use_decl_annotations_
VOID EdgepadFileCleanup(WDFFILEOBJECT FileObject)
{
    TraceLoggingWrite(g_Trace, "FileCleanup");
    auto* pContext = WdfObjectGet_IndirectDeviceContextWrapper(WdfFileObjectGetDevice(FileObject))->pContext;
    if (pContext)
    {
        pContext->Release(FileObject);
    }
}

_Use_decl_annotations_
VOID EdgepadIoControl(WDFDEVICE Device, WDFREQUEST Request, size_t OutputBufferLength, size_t InputBufferLength, ULONG IoControlCode)
{
    auto* pContext = WdfObjectGet_IndirectDeviceContextWrapper(Device)->pContext;
    const WDFFILEOBJECT Owner = WdfRequestGetFileObject(Request);
    NTSTATUS Status = STATUS_INVALID_DEVICE_REQUEST;
    ULONG_PTR Returned = 0;

    // Every code has one size in and one size out; anything else is refused before a buffer is touched.
    const auto Sizes = [&](size_t In, size_t Out) { return InputBufferLength == In && OutputBufferLength == Out; };

    if (pContext == nullptr || Owner == nullptr)
    {
        Status = STATUS_INVALID_DEVICE_STATE;
    }
    else if (IoControlCode == IOCTL_EDGEPAD_DISPLAY_GET_VERSION)
    {
        UINT32* Version = nullptr;
        Status = Sizes(0, sizeof(*Version))
            ? WdfRequestRetrieveOutputBuffer(Request, sizeof(*Version), reinterpret_cast<PVOID*>(&Version), nullptr)
            : STATUS_INVALID_BUFFER_SIZE;
        if (NT_SUCCESS(Status))
        {
            *Version = EDGEPAD_DISPLAY_VERSION;
            Returned = sizeof(*Version);
        }
    }
    else if (IoControlCode == IOCTL_EDGEPAD_DISPLAY_ADD)
    {
        EdgepadDisplayMode* In = nullptr;
        EdgepadDisplayAdded* Out = nullptr;
        Status = Sizes(sizeof(*In), sizeof(*Out))
            ? WdfRequestRetrieveInputBuffer(Request, sizeof(*In), reinterpret_cast<PVOID*>(&In), nullptr)
            : STATUS_INVALID_BUFFER_SIZE;
        if (NT_SUCCESS(Status))
        {
            // A buffered request shares one buffer for both directions: copy before the answer is written.
            const EdgepadDisplayMode Mode = *In;
            Status = WdfRequestRetrieveOutputBuffer(Request, sizeof(*Out), reinterpret_cast<PVOID*>(&Out), nullptr);
            if (NT_SUCCESS(Status))
            {
                Status = pContext->Add(Owner, WdfRequestGetIoQueue(Request), Mode, *Out);
                Returned = NT_SUCCESS(Status) ? sizeof(*Out) : 0;
            }
        }
    }
    else if (IoControlCode == IOCTL_EDGEPAD_DISPLAY_REMOVE)
    {
        Status = !Sizes(0, 0) ? STATUS_INVALID_BUFFER_SIZE : pContext->Remove(Owner) ? STATUS_SUCCESS : STATUS_ACCESS_DENIED;
    }
    else if (IoControlCode == IOCTL_EDGEPAD_DISPLAY_PING)
    {
        Status = !Sizes(0, 0) ? STATUS_INVALID_BUFFER_SIZE : pContext->Ping(Owner) ? STATUS_SUCCESS : STATUS_ACCESS_DENIED;
    }

    WdfRequestCompleteWithInformation(Request, Status, Returned);
}

#pragma region Direct3DDevice

Direct3DDevice::Direct3DDevice(LUID AdapterLuid) : AdapterLuid(AdapterLuid)
{

}

Direct3DDevice::Direct3DDevice()
{
    AdapterLuid = LUID{};
}

HRESULT Direct3DDevice::Init()
{
    // The DXGI factory could be cached, but if a new render adapter appears on the system, a new factory needs to be
    // created. If caching is desired, check DxgiFactory->IsCurrent() each time and recreate the factory if !IsCurrent.
    HRESULT hr = CreateDXGIFactory2(0, IID_PPV_ARGS(&DxgiFactory));
    if (FAILED(hr))
    {
        return hr;
    }

    // Find the specified render adapter
    hr = DxgiFactory->EnumAdapterByLuid(AdapterLuid, IID_PPV_ARGS(&Adapter));
    if (FAILED(hr))
    {
        return hr;
    }

    // Create a D3D device using the render adapter. BGRA support is required by the WHQL test suite.
    hr = D3D11CreateDevice(Adapter.Get(), D3D_DRIVER_TYPE_UNKNOWN, nullptr, D3D11_CREATE_DEVICE_BGRA_SUPPORT, nullptr, 0, D3D11_SDK_VERSION, &Device, nullptr, &DeviceContext);
    if (FAILED(hr))
    {
        // If creating the D3D device failed, it's possible the render GPU was lost (e.g. detachable GPU) or else the
        // system is in a transient state.
        return hr;
    }

    return S_OK;
}

#pragma endregion

#pragma region SwapChainProcessor

SwapChainProcessor::SwapChainProcessor(IDDCX_SWAPCHAIN hSwapChain, shared_ptr<Direct3DDevice> Device, HANDLE NewFrameEvent)
    : m_hSwapChain(hSwapChain), m_Device(Device), m_hAvailableBufferEvent(NewFrameEvent)
{
    m_hTerminateEvent.Attach(CreateEvent(nullptr, FALSE, FALSE, nullptr));

    // Immediately create and run the swap-chain processing thread, passing 'this' as the thread parameter
    m_hThread.Attach(CreateThread(nullptr, 0, RunThread, this, 0, nullptr));
}

SwapChainProcessor::~SwapChainProcessor()
{
    // Alert the swap-chain processing thread to terminate
    SetEvent(m_hTerminateEvent.Get());

    if (m_hThread.Get())
    {
        // Wait for the thread to terminate
        WaitForSingleObject(m_hThread.Get(), INFINITE);
    }
}

DWORD CALLBACK SwapChainProcessor::RunThread(LPVOID Argument)
{
    reinterpret_cast<SwapChainProcessor*>(Argument)->Run();
    return 0;
}

void SwapChainProcessor::Run()
{
    // For improved performance, make use of the Multimedia Class Scheduler Service, which will intelligently
    // prioritize this thread for improved throughput in high CPU-load scenarios.
    DWORD AvTask = 0;
    HANDLE AvTaskHandle = AvSetMmThreadCharacteristicsW(L"Distribution", &AvTask);

    RunCore();
    TraceLoggingWrite(g_Trace, "SwapChainEnded");

    // Always delete the swap-chain object when swap-chain processing loop terminates in order to kick the system to
    // provide a new swap-chain if necessary.
    WdfObjectDelete((WDFOBJECT)m_hSwapChain);
    m_hSwapChain = nullptr;

    AvRevertMmThreadCharacteristics(AvTaskHandle);
}

void SwapChainProcessor::RunCore()
{
    // Get the DXGI device interface
    ComPtr<IDXGIDevice> DxgiDevice;
    HRESULT hr = m_Device->Device.As(&DxgiDevice);
    if (FAILED(hr))
    {
        return;
    }

    IDARG_IN_SWAPCHAINSETDEVICE SetDevice = {};
    SetDevice.pDevice = DxgiDevice.Get();

    hr = IddCxSwapChainSetDevice(m_hSwapChain, &SetDevice);
    if (FAILED(hr))
    {
        return;
    }

    // Acquire and release buffers in a loop
    for (;;)
    {
        ComPtr<IDXGIResource> AcquiredBuffer;

        // Ask for the next buffer from the producer
        IDARG_OUT_RELEASEANDACQUIREBUFFER Buffer = {};
        hr = IddCxSwapChainReleaseAndAcquireBuffer(m_hSwapChain, &Buffer);

        // AcquireBuffer immediately returns STATUS_PENDING if no buffer is yet available
        if (hr == E_PENDING)
        {
            // We must wait for a new buffer
            HANDLE WaitHandles [] =
            {
                m_hAvailableBufferEvent,
                m_hTerminateEvent.Get()
            };
            DWORD WaitResult = WaitForMultipleObjects(ARRAYSIZE(WaitHandles), WaitHandles, FALSE, 16);
            if (WaitResult == WAIT_OBJECT_0 || WaitResult == WAIT_TIMEOUT)
            {
                // We have a new buffer, so try the AcquireBuffer again
                continue;
            }
            else if (WaitResult == WAIT_OBJECT_0 + 1)
            {
                // We need to terminate
                break;
            }
            else
            {
                // The wait was cancelled or something unexpected happened
                hr = HRESULT_FROM_WIN32(WaitResult);
                break;
            }
        }
        else if (SUCCEEDED(hr))
        {
            // A new frame. Edgepad does not want its picture from here: the reference is taken and dropped at once,
            // and no pixel is read, copied, saved or logged.
            AcquiredBuffer.Attach(Buffer.MetaData.pSurface);
            AcquiredBuffer.Reset();

            // Indicate to OS that we have finished initial processing of the frame, it is a hint that
            // OS could start preparing another frame
            hr = IddCxSwapChainFinishedProcessingFrame(m_hSwapChain);
            if (FAILED(hr))
            {
                break;
            }
        }
        else
        {
            // The swap-chain was likely abandoned (e.g. DXGI_ERROR_ACCESS_LOST), so exit the processing loop
            break;
        }
    }
}

#pragma endregion

#pragma region IndirectDeviceContext

IndirectDeviceContext::IndirectDeviceContext(_In_ WDFDEVICE WdfDevice) :
    m_WdfDevice(WdfDevice)
{
    m_Adapter = {};
    m_Watchdog = thread([this] { Watch(); });
}

IndirectDeviceContext::~IndirectDeviceContext()
{
    // The device is going away and takes its monitor with it: only the thread needs stopping.
    StopWatching();
}

void IndirectDeviceContext::StopWatching()
{
    {
        lock_guard<mutex> Lock(m_Lock);
        m_Stopping = true;
    }
    m_Wake.notify_all();
    if (m_Watchdog.joinable())
    {
        m_Watchdog.join();
    }
}

// IddCx runs our swap chain callbacks on the device's queue and goes on using the monitor after they return. A departure
// destroys the monitor at once, so any other thread stops the queue first and waits until nothing is running on it.
// Never from the queue's own thread, and never with m_Lock held: a request on the queue may be waiting for it.
template <typename Action>
void IndirectDeviceContext::OffQueue(Action&& Run)
{
    lock_guard<mutex> Turn(m_OffQueue);
    const ULONGLONG Started = GetTickCount64();
    WDFQUEUE Queue = nullptr;
    {
        lock_guard<mutex> Lock(m_Lock);
        Queue = m_Queue;
    }
    // No queue yet: nothing was ever added, so there is nothing to wait for.
    if (Queue != nullptr)
    {
        WdfIoQueueStopSynchronously(Queue);
        TraceLoggingWrite(g_Trace, "QueueStopped", TraceLoggingUInt64(GetTickCount64() - Started, "ms"));
    }
    {
        lock_guard<mutex> Lock(m_Lock);
        Run();
    }
    if (Queue != nullptr)
    {
        WdfIoQueueStart(Queue);
    }
}

void IndirectDeviceContext::Watch()
{
    unique_lock<mutex> Lock(m_Lock);
    while (!m_Stopping)
    {
        m_Wake.wait_for(Lock, chrono::milliseconds(WatchdogPollMs));
        if (!m_Stopping && m_Lease.Expired(GetTickCount64()))
        {
            Lock.unlock();
            // Checked again with the queue stopped: a client may have added again in between.
            OffQueue([this] { if (!m_Stopping && m_Lease.Expired(GetTickCount64())) { Depart(); } });
            Lock.lock();
        }
    }
}

// A client's last handle closed.
void IndirectDeviceContext::Release(const void* Owner)
{
    {
        lock_guard<mutex> Lock(m_Lock);
        if (m_Stopping || !m_Lease.OwnedBy(Owner))
        {
            return;
        }
    }
    OffQueue([&] { if (m_Lease.OwnedBy(Owner)) { Depart(); } });
}

// The lock is held.
void IndirectDeviceContext::Depart()
{
    // A departure that fails keeps the lease, and the watchdog tries again.
    if (m_Monitor == nullptr)
    {
        return;
    }
    const ULONGLONG Started = GetTickCount64();
    TraceLoggingWrite(g_Trace, "DepartStart");
    const NTSTATUS Status = IddCxMonitorDeparture(m_Monitor);
    TraceLoggingWrite(g_Trace, "Departed", TraceLoggingNTStatus(Status, "status"), TraceLoggingUInt64(GetTickCount64() - Started, "ms"));
    if (NT_SUCCESS(Status))
    {
        m_Monitor = nullptr;
        m_Lease.Drop();
    }
}

bool IndirectDeviceContext::Remove(const void* Owner)
{
    lock_guard<mutex> Lock(m_Lock);
    if (!m_Lease.OwnedBy(Owner))
    {
        return false;
    }
    Depart();
    return !m_Lease.Held();
}

bool IndirectDeviceContext::Ping(const void* Owner)
{
    lock_guard<mutex> Lock(m_Lock);
    return m_Lease.Ping(Owner, GetTickCount64());
}

NTSTATUS IndirectDeviceContext::Add(const void* Owner, WDFQUEUE Queue, const EdgepadDisplayMode& Mode, EdgepadDisplayAdded& Added)
{
    if (!edgepad::IsValidMode(Mode.Width, Mode.Height, Mode.Refresh))
    {
        return STATUS_INVALID_PARAMETER;
    }

    lock_guard<mutex> Lock(m_Lock);
    if (Queue == nullptr)
    {
        return STATUS_INVALID_DEVICE_STATE;
    }
    if (!m_Ready)
    {
        return STATUS_DEVICE_NOT_READY;
    }
    if (m_Lease.Held())
    {
        return STATUS_DEVICE_BUSY;
    }

    TraceLoggingWrite(g_Trace, "AddStart", TraceLoggingUInt32(Mode.Width, "width"), TraceLoggingUInt32(Mode.Height, "height"),
        TraceLoggingBoolean(Queue == WdfDeviceGetDefaultQueue(m_WdfDevice), "default"));
    m_Queue = Queue;
    s_Mode.store((static_cast<uint64_t>(Mode.Width) << 32) | (static_cast<uint64_t>(Mode.Height) << 16) | Mode.Refresh);

    WDF_OBJECT_ATTRIBUTES Attr;
    WDF_OBJECT_ATTRIBUTES_INIT_CONTEXT_TYPE(&Attr, IndirectMonitorContextWrapper);
    Attr.EvtCleanupCallback = [](WDFOBJECT Object)
    {
        TraceLoggingWrite(g_Trace, "MonitorCleanup");
        auto* pWrapper = WdfObjectGet_IndirectMonitorContextWrapper(Object);
        if (pWrapper)
        {
            pWrapper->Cleanup();
        }
    };

    IDDCX_MONITOR_INFO MonitorInfo = {};
    MonitorInfo.Size = sizeof(MonitorInfo);
    MonitorInfo.MonitorType = DISPLAYCONFIG_OUTPUT_TECHNOLOGY_HDMI;
    MonitorInfo.ConnectorIndex = 0;
    MonitorInfo.MonitorContainerId = s_MonitorContainerId;
    MonitorInfo.MonitorDescription.Size = sizeof(MonitorInfo.MonitorDescription);
    MonitorInfo.MonitorDescription.Type = IDDCX_MONITOR_DESCRIPTION_TYPE_EDID;
    MonitorInfo.MonitorDescription.DataSize = static_cast<UINT>(s_Edid.size());
    MonitorInfo.MonitorDescription.pData = const_cast<uint8_t*>(s_Edid.data());

    IDARG_IN_MONITORCREATE MonitorCreate = {};
    MonitorCreate.ObjectAttributes = &Attr;
    MonitorCreate.pMonitorInfo = &MonitorInfo;

    IDARG_OUT_MONITORCREATE MonitorCreateOut = {};
    NTSTATUS Status = IddCxMonitorCreate(m_Adapter, &MonitorCreate, &MonitorCreateOut);
    TraceLoggingWrite(g_Trace, "Created", TraceLoggingNTStatus(Status, "status"));
    if (!NT_SUCCESS(Status))
    {
        return Status;
    }

    auto* pWrapper = WdfObjectGet_IndirectMonitorContextWrapper(MonitorCreateOut.MonitorObject);
    pWrapper->Create();

    IDARG_OUT_MONITORARRIVAL ArrivalOut = {};
    Status = pWrapper->pContext ? IddCxMonitorArrival(MonitorCreateOut.MonitorObject, &ArrivalOut) : STATUS_INSUFFICIENT_RESOURCES;
    TraceLoggingWrite(g_Trace, "Arrived", TraceLoggingNTStatus(Status, "status"));
    if (!NT_SUCCESS(Status))
    {
        WdfObjectDelete(MonitorCreateOut.MonitorObject);
        return Status;
    }

    m_Monitor = MonitorCreateOut.MonitorObject;
    m_Lease.Take(Owner, GetTickCount64());
    Added.AdapterLuid = ArrivalOut.OsAdapterLuid;
    Added.TargetId = ArrivalOut.OsTargetId;
    return STATUS_SUCCESS;
}

void IndirectDeviceContext::SetReady(bool Ready)
{
    lock_guard<mutex> Lock(m_Lock);
    m_Ready = Ready;
}

void IndirectDeviceContext::InitAdapter()
{
    IDDCX_ADAPTER_CAPS AdapterCaps = {};
    AdapterCaps.Size = sizeof(AdapterCaps);

    AdapterCaps.MaxMonitorsSupported = 1;
    AdapterCaps.EndPointDiagnostics.Size = sizeof(AdapterCaps.EndPointDiagnostics);
    AdapterCaps.EndPointDiagnostics.GammaSupport = IDDCX_FEATURE_IMPLEMENTATION_NONE;
    AdapterCaps.EndPointDiagnostics.TransmissionType = IDDCX_TRANSMISSION_TYPE_WIRED_OTHER;

    AdapterCaps.EndPointDiagnostics.pEndPointFriendlyName = L"Edgepad Display";
    AdapterCaps.EndPointDiagnostics.pEndPointManufacturerName = L"Edgepad";
    AdapterCaps.EndPointDiagnostics.pEndPointModelName = L"Edgepad Display";

    IDDCX_ENDPOINT_VERSION Version = {};
    Version.Size = sizeof(Version);
    Version.MajorVer = EDGEPAD_DISPLAY_VERSION;
    AdapterCaps.EndPointDiagnostics.pFirmwareVersion = &Version;
    AdapterCaps.EndPointDiagnostics.pHardwareVersion = &Version;

    WDF_OBJECT_ATTRIBUTES Attr;
    WDF_OBJECT_ATTRIBUTES_INIT_CONTEXT_TYPE(&Attr, IndirectDeviceContextWrapper);

    IDARG_IN_ADAPTER_INIT AdapterInit = {};
    AdapterInit.WdfDevice = m_WdfDevice;
    AdapterInit.pCaps = &AdapterCaps;
    AdapterInit.ObjectAttributes = &Attr;

    IDARG_OUT_ADAPTER_INIT AdapterInitOut = {};
    if (NT_SUCCESS(IddCxAdapterInitAsync(&AdapterInit, &AdapterInitOut)))
    {
        {
            lock_guard<mutex> Lock(m_Lock);
            m_Adapter = AdapterInitOut.AdapterObject;
        }
        WdfObjectGet_IndirectDeviceContextWrapper(AdapterInitOut.AdapterObject)->pContext = this;
    }
}

#pragma endregion

#pragma region IndirectMonitorContext

// No lock is held while a frame thread is waited for: the old one is taken out under the lock and ended after it.
void IndirectMonitorContext::AssignSwapChain(IDDCX_SWAPCHAIN SwapChain, LUID RenderAdapter, HANDLE NewFrameEvent)
{
    TraceLoggingWrite(g_Trace, "Assign");
    unique_ptr<SwapChainProcessor> Old;
    uint64_t Unassigns = 0;
    {
        lock_guard<mutex> Lock(m_Lock);
        Old = move(m_ProcessingThread);
        Unassigns = m_Unassigns;
    }
    Old.reset();

    // This takes a while, and a departure can unassign the monitor in the middle of it.
    auto Device = make_shared<Direct3DDevice>(RenderAdapter);
    const bool Made = SUCCEEDED(Device->Init());
    {
        lock_guard<mutex> Lock(m_Lock);
        if (Made && !m_Departed && Unassigns == m_Unassigns)
        {
            // Create a new swap-chain processing thread
            m_ProcessingThread.reset(new SwapChainProcessor(SwapChain, Device, NewFrameEvent));
            return;
        }
    }

    // It's important to delete the swap-chain if it is not used, so that the OS knows to generate a new one.
    TraceLoggingWrite(g_Trace, "SwapChainDropped", TraceLoggingBoolean(Made, "device"));
    WdfObjectDelete(SwapChain);
}

void IndirectMonitorContext::UnassignSwapChain()
{
    TraceLoggingWrite(g_Trace, "Unassign");
    unique_ptr<SwapChainProcessor> Old;
    {
        lock_guard<mutex> Lock(m_Lock);
        m_Unassigns++;
        Old = move(m_ProcessingThread);
    }
    // Stop processing the last swap-chain
    Old.reset();
}

void IndirectMonitorContext::Depart()
{
    {
        lock_guard<mutex> Lock(m_Lock);
        m_Departed = true;
    }
    UnassignSwapChain();
}

#pragma endregion

#pragma region DDI Callbacks

_Use_decl_annotations_
NTSTATUS EdgepadAdapterInitFinished(IDDCX_ADAPTER AdapterObject, const IDARG_IN_ADAPTER_INIT_FINISHED* pInArgs)
{
    // No monitor here: one appears only when a client asks.
    auto* pContext = WdfObjectGet_IndirectDeviceContextWrapper(AdapterObject)->pContext;
    if (pContext)
    {
        pContext->SetReady(NT_SUCCESS(pInArgs->AdapterInitStatus));
    }
    return STATUS_SUCCESS;
}

_Use_decl_annotations_
NTSTATUS EdgepadAdapterCommitModes(IDDCX_ADAPTER, const IDARG_IN_COMMITMODES*)
{
    return STATUS_SUCCESS;
}

_Use_decl_annotations_
NTSTATUS EdgepadParseMonitorDescription(const IDARG_IN_PARSEMONITORDESCRIPTION* pInArgs, IDARG_OUT_PARSEMONITORDESCRIPTION* pOutArgs)
{
    pOutArgs->MonitorModeBufferOutputCount = 1;
    if (pInArgs->MonitorModeBufferInputCount == 0)
    {
        return STATUS_SUCCESS;
    }

    const EdgepadDisplayMode Mode = CurrentMode();
    pInArgs->pMonitorModes[0] = CreateIddCxMonitorMode(Mode.Width, Mode.Height, Mode.Refresh, IDDCX_MONITOR_MODE_ORIGIN_MONITORDESCRIPTOR);
    pOutArgs->PreferredMonitorModeIdx = 0;
    return STATUS_SUCCESS;
}

_Use_decl_annotations_
NTSTATUS EdgepadMonitorGetDefaultModes(IDDCX_MONITOR, const IDARG_IN_GETDEFAULTDESCRIPTIONMODES* pInArgs, IDARG_OUT_GETDEFAULTDESCRIPTIONMODES* pOutArgs)
{
    pOutArgs->DefaultMonitorModeBufferOutputCount = 1;
    if (pInArgs->DefaultMonitorModeBufferInputCount != 0)
    {
        const EdgepadDisplayMode Mode = CurrentMode();
        pInArgs->pDefaultMonitorModes[0] = CreateIddCxMonitorMode(Mode.Width, Mode.Height, Mode.Refresh);
        pOutArgs->PreferredMonitorModeIdx = 0;
    }
    return STATUS_SUCCESS;
}

_Use_decl_annotations_
NTSTATUS EdgepadMonitorQueryModes(IDDCX_MONITOR, const IDARG_IN_QUERYTARGETMODES* pInArgs, IDARG_OUT_QUERYTARGETMODES* pOutArgs)
{
    pOutArgs->TargetModeBufferOutputCount = 1;
    if (pInArgs->TargetModeBufferInputCount >= 1)
    {
        const EdgepadDisplayMode Mode = CurrentMode();
        pInArgs->pTargetModes[0] = CreateIddCxTargetMode(Mode.Width, Mode.Height, Mode.Refresh);
    }
    return STATUS_SUCCESS;
}

_Use_decl_annotations_
NTSTATUS EdgepadMonitorAssignSwapChain(IDDCX_MONITOR MonitorObject, const IDARG_IN_SETSWAPCHAIN* pInArgs)
{
    if (auto pContext = WdfObjectGet_IndirectMonitorContextWrapper(MonitorObject)->Get())
    {
        pContext->AssignSwapChain(pInArgs->hSwapChain, pInArgs->RenderAdapterLuid, pInArgs->hNextSurfaceAvailable);
    }
    else
    {
        WdfObjectDelete(pInArgs->hSwapChain);
    }
    return STATUS_SUCCESS;
}

_Use_decl_annotations_
NTSTATUS EdgepadMonitorUnassignSwapChain(IDDCX_MONITOR MonitorObject)
{
    if (auto pContext = WdfObjectGet_IndirectMonitorContextWrapper(MonitorObject)->Get())
    {
        pContext->UnassignSwapChain();
    }
    return STATUS_SUCCESS;
}

#pragma endregion
