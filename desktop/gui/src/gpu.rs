//! Direct3D 12, on the graphics card where there is one and on Windows' own software device (WARP)
//! where there is none: over Remote Desktop, in a virtual machine, without a driver. OpenGL would need
//! a driver.

use std::future::Future;
use std::sync::Arc;
use std::task::{Context, Poll, Waker};

use egui_wgpu::{WgpuConfiguration, WgpuSetup, WgpuSetupCreateNew};

/// wgpu's native futures are ready when asked; nothing here has to wait to be woken.
pub fn wait<T>(future: impl Future<Output = T>) -> T {
    let mut future = std::pin::pin!(future);
    let mut context = Context::from_waker(Waker::noop());
    loop {
        if let Poll::Ready(value) = future.as_mut().poll(&mut context) {
            return value;
        }
        std::thread::yield_now();
    }
}

pub fn configuration() -> WgpuConfiguration {
    let mut setup = WgpuSetupCreateNew::without_display_handle();
    setup.instance_descriptor.backends = wgpu::Backends::DX12;
    setup.native_adapter_selector = Some(Arc::new(|adapters: &[wgpu::Adapter], _| {
        // A real card first; WARP says it is a processor.
        adapters
            .iter()
            .min_by_key(|a| a.get_info().device_type == wgpu::DeviceType::Cpu)
            .cloned()
            .ok_or_else(|| "no Direct3D 12 device".to_string())
    }));
    // The default sets device memory aside in blocks of 256 MB for games; a window of text needs few.
    setup.device_descriptor = Arc::new(|_| wgpu::DeviceDescriptor {
        label: Some("edgepad"),
        required_limits: wgpu::Limits {
            max_texture_dimension_2d: 8192,
            ..wgpu::Limits::default()
        },
        memory_hints: wgpu::MemoryHints::MemoryUsage,
        ..wgpu::DeviceDescriptor::default()
    });
    WgpuConfiguration {
        wgpu_setup: WgpuSetup::CreateNew(setup),
        ..WgpuConfiguration::default()
    }
}
