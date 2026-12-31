// Derived from microsoft/Windows-driver-samples video/IndirectDisplay/IddSampleDriver/Driver.h.
// Copyright (c) Microsoft Corporation. MS-PL, see ..\LICENSE-MS-PL.txt.
#pragma once

#define NOMINMAX
#include <windows.h>
#include <winioctl.h>
#include <bugcodes.h>
#include <wudfwdm.h>
#include <wdf.h>
#include <iddcx.h>

#include <dxgi1_5.h>
#include <d3d11_2.h>
#include <avrt.h>
#include <wrl.h>
#include <TraceLoggingProvider.h>

#include <atomic>
#include <chrono>
#include <condition_variable>
#include <memory>
#include <mutex>
#include <new>
#include <thread>

#include "../include/edgepad_display_logic.h"

struct EdgepadDisplayMode;
struct EdgepadDisplayAdded;

namespace Microsoft
{
    namespace WRL
    {
        namespace Wrappers
        {
            // Adds a wrapper for thread handles to the existing set of WRL handle wrapper classes
            typedef HandleT<HandleTraits::HANDLENullTraits> Thread;
        }
    }
}

namespace Microsoft
{
    namespace IndirectDisp
    {
        // A Direct3D device on the adapter Windows renders with; a swap chain cannot be drained without one.
        struct Direct3DDevice
        {
            Direct3DDevice(LUID AdapterLuid);
            Direct3DDevice();
            HRESULT Init();

            LUID AdapterLuid;
            Microsoft::WRL::ComPtr<IDXGIFactory5> DxgiFactory;
            Microsoft::WRL::ComPtr<IDXGIAdapter1> Adapter;
            Microsoft::WRL::ComPtr<ID3D11Device> Device;
            Microsoft::WRL::ComPtr<ID3D11DeviceContext> DeviceContext;
        };

        // Drains an indirect display swap chain on its own thread.
        class SwapChainProcessor
        {
        public:
            SwapChainProcessor(IDDCX_SWAPCHAIN hSwapChain, std::shared_ptr<Direct3DDevice> Device, HANDLE NewFrameEvent);
            ~SwapChainProcessor();

        private:
            static DWORD CALLBACK RunThread(LPVOID Argument);

            void Run();
            void RunCore();

            IDDCX_SWAPCHAIN m_hSwapChain;
            std::shared_ptr<Direct3DDevice> m_Device;
            HANDLE m_hAvailableBufferEvent;
            Microsoft::WRL::Wrappers::Thread m_hThread;
            Microsoft::WRL::Wrappers::Event m_hTerminateEvent;
        };

        // The adapter and its one monitor. Add, Remove, Ping, Release and the watchdog thread share one lock.
        class IndirectDeviceContext
        {
        public:
            IndirectDeviceContext(_In_ WDFDEVICE WdfDevice);
            ~IndirectDeviceContext();

            void InitAdapter();
            void SetReady(bool Ready);
            NTSTATUS Add(const void* Owner, WDFQUEUE Queue, const EdgepadDisplayMode& Mode, EdgepadDisplayAdded& Added);
            bool Remove(const void* Owner);
            bool Ping(const void* Owner);
            void Release(const void* Owner);
            void StopWatching();

        private:
            void Watch();
            void Depart();
            template <typename Action> void OffQueue(Action&& Run);

            WDFDEVICE m_WdfDevice;
            // IddCx owns this queue and offers no way to ask for it, and a lease exists only after a request came through it.
            WDFQUEUE m_Queue = nullptr;
            std::mutex m_OffQueue;
            IDDCX_ADAPTER m_Adapter;
            IDDCX_MONITOR m_Monitor = nullptr;
            bool m_Ready = false;
            bool m_Stopping = false;
            edgepad::Lease m_Lease;
            std::mutex m_Lock;
            std::condition_variable m_Wake;
            std::thread m_Watchdog;
        };

        class IndirectMonitorContext
        {
        public:
            void AssignSwapChain(IDDCX_SWAPCHAIN SwapChain, LUID RenderAdapter, HANDLE NewFrameEvent);
            void UnassignSwapChain();
            void Depart();

        private:
            std::mutex m_Lock;
            std::unique_ptr<SwapChainProcessor> m_ProcessingThread;
            uint64_t m_Unassigns = 0;
            bool m_Departed = false;
        };
    }
}
