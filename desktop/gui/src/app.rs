//! The tray icon, the window when there is one, and the engine.

use std::collections::{BTreeMap, HashMap};
use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::{Arc, Mutex, PoisonError};
use std::thread;
use std::time::{Duration, Instant};

use edgepad_core::{
    action, mark_icon, menu, text, tooltip, Action, Command, Dots, Engine, Event, Fault, Item,
    PipeEngine, SampleEngine, Scenario, Stage, Theme, VideoUnit, WebcamHandle, WebcamState,
    CAMERA_STREAM,
};
use edgepad_gui::capture::{self, Captures, Shape};
use edgepad_gui::pages::macros::After;
use edgepad_gui::pages::{self, Act, Dialog, Model, View, PAGES};
use edgepad_gui::{gpu, ico, text as fonts, video};
use egui::{ColorImage, TextureOptions, ViewportId};
use egui_winit::accesskit_winit;
use tray_icon::menu::{
    CheckMenuItem, IsMenuItem, Menu, MenuEvent, MenuItem, PredefinedMenuItem, Submenu,
};
use tray_icon::{Icon, MouseButton, MouseButtonState, TrayIcon, TrayIconBuilder, TrayIconEvent};
use windows_sys::Win32::UI::WindowsAndMessaging::{
    AllowSetForegroundWindow, GetSystemMetrics, MessageBoxW, SetForegroundWindow, MB_ICONWARNING,
    MB_OK, SM_CXSMICON,
};
use winit::application::ApplicationHandler;
use winit::dpi::LogicalSize;
use winit::event::WindowEvent;
use winit::event_loop::{ActiveEventLoop, ControlFlow, EventLoop, EventLoopProxy};
use winit::platform::windows::{IconExtWindows, WindowAttributesExtWindows};
use winit::raw_window_handle::{HasWindowHandle, RawWindowHandle};
use winit::window::{Fullscreen, Theme as Frame, Window, WindowId};

use crate::{taskbar, webcam};

enum Wake {
    Engine(Box<Event>),
    Tray(TrayIconEvent),
    Menu(MenuEvent),
    /// A new picture is waiting.
    Picture,
    /// The taskbar changed its shade.
    Taskbar,
    /// The webcam's state, and whether it is running.
    Webcam(WebcamState, bool),
    Trouble(video::Trouble),
    /// The list of captures or the recording changed.
    Captured,
    /// The engine refused a command: the key of the sentence that says why.
    Refused(&'static str),
    Access(accesskit_winit::Event),
}

impl From<accesskit_winit::Event> for Wake {
    fn from(event: accesskit_winit::Event) -> Self {
        Wake::Access(event)
    }
}

/// Everything that exists only while the window is open.
struct Shown {
    window: Arc<Window>,
    context: egui::Context,
    input: egui_winit::State,
    painter: egui_wgpu::winit::Painter,
    /// When egui next wants to draw by itself: a running animation.
    wake: Option<Instant>,
}

// Temporary: what paints the ticking window.
#[derive(Default)]
struct Trace {
    since: Option<Instant>,
    counts: BTreeMap<String, u128>,
}

impl Trace {
    fn add(&mut self, key: String, n: u128) {
        *self.counts.entry(key).or_default() += n;
        let since = *self.since.get_or_insert_with(Instant::now);
        if since.elapsed().as_secs() >= 10 {
            eprintln!("--- trace over {} ms", since.elapsed().as_millis());
            for (key, n) in std::mem::take(&mut self.counts) {
                eprintln!("{n:>10} {key}");
            }
            self.since = None;
        }
    }

    fn one<T: std::fmt::Debug>(&mut self, kind: &str, what: &T) {
        let text = format!("{what:?}");
        let name = text.split(['(', ' ', '{']).next().unwrap_or_default();
        self.add(format!("{kind} {name}"), 1);
    }
}

struct App {
    trace: Trace,
    proxy: EventLoopProxy<Wake>,
    piped: Option<Arc<PipeEngine>>,
    commands: Sender<Command>,
    newest: video::Newest,
    model: Model,
    view: View,
    sent: BTreeMap<String, String>,
    tray: Option<TrayIcon>,
    tray_shows: Option<(Vec<Item>, Dots, String, bool)>,
    /// Who the engine was last told is marked in the tray.
    marked: Option<String>,
    captures: Captures,
    /// The newest picture of the camera, which a photo is made of.
    still: Option<Arc<ColorImage>>,
    /// The picture the recording began with.
    began: Shape,
    window_only: bool,
    broken: [bool; 2],
    /// The way to the decoder's thread, to have it try a stream again.
    decoder: Option<Sender<VideoUnit>>,
    /// Only with the real engine.
    webcam: Option<WebcamHandle>,
    /// The phone's camera is going to the webcam now.
    webcam_running: bool,
    shown: Option<Shown>,
    /// The window is to be opened as soon as the loop runs.
    open_at_start: bool,
}

/// The shipped tray icons, for a light and a dark taskbar.
const ICONS: [&[u8]; 2] = [
    include_bytes!("../../../windows/src/Edgepad/Assets/tray-light.ico"),
    include_bytes!("../../../windows/src/Edgepad/Assets/tray-dark.ico"),
];

/// The tile that matches the taskbar at the tray's own size, with its marks.
fn mark(dots: Dots, dark: bool) -> Option<Icon> {
    // SAFETY: takes a number and touches no memory.
    let wanted = unsafe { GetSystemMetrics(SM_CXSMICON) };
    let (mut rgba, side) = ico::rgba(ICONS[usize::from(dark)], u32::try_from(wanted).ok()?)?;
    mark_icon(&mut rgba, side, dots, dark);
    Icon::from_rgba(rgba, side, side).ok()
}

fn entries(items: &[Item]) -> Result<Vec<Box<dyn IsMenuItem>>, tray_icon::menu::Error> {
    let mut built: Vec<Box<dyn IsMenuItem>> = Vec::new();
    for item in items {
        built.push(match item {
            Item::Status(label) => Box::new(MenuItem::new(label, false, None)),
            Item::Button { id, label, enabled } => {
                Box::new(MenuItem::with_id(*id, label, *enabled, None))
            }
            Item::Check {
                id,
                label,
                enabled,
                on,
            } => Box::new(CheckMenuItem::with_id(*id, label, *enabled, *on, None)),
            Item::Submenu { label, items } => {
                let submenu = Submenu::new(label, true);
                for entry in entries(items)? {
                    submenu.append(entry.as_ref())?;
                }
                Box::new(submenu)
            }
            Item::Separator => Box::new(PredefinedMenuItem::separator()),
        });
    }
    Ok(built)
}

/// Brings the window to the front only where Windows allows it, and otherwise flashes the taskbar.
/// Never winit's `focus_window`: it makes up an Alt press, which breaks the user's Alt+Tab.
fn front(window: &Window) {
    let Ok(RawWindowHandle::Win32(handle)) = window.window_handle().map(|h| h.as_raw()) else {
        return;
    };
    // SAFETY: takes the handle of a window that exists and touches no memory.
    if unsafe { SetForegroundWindow(handle.hwnd.get() as _) } == 0 {
        window.request_user_attention(Some(winit::window::UserAttentionType::Informational));
    }
}

impl App {
    fn run_command(&mut self, command: Command) {
        match command {
            // Stop ends the webcam and a recording at once, whoever said it: the page or the tray.
            Command::CameraLive { on: false, .. } => {
                if let Some(webcam) = &self.webcam {
                    webcam.stop();
                }
                self.captures.stop();
            }
            // Asked to start again, after the decoder gave up too.
            Command::CameraLive { on: true, .. } => self.retry(CAMERA_STREAM),
            Command::Mirror { on: true } => self.retry(2),
            _ => {}
        }
        // Refused only while the app is going away.
        let _ = self.commands.send(command);
    }

    /// Has the decoder try a stream again.
    fn retry(&mut self, stream: u8) {
        self.broken[video::slot(stream)] = false;
        if let Some(decoder) = &self.decoder {
            // The decoder's thread lives as long as the app does.
            let _ = decoder.send(VideoUnit {
                stream,
                payload: Vec::new(),
            });
        }
    }

    fn trouble(&mut self, trouble: video::Trouble) {
        match trouble {
            video::Trouble::Unsupported => {
                self.window_only = true;
                self.run_command(Command::VideoUnsupported);
            }
            video::Trouble::Keyframe(stream) => {
                self.run_command(Command::VideoKeyframe { stream });
            }
            video::Trouble::Broken(stream) => {
                self.broken[video::slot(stream)] = true;
                self.model.pictures[video::slot(stream)] = None;
                if stream == CAMERA_STREAM {
                    self.still = None;
                }
            }
        }
        self.redraw();
    }

    /// The camera's picture, if it is live: what one photo or video has one of.
    fn shape(&self) -> Option<Shape> {
        let video = self.model.videos.get(&CAMERA_STREAM)?;
        let live = video.state == Stage::Live
            && self.model.state.phone.is_some()
            && !self.broken[video::slot(CAMERA_STREAM)];
        live.then_some((video.width, video.height, video.turn))
    }

    /// A recording ends when its page is left, the window goes or the picture changes.
    fn settle_recording(&mut self) {
        if self.captures.since().is_none() {
            return;
        }
        let in_front = self.model.page == "camera"
            && self
                .shown
                .as_ref()
                .is_some_and(|s| s.window.is_minimized() != Some(true));
        if !capture::goes_on(in_front, self.shape(), self.began) {
            self.captures.stop();
            self.redraw();
        }
    }

    fn photo(&mut self) {
        match (&self.still, self.shape()) {
            (Some(still), Some((_, _, turn))) => self.captures.photo(Arc::clone(still), turn),
            _ => self.view.fail("error.capture"),
        }
        self.redraw();
    }

    fn record(&mut self) {
        let size = self.still.as_ref().map(|still| still.size);
        if self.captures.since().is_some() {
            self.captures.stop();
        } else if let (Some(size), Some(shape)) = (size, self.shape()) {
            self.began = shape;
            self.captures.record(size, shape.2);
            // A recording begins at a key frame.
            self.run_command(Command::VideoKeyframe {
                stream: CAMERA_STREAM,
            });
        } else {
            self.view.fail("error.capture");
        }
        self.redraw();
    }

    /// Ends what has to be ended before the app does.
    fn finish(&self) {
        self.captures.quit();
        if let Some(webcam) = &self.webcam {
            webcam.quit();
        }
    }

    /// Arrives at a page, telling the engine what that and leaving the last one mean.
    fn go(&mut self, page: &str) {
        for command in pages::arrive(&mut self.model, &mut self.view, page) {
            self.run_command(command);
        }
        self.full_screen(self.view.full);
    }

    fn full_screen(&mut self, on: bool) {
        self.view.full = on;
        if let Some(shown) = &self.shown {
            shown
                .window
                .set_fullscreen(on.then_some(Fullscreen::Borderless(None)));
            shown.window.request_redraw();
        }
    }

    /// The window cannot be shown: no Direct3D device, or a surface is refused. The engine logs it and
    /// the user is told, on a thread of its own so that the tray keeps answering.
    fn no_window(&mut self) {
        self.run_command(Command::Failed {
            what: Fault::Webview,
        });
        let wide = |key: &str| -> Vec<u16> { text(key, "").encode_utf16().chain([0]).collect() };
        let (title, body) = (wide("common.app"), wide("error.failed"));
        thread::spawn(move || {
            let (title, body) = (title.as_ptr(), body.as_ptr());
            // SAFETY: both texts end in a zero and live until the box is closed.
            unsafe { MessageBoxW(std::ptr::null_mut(), body, title, MB_OK | MB_ICONWARNING) };
        });
    }

    fn open(&mut self, event_loop: &ActiveEventLoop, page: Option<&'static str>) {
        if let Some(page) = page {
            self.go(page);
        } else if self.shown.is_none() {
            self.go(self.model.page);
        }
        if let Some(shown) = &self.shown {
            shown.window.set_minimized(false);
            front(&shown.window);
            shown.window.request_redraw();
            return;
        }
        let attributes = Window::default_attributes()
            .with_title("Edgepad")
            .with_inner_size(LogicalSize::new(1080.0, 720.0))
            .with_min_inner_size(LogicalSize::new(760.0, 520.0))
            // Built unfocused: `front` alone decides.
            .with_active(false)
            // The exe's own icon (build.rs).
            .with_window_icon(winit::window::Icon::from_resource(1, None).ok())
            .with_taskbar_icon(winit::window::Icon::from_resource(1, None).ok())
            // AccessKit has to be in place before the window is first seen.
            .with_visible(false);
        let Ok(window) = event_loop.create_window(attributes) else {
            self.no_window();
            return;
        };
        let window = Arc::new(window);
        let context = egui::Context::default();
        context.set_fonts(fonts::fonts(&self.model.language));
        let mut painter = gpu::wait(egui_wgpu::winit::Painter::new(
            context.clone(),
            gpu::configuration(),
            false,
            egui_wgpu::RendererOptions::default(),
        ));
        if gpu::wait(painter.set_window(ViewportId::ROOT, Some(Arc::clone(&window)))).is_err() {
            self.no_window();
            return;
        }
        let mut input = egui_winit::State::new(
            context.clone(),
            ViewportId::ROOT,
            event_loop,
            Some(window.scale_factor() as f32),
            window.theme(),
            painter.max_texture_side(),
        );
        input.init_accesskit(event_loop, &window, self.proxy.clone());
        window.set_visible(true);
        front(&window);
        window.request_redraw();
        self.shown = Some(Shown {
            window,
            context,
            input,
            painter,
            wake: None,
        });
        self.dress();
    }

    /// True: something typed is not saved, and the question about it is up instead of `then`.
    fn held(&mut self, event_loop: &ActiveEventLoop, then: After) -> bool {
        if self.shown.is_none() || !self.view.macros.hold(&self.model.state.macros, then) {
            return false;
        }
        self.open(event_loop, Some("macros"));
        self.view.dialog = Some(Dialog::Unsaved);
        self.redraw();
        true
    }

    /// Drops the window with its surface, its textures and egui.
    fn close(&mut self) {
        self.shown = None;
        self.model.pictures = [None, None];
        self.view = View::default();
        self.still = None;
        // The webcam's stream goes on without the window.
        let webcam = self.webcam.as_ref().is_some_and(WebcamHandle::installed);
        for stream in edgepad_core::closing(self.model.videos.values(), webcam) {
            self.run_command(Command::CloseVideo { stream });
        }
        self.run_command(Command::CloseSecurity);
        self.run_command(Command::ClosePairing);
    }

    /// The title bar's shade and whether the window stays on top.
    fn dress(&mut self) {
        let theme = self.model.state.settings.theme;
        let top = self
            .model
            .state
            .settings
            .is_on(edgepad_core::Switch::KeepOnTop);
        let Some(shown) = &self.shown else {
            return;
        };
        shown.window.set_theme(match theme {
            Theme::System => None,
            Theme::Light => Some(Frame::Light),
            Theme::Dark => Some(Frame::Dark),
        });
        shown.window.set_window_level(if top {
            winit::window::WindowLevel::AlwaysOnTop
        } else {
            winit::window::WindowLevel::Normal
        });
        self.model.dark = match theme {
            Theme::System => shown.window.theme() == Some(Frame::Dark),
            Theme::Light => false,
            Theme::Dark => true,
        };
    }

    fn refresh_tray(&mut self) {
        // The webcam is shown, and can be stopped, even where the engine does not count it.
        let mut state = self.model.state.clone();
        state.camera.live |= self.webcam_running;
        let dots = Dots {
            connected: state.status.connected,
            viewed: state.screen.viewer.is_some() || self.webcam_running,
            update: state.alerts.update.is_some(),
        };
        let dark = taskbar::is_dark();
        let next = (menu(&state), dots, tooltip(&state), dark);
        if self.tray_shows.as_ref() == Some(&next) {
            return;
        }
        let Some(tray) = &self.tray else {
            return;
        };
        let built = Menu::new();
        let applied = entries(&next.0)
            .is_ok_and(|list| list.iter().all(|e| built.append(e.as_ref()).is_ok()))
            && mark(dots, dark)
                .is_some_and(|icon| tray.set_icon(Some(icon)).is_ok());
        if applied {
            tray.set_menu(Some(Box::new(built)));
        }
        // A tooltip that cannot be set is not worth a message.
        let _ = tray.set_tooltip(Some(&next.2));
        // The engine counts a view as announced only while the row that stops it is really there.
        let viewer = state.screen.viewer.filter(|_| applied);
        self.tray_shows = applied.then_some(next);
        if self.marked != viewer {
            self.marked.clone_from(&viewer);
            self.run_command(Command::Marked { viewer });
        }
    }

    fn redraw(&self) {
        if let Some(shown) = &self.shown {
            shown.window.request_redraw();
        }
    }

    /// Puts the newest pictures into the one texture each stream keeps.
    fn take_pictures(&mut self) {
        let Some(shown) = &self.shown else {
            return;
        };
        let taken =
            std::mem::take(&mut *self.newest.lock().unwrap_or_else(PoisonError::into_inner));
        for (at, image) in taken.into_iter().enumerate() {
            let Some(image) = image.filter(|_| !self.broken[at]) else {
                continue;
            };
            let image = Arc::new(image);
            if at == video::slot(CAMERA_STREAM) {
                self.still = Some(Arc::clone(&image));
            }
            match &mut self.model.pictures[at] {
                Some(texture) => texture.set(image, TextureOptions::LINEAR),
                empty => {
                    let name = format!("picture{at}");
                    *empty = Some(
                        shown
                            .context
                            .load_texture(name, image, TextureOptions::LINEAR),
                    );
                }
            }
        }
    }

    fn paint(&mut self) {
        self.take_pictures();
        self.model.state.camera.captures = self.captures.shots();
        self.model.state.camera.recording = self
            .captures
            .since()
            .map(|at| u32::try_from(at.elapsed().as_secs()).unwrap_or(u32::MAX));
        self.view.window_only = self.window_only;
        self.view.screen.in_window = self.window_only;
        self.view.broken = self.broken;
        let Some(shown) = &mut self.shown else {
            return;
        };
        let input = shown.input.take_egui_input(&shown.window);
        let mut acts = Vec::new();
        let start = Instant::now();
        let (model, view) = (&self.model, &mut self.view);
        let mut output = shown.context.run_ui(input, |ui| {
            acts = pages::draw(ui, model, view);
        });
        self.trace.add("frames".into(), 1);
        self.trace
            .add("us run_ui".into(), start.elapsed().as_micros());
        for cause in shown.context.repaint_causes() {
            self.trace.add(format!("cause {cause}"), 1);
        }
        let start = Instant::now();
        shown
            .input
            .handle_platform_output(&shown.window, output.platform_output);
        let primitives = shown
            .context
            .tessellate(output.shapes, output.pixels_per_point);
        self.trace
            .add("us tessellate".into(), start.elapsed().as_micros());
        let start = Instant::now();
        shown.painter.paint_and_update_textures(
            ViewportId::ROOT,
            output.pixels_per_point,
            [0.0, 0.0, 0.0, 1.0],
            &primitives,
            &mut output.textures_delta,
            Vec::new(),
            &shown.window,
        );
        self.trace
            .add("us present".into(), start.elapsed().as_micros());
        let delay = output
            .viewport_output
            .get(&ViewportId::ROOT)
            .map(|v| v.repaint_delay);
        shown.wake = match delay {
            Some(delay) if delay.is_zero() => {
                self.trace.add("ask egui-zero".into(), 1);
                shown.window.request_redraw();
                None
            }
            Some(delay) => Instant::now().checked_add(delay),
            None => None,
        };
        for act in acts {
            match act {
                Act::Send(command) => self.run_command(command),
                Act::Go(page) => self.go(page),
                Act::FullScreen(on) => self.full_screen(on),
                Act::Photo => self.photo(),
                Act::Record => self.record(),
                Act::ShowCapture(id) => self.captures.show(id),
                // Only ever from a click on the Camera page.
                Act::WebcamSetup | Act::WebcamRemove => {
                    if let Some(webcam) = &self.webcam {
                        webcam.setup(act == Act::WebcamRemove);
                    }
                }
            }
        }
    }

    fn engine_said(&mut self, event_loop: &ActiveEventLoop, event: Event) {
        let start = Instant::now();
        if let Event::Update(update) = &event {
            self.trace.one("update", update);
        }
        self.trace.one("event", &event);
        match event {
            Event::Update(update) => {
                self.model.state.apply(update);
                self.language();
                self.dress();
                self.refresh_tray();
            }
            Event::Video(video) => {
                let before = self.model.videos.insert(video.stream, video);
                // A picture is only up while its stream is live.
                if video.state != Stage::Live {
                    self.model.pictures[video::slot(video.stream)] = None;
                    if video.stream == CAMERA_STREAM {
                        self.still = None;
                    }
                } else if before.is_none_or(|b| b.state != Stage::Live) {
                    self.retry(video.stream);
                }
            }
            Event::Keyframe(stream) => self.run_command(Command::VideoKeyframe { stream }),
            Event::Strings { rtl, table } => {
                self.model.rtl = rtl;
                self.sent = table;
                self.translate();
                self.tray_shows = None;
                self.refresh_tray();
            }
            Event::Show(page) => self.open(event_loop, page),
            Event::Closed => {
                self.finish();
                // Gone within two seconds, even if the loop is stuck.
                thread::spawn(|| {
                    thread::sleep(Duration::from_secs(1));
                    std::process::exit(0);
                });
                event_loop.exit();
            }
        }
        self.redraw();
        self.trace
            .add("us engine_said".into(), start.elapsed().as_micros());
    }

    fn language(&mut self) {
        let code = &self.model.state.settings.language;
        // The sample engine sends no table: its setting is the language.
        if self.piped.is_none() && !code.is_empty() && *code != self.model.language {
            self.model.rtl = code == "ar";
            self.translate();
        }
    }

    fn translate(&mut self) {
        let code = self
            .sent
            .get("common.language")
            .cloned()
            .unwrap_or_else(|| self.model.state.settings.language.clone());
        self.model.strings = pages::table(&code, &self.sent);
        self.model.language = code;
        edgepad_core::set_strings(self.model.strings.clone());
        if let Some(shown) = &self.shown {
            shown.context.set_fonts(fonts::fonts(&self.model.language));
        }
    }

    fn chosen(&mut self, event_loop: &ActiveEventLoop, id: &str) {
        let mut state = self.model.state.clone();
        state.camera.live |= self.webcam_running;
        match action(id, &state) {
            Some(Action::Open(page)) => self.open(event_loop, page),
            Some(Action::Run(command)) => self.run_command(command),
            Some(Action::OpenAndRun(page, command)) => {
                self.open(event_loop, Some(page));
                self.run_command(command);
            }
            Some(Action::Quit) if self.held(event_loop, After::Quit) => {}
            // The engine asks its own questions first, and then ends the app.
            Some(Action::Quit) if self.piped.is_some() => self.run_command(Command::Quit),
            Some(Action::Quit) => event_loop.exit(),
            None => {}
        }
    }
}

impl ApplicationHandler<Wake> for App {
    fn resumed(&mut self, event_loop: &ActiveEventLoop) {
        if self.tray.is_none() {
            self.tray = TrayIconBuilder::new()
                .with_tooltip(text("common.app", ""))
                .with_menu_on_left_click(false)
                .build()
                .ok();
            self.refresh_tray();
        }
        if std::mem::take(&mut self.open_at_start) {
            self.open(event_loop, None);
        }
    }

    fn user_event(&mut self, event_loop: &ActiveEventLoop, wake: Wake) {
        match wake {
            Wake::Engine(event) => self.engine_said(event_loop, *event),
            Wake::Tray(TrayIconEvent::Click {
                button: MouseButton::Left,
                button_state: MouseButtonState::Up,
                ..
            }) => self.open(event_loop, None),
            Wake::Tray(_) => {}
            Wake::Menu(event) => self.chosen(event_loop, &event.id.0),
            Wake::Picture => self.redraw(),
            Wake::Captured => self.redraw(),
            Wake::Webcam(state, running) => {
                self.model.webcam = Some(state);
                self.webcam_running = running;
                // The dot, and the row that stops it, come and go with the webcam.
                self.refresh_tray();
                self.redraw();
            }
            Wake::Trouble(trouble) => self.trouble(trouble),
            Wake::Refused(key) => {
                self.view.fail(key);
                self.redraw();
            }
            Wake::Taskbar => {
                self.refresh_tray();
                self.redraw();
            }
            Wake::Access(event) => {
                let Some(shown) = &mut self.shown else {
                    return;
                };
                if event.window_id != shown.window.id() {
                    return;
                }
                match event.window_event {
                    accesskit_winit::WindowEvent::InitialTreeRequested => {
                        shown.context.enable_accesskit();
                    }
                    accesskit_winit::WindowEvent::ActionRequested(request) => {
                        shown.input.on_accesskit_action_request(request);
                    }
                    accesskit_winit::WindowEvent::AccessibilityDeactivated => {
                        shown.context.disable_accesskit();
                    }
                }
                shown.window.request_redraw();
            }
        }
    }

    fn window_event(&mut self, event_loop: &ActiveEventLoop, id: WindowId, event: WindowEvent) {
        let Some(shown) = &mut self.shown else {
            return;
        };
        if id != shown.window.id() {
            return;
        }
        let response = shown.input.on_window_event(&shown.window, &event);
        self.trace.one("window", &event);
        if response.repaint {
            self.trace.one("repaint-for", &event);
        }
        let takes_files = matches!(self.model.page, "home" | "files");
        match event {
            WindowEvent::HoveredFile(_) if takes_files => {
                if let Some(command) = self.view.files.drops.hover() {
                    self.run_command(command);
                }
            }
            WindowEvent::HoveredFileCancelled => {
                if let Some(command) = self.view.files.drops.cancel() {
                    self.run_command(command);
                }
            }
            WindowEvent::DroppedFile(path) if takes_files => {
                let path = path.to_string_lossy().into_owned();
                self.view.files.drops.dropped(path);
            }
            WindowEvent::CloseRequested => {
                if !self.held(event_loop, After::Window) {
                    self.close();
                }
            }
            WindowEvent::RedrawRequested => self.paint(),
            WindowEvent::Resized(size) => {
                if let (Some(width), Some(height)) = (
                    std::num::NonZeroU32::new(size.width),
                    std::num::NonZeroU32::new(size.height),
                ) {
                    shown
                        .painter
                        .on_window_resized(ViewportId::ROOT, width, height);
                }
                shown.window.request_redraw();
            }
            WindowEvent::ThemeChanged(_) => {
                self.dress();
                self.redraw();
            }
            _ if response.repaint => shown.window.request_redraw(),
            _ => {}
        }
    }

    fn about_to_wait(&mut self, event_loop: &ActiveEventLoop) {
        // Every file of one drop has arrived by now.
        for command in self.view.files.drops.take() {
            self.run_command(command);
        }
        self.settle_recording();
        let wake = self.shown.as_ref().and_then(|s| s.wake);
        match wake {
            Some(at) if at <= Instant::now() => {
                self.trace.add("ask wake".into(), 1);
                if let Some(shown) = &mut self.shown {
                    shown.wake = None;
                    shown.window.request_redraw();
                }
                event_loop.set_control_flow(ControlFlow::Wait);
            }
            Some(at) => event_loop.set_control_flow(ControlFlow::WaitUntil(at)),
            None => event_loop.set_control_flow(ControlFlow::Wait),
        }
    }
}

/// The sample engine's updates as the pipe's events.
fn sample(still: bool) -> (Arc<dyn Engine>, Receiver<Event>) {
    let sample = SampleEngine::new(Scenario::Connected);
    // Still, nothing changes by itself, which is how idle cost is measured.
    if !still {
        sample.start_clock();
    }
    let (_, updates) = sample.subscribe();
    let (sender, events) = channel();
    thread::spawn(move || {
        for update in updates {
            if sender.send(Event::Update(update)).is_err() {
                return;
            }
        }
    });
    (Arc::new(sample), events)
}

pub fn run(args: &[String]) -> Result<(), String> {
    let mut piped = None;
    let mut units: Option<Receiver<VideoUnit>> = None;
    let (engine, events): (Arc<dyn Engine>, _) = if args.iter().any(|a| a == "--engine") {
        let (started, events, video) = PipeEngine::start(
            std::io::stdin(),
            std::io::stdout(),
            // The exe's own version, set by CI: the engine refuses another.
            option_env!("EDGEPAD_VERSION").unwrap_or(env!("CARGO_PKG_VERSION")),
        );
        piped = Some(Arc::clone(&started));
        units = Some(video);
        (started, events)
    } else {
        sample(args.iter().any(|a| a == "--still"))
    };
    let event_loop = EventLoop::<Wake>::with_user_event()
        .build()
        .map_err(|e| e.to_string())?;
    let proxy = event_loop.create_proxy();

    let (commands, queued) = channel::<Command>();
    let dispatcher = Arc::clone(&engine);
    let to_loop = proxy.clone();
    thread::spawn(move || {
        for command in queued {
            // Lets the engine's dialogs come to the front: only the process the user just clicked in
            // may say so.
            // SAFETY: takes a number and touches no memory; u32::MAX is "any process".
            unsafe { AllowSetForegroundWindow(u32::MAX) };
            if let Err(error) = dispatcher.dispatch(command) {
                // Refused only while the app is going away.
                let _ = to_loop.send_event(Wake::Refused(error.key()));
            }
        }
    });
    let to_loop = proxy.clone();
    thread::spawn(move || {
        for event in events {
            if to_loop.send_event(Wake::Engine(Box::new(event))).is_err() {
                return;
            }
        }
    });
    let to_loop = Mutex::new(proxy.clone());
    let captures = Captures::start(move |wrong| {
        let to_loop = to_loop.lock().unwrap_or_else(PoisonError::into_inner);
        let _ = to_loop.send_event(wrong.map_or(Wake::Captured, Wake::Refused));
    });
    let webcam = piped.as_ref().and_then(|pipe| {
        let to_loop = Mutex::new(proxy.clone());
        webcam::start(pipe, commands.clone(), move |state, running| {
            let to_loop = to_loop.lock().unwrap_or_else(PoisonError::into_inner);
            let _ = to_loop.send_event(Wake::Webcam(state, running));
        })
    });
    let newest = video::Newest::default();
    let mut decoder = None;
    if let (Some(units), Some(pipe)) = (units, piped.clone()) {
        // A recording takes the camera's units as they came, on their way to the decoder.
        let (sender, passed) = channel();
        decoder = Some(sender.clone());
        let recorder = captures.clone();
        thread::spawn(move || {
            for unit in units {
                if unit.stream == CAMERA_STREAM {
                    recorder.unit(&unit.payload);
                }
                if sender.send(unit).is_err() {
                    return;
                }
            }
        });
        let to_loop = Mutex::new(proxy.clone());
        let troubled = Mutex::new(proxy.clone());
        video::decode(
            passed,
            Arc::clone(&newest),
            move |stream| pipe.video_taken(stream),
            move || {
                let to_loop = to_loop.lock().unwrap_or_else(PoisonError::into_inner);
                let _ = to_loop.send_event(Wake::Picture);
            },
            move |trouble| {
                let troubled = troubled.lock().unwrap_or_else(PoisonError::into_inner);
                let _ = troubled.send_event(Wake::Trouble(trouble));
            },
        );
    }
    let to_loop = proxy.clone();
    TrayIconEvent::set_event_handler(Some(move |event| {
        let _ = to_loop.send_event(Wake::Tray(event));
    }));
    let to_loop = proxy.clone();
    MenuEvent::set_event_handler(Some(Arc::new(move |event| {
        let _ = to_loop.send_event(Wake::Menu(event));
    })));
    let to_loop = proxy.clone();
    thread::spawn(move || {
        taskbar::watch(|| {
            let _ = to_loop.send_event(Wake::Taskbar);
        });
    });

    let state = engine.subscribe().0;
    let page = args
        .iter()
        .position(|a| a == "--page")
        .and_then(|at| args.get(at + 1))
        .and_then(|name| PAGES.iter().find(|p| p.0 == name))
        .map_or("home", |p| p.0);
    let mut app = App {
        // The engine starts the app hidden and says when to show; alone, the app shows itself.
        open_at_start: piped.is_none() && !args.iter().any(|a| a == "--tray"),
        proxy,
        piped,
        commands,
        newest,
        model: Model {
            strings: pages::table("en", &BTreeMap::new()),
            language: "en".into(),
            rtl: false,
            page,
            dark: false,
            pictures: [None, None],
            videos: HashMap::new(),
            webcam: None,
            state,
        },
        view: View::default(),
        sent: BTreeMap::new(),
        tray: None,
        tray_shows: None,
        marked: None,
        captures,
        still: None,
        began: (0, 0, 0),
        window_only: false,
        broken: [false; 2],
        decoder,
        webcam,
        webcam_running: false,
        trace: Trace::default(),
        shown: None,
    };
    app.language();
    let ran = event_loop.run_app(&mut app).map_err(|e| e.to_string());
    app.finish();
    ran
}
