//! `--shot out.bmp --page home --lang ar [--dark] [--units file] [--scene name] [--dialog name]`: draws
//! one page of the sample into a picture, with no window. For CI, which looks at what the pages look like.

use std::collections::{BTreeMap, HashMap};
use std::sync::mpsc::channel;

use edgepad_core::{
    Engine, MediaStatus, SampleEngine, Scenario, Stage, VideoState, VideoUnit, WebcamState,
};
use edgepad_gui::pages::{self, Dialog, Model, View, PAGES};
use edgepad_gui::{gpu, text, video};
use egui::{pos2, vec2, TextureOptions};
use egui_wgpu::{RendererOptions, ScreenDescriptor};

const WIDTH: u32 = 1080;
const HEIGHT: u32 = 720;

fn option<'a>(args: &'a [String], name: &str) -> Option<&'a str> {
    let at = args.iter().position(|a| a == name)?;
    args.get(at + 1).map(String::as_str)
}

/// The test file's units through the real decoder, as the camera's stream; the last picture.
fn decoded(path: &str) -> Result<egui::ColorImage, String> {
    let data = std::fs::read(path).map_err(|e| e.to_string())?;
    let (sender, units) = channel();
    let mut at = 0;
    while at + 5 <= data.len() {
        let length = u32::from_le_bytes([data[at], data[at + 1], data[at + 2], data[at + 3]]);
        let end = at + 5 + length as usize;
        let mut payload = vec![3, data[at + 4]];
        payload.extend_from_slice(&[0; 8]);
        payload.extend_from_slice(data.get(at + 5..end).ok_or("the units file is cut short")?);
        let _ = sender.send(VideoUnit { stream: 3, payload });
        at = end;
    }
    drop(sender);
    let newest = video::Newest::default();
    let (done, finished) = channel::<()>();
    // The decoder thread drops `done` with its closures when the units run out.
    video::decode(
        units,
        std::sync::Arc::clone(&newest),
        move |_| {
            let _ = &done;
        },
        || {},
        |_| {},
    );
    while finished.recv().is_ok() {}
    let image = newest.lock().map_err(|e| e.to_string())?[1].take();
    image.ok_or_else(|| "no picture was decoded".to_string())
}

pub fn run(args: &[String]) -> Result<(), String> {
    let out = option(args, "--shot").ok_or("--shot needs a file")?;
    let language = option(args, "--lang").unwrap_or("en");
    let page = option(args, "--page")
        .and_then(|name| PAGES.iter().find(|p| p.0 == name))
        .map_or("home", |p| p.0);
    let scene = match option(args, "--scene") {
        Some(name) => serde_json::from_value(name.into()).map_err(|e| e.to_string())?,
        None => Scenario::Connected,
    };
    let dialog = match option(args, "--dialog") {
        Some(name) => Some(Dialog::named(name).ok_or("no such dialog")?),
        None => None,
    };
    let engine = SampleEngine::new(scene);
    let mut state = engine.subscribe().0;
    state.settings.language = language.to_string();
    let strings = pages::table(language, &BTreeMap::new());
    edgepad_core::set_strings(strings.clone());

    let context = egui::Context::default();
    context.set_fonts(text::fonts(language));
    context.all_styles_mut(|style| style.animation_time = 0.0);
    let mut pictures = [None, None];
    let mut videos = HashMap::new();
    let mut webcam = None;
    if let Some(path) = option(args, "--units") {
        let image = decoded(path)?;
        let [width, height] = image.resolution();
        state.camera.live = true;
        state.camera.status = MediaStatus::Live;
        videos.insert(
            3,
            VideoState {
                stream: 3,
                state: Stage::Live,
                width: width as u32,
                height: height as u32,
                turn: 0,
            },
        );
        pictures[1] = Some(context.load_texture("picture1", image, TextureOptions::LINEAR));
        webcam = Some(WebcamState::Ready);
    }
    let mut model = Model {
        state,
        strings,
        language: language.to_string(),
        rtl: language == "ar",
        page: "home",
        dark: args.iter().any(|a| a == "--dark"),
        pictures,
        videos,
        webcam,
    };
    // As the window arrives there, with what it tells the engine.
    let mut view = View::default();
    let to = if dialog == Some(Dialog::Pair) {
        "devices/pair"
    } else {
        page
    };
    for command in pages::arrive(&mut model, &mut view, to) {
        // A refusal leaves the picture as the sample was.
        let _ = engine.dispatch(command);
    }
    let now = engine.subscribe().0;
    model.state.pairing = now.pairing;
    view.dialog = dialog;

    let instance = wgpu::Instance::new(wgpu::InstanceDescriptor {
        backends: wgpu::Backends::DX12,
        ..wgpu::InstanceDescriptor::new_without_display_handle()
    });
    let adapter = gpu::wait(instance.request_adapter(&wgpu::RequestAdapterOptions::default()))
        .map_err(|e| e.to_string())?;
    let info = adapter.get_info();
    println!(
        "adapter: {} ({:?}, {:?})",
        info.name, info.device_type, info.backend
    );
    let (device, queue) = gpu::wait(adapter.request_device(&wgpu::DeviceDescriptor::default()))
        .map_err(|e| e.to_string())?;
    let format = wgpu::TextureFormat::Rgba8Unorm;
    let mut renderer = egui_wgpu::Renderer::new(&device, format, RendererOptions::default());

    // A few passes: the first only measures, and a scroll area settles on the next.
    let mut output = None;
    let mut textures = Vec::new();
    for pass in 0..3 {
        let input = egui::RawInput {
            screen_rect: Some(egui::Rect::from_min_size(
                pos2(0.0, 0.0),
                vec2(WIDTH as f32, HEIGHT as f32),
            )),
            time: Some(f64::from(pass)),
            ..egui::RawInput::default()
        };
        let mut drawn = context.run_ui(input, |ui| {
            pages::draw(ui, &model, &mut view);
        });
        textures.push(std::mem::take(&mut drawn.textures_delta));
        output = Some(drawn);
    }
    let output = output.ok_or("nothing was drawn")?;
    for delta in &textures {
        for (id, images) in &delta.set {
            for image in images {
                renderer.update_texture(&device, &queue, *id, image);
            }
        }
    }
    let primitives = context.tessellate(output.shapes, output.pixels_per_point);
    let screen = ScreenDescriptor {
        size_in_pixels: [WIDTH, HEIGHT],
        pixels_per_point: output.pixels_per_point,
    };
    let size = wgpu::Extent3d {
        width: WIDTH,
        height: HEIGHT,
        depth_or_array_layers: 1,
    };
    let target = device.create_texture(&wgpu::TextureDescriptor {
        label: None,
        size,
        mip_level_count: 1,
        sample_count: 1,
        dimension: wgpu::TextureDimension::D2,
        format,
        usage: wgpu::TextureUsages::RENDER_ATTACHMENT | wgpu::TextureUsages::COPY_SRC,
        view_formats: &[],
    });
    // Rows of a copy are aligned to 256 bytes.
    let row = (WIDTH * 4).next_multiple_of(256);
    let buffer = device.create_buffer(&wgpu::BufferDescriptor {
        label: None,
        size: u64::from(row * HEIGHT),
        usage: wgpu::BufferUsages::COPY_DST | wgpu::BufferUsages::MAP_READ,
        mapped_at_creation: false,
    });
    let mut encoder = device.create_command_encoder(&wgpu::CommandEncoderDescriptor::default());
    let extra = renderer.update_buffers(&device, &queue, &mut encoder, &primitives, &screen);
    {
        let view = target.create_view(&wgpu::TextureViewDescriptor::default());
        let mut pass = encoder
            .begin_render_pass(&wgpu::RenderPassDescriptor {
                color_attachments: &[Some(wgpu::RenderPassColorAttachment {
                    view: &view,
                    depth_slice: None,
                    resolve_target: None,
                    ops: wgpu::Operations {
                        load: wgpu::LoadOp::Clear(wgpu::Color::BLACK),
                        store: wgpu::StoreOp::Store,
                    },
                })],
                ..wgpu::RenderPassDescriptor::default()
            })
            .forget_lifetime();
        renderer.render(&mut pass, &primitives, &screen);
    }
    encoder.copy_texture_to_buffer(
        target.as_image_copy(),
        wgpu::TexelCopyBufferInfo {
            buffer: &buffer,
            layout: wgpu::TexelCopyBufferLayout {
                offset: 0,
                bytes_per_row: Some(row),
                rows_per_image: None,
            },
        },
        size,
    );
    queue.submit(extra.into_iter().chain([encoder.finish()]));
    buffer.map_async(wgpu::MapMode::Read, .., |_| {});
    device
        .poll(wgpu::PollType::wait_indefinitely())
        .map_err(|e| e.to_string())?;
    let pixels = buffer.get_mapped_range(..).map_err(|e| e.to_string())?;
    std::fs::write(out, bmp(&pixels, row as usize)).map_err(|e| e.to_string())
}

/// A 32-bit BMP, rows from the top, which CI turns into a PNG.
fn bmp(rgba: &[u8], row: usize) -> Vec<u8> {
    let length = WIDTH * HEIGHT * 4;
    let mut out = b"BM".to_vec();
    for value in [54 + length, 0, 54, 40, WIDTH, HEIGHT.wrapping_neg()] {
        out.extend_from_slice(&value.to_le_bytes());
    }
    out.extend_from_slice(&[1, 0, 32, 0]);
    for value in [0, length, 2835, 2835, 0, 0] {
        out.extend_from_slice(&u32::to_le_bytes(value));
    }
    for line in rgba.chunks_exact(row) {
        for pixel in line[..WIDTH as usize * 4].as_chunks::<4>().0 {
            out.extend_from_slice(&[pixel[2], pixel[1], pixel[0], pixel[3]]);
        }
    }
    out
}
