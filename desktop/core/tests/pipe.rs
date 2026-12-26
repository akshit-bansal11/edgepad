//! PipeEngine against an engine made of two in-memory pipes.

use std::io::{self, Read, Write};
use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::Arc;
use std::thread;
use std::time::Duration;

use edgepad_core::protocol::{read_frame, Frame, Message, TO_APP_CAP};
use edgepad_core::*;

const WAIT: Duration = Duration::from_secs(5);

struct PipeIn(Receiver<Vec<u8>>, Vec<u8>);

impl Read for PipeIn {
    fn read(&mut self, out: &mut [u8]) -> io::Result<usize> {
        while self.1.is_empty() {
            match self.0.recv() {
                Ok(more) => self.1 = more,
                Err(_) => return Ok(0),
            }
        }
        let n = out.len().min(self.1.len());
        out[..n].copy_from_slice(&self.1[..n]);
        self.1.drain(..n);
        Ok(n)
    }
}

struct PipeOut(Sender<Vec<u8>>);

impl Write for PipeOut {
    fn write(&mut self, data: &[u8]) -> io::Result<usize> {
        self.0
            .send(data.to_vec())
            .map_err(|_| io::ErrorKind::BrokenPipe)?;
        Ok(data.len())
    }

    fn flush(&mut self) -> io::Result<()> {
        Ok(())
    }
}

struct Rig {
    engine: Arc<PipeEngine>,
    events: Receiver<Event>,
    pictures: Receiver<VideoUnit>,
    to_app: Sender<Vec<u8>>,
    from_app: PipeIn,
}

fn rig() -> Rig {
    let (to_app, app_in) = channel();
    let (app_out, from_app) = channel();
    let (engine, events, pictures) =
        PipeEngine::start_with(PipeIn(app_in, Vec::new()), PipeOut(app_out), "6.0.0", WAIT);
    Rig {
        engine,
        events,
        pictures,
        to_app,
        from_app: PipeIn(from_app, Vec::new()),
    }
}

fn fixture(name: &str) -> String {
    let path = format!("{}/../protocol/{name}.json", env!("CARGO_MANIFEST_DIR"));
    std::fs::read_to_string(path).unwrap()
}

impl Rig {
    fn say(&self, json: &str) {
        let mut frame = vec![1];
        frame.extend_from_slice(&(json.len() as u32).to_le_bytes());
        frame.extend_from_slice(json.as_bytes());
        self.to_app.send(frame).unwrap();
    }

    fn heard(&mut self) -> Message {
        match read_frame(&mut self.from_app, TO_APP_CAP).unwrap() {
            Frame::Json(json) => serde_json::from_slice(&json).unwrap(),
            Frame::Video { .. } => panic!("the app sends no video"),
        }
    }

    fn wait(&self, wanted: impl Fn(&Event) -> bool) -> Event {
        loop {
            let event = self.events.recv_timeout(WAIT).expect("no such event");
            if wanted(&event) {
                return event;
            }
        }
    }

    fn closed(&self) {
        self.wait(|e| *e == Event::Closed);
    }

    fn greet(&mut self) {
        self.say(&fixture("hello-engine"));
        let hello = self.heard();
        assert_eq!(
            serde_json::to_value(&hello).unwrap(),
            serde_json::from_str::<serde_json::Value>(&fixture("hello-app")).unwrap()
        );
        self.say(&fixture("state"));
        self.wait(|e| matches!(e, Event::Update(Update::Settings(_))));
    }

    /// Dispatches on another thread and answers it as the engine would.
    fn ask(&mut self, ok: bool, error: &str) -> Result<(), EngineError> {
        let engine = Arc::clone(&self.engine);
        let asked = thread::spawn(move || engine.dispatch(Command::StopViewing));
        let Message::Command { id, command } = self.heard() else {
            panic!("not a command");
        };
        assert_eq!(command, Command::StopViewing);
        self.say(&format!(
            r#"{{"m":"answer","id":{id},"ok":{ok},"error":{error}}}"#
        ));
        asked.join().unwrap()
    }
}

#[test]
fn hello_state_update_and_answers() {
    let mut rig = rig();
    assert_eq!(rig.engine.subscribe().0.health.status, Status::Loading);
    assert_eq!(
        rig.engine.dispatch(Command::StopViewing),
        Err(EngineError::Failed)
    );
    rig.greet();
    let (state, updates) = rig.engine.subscribe();
    assert_eq!(state.status.text, "Connected to Pixel 8");
    rig.say(&fixture("update"));
    assert!(matches!(updates.recv_timeout(WAIT), Ok(Update::Screen(_))));
    assert_eq!(rig.ask(true, "null"), Ok(()));
    assert_eq!(rig.ask(false, r#""busy""#), Err(EngineError::Busy));
    assert_eq!(rig.ask(false, r#""new word""#), Err(EngineError::Failed));
    assert_eq!(rig.ask(false, "null"), Err(EngineError::Failed));
}

#[test]
fn an_unanswered_command_times_out_and_a_late_answer_is_ignored() {
    let mut rig = rig();
    rig.greet();
    let short = Duration::from_millis(50);
    let refused = rig.engine.dispatch_within(Command::Refresh, short);
    assert_eq!(refused, Err(EngineError::Failed));
    let Message::Command { id, .. } = rig.heard() else {
        panic!("not a command");
    };
    rig.say(&format!(r#"{{"m":"answer","id":{id},"ok":true}}"#));
    assert_eq!(rig.ask(true, "null"), Ok(()));
}

#[test]
fn drag_over_stays_in_the_app() {
    let mut rig = rig();
    rig.greet();
    let drag = Command::DragOver { over: true };
    assert_eq!(rig.engine.dispatch(drag), Ok(()));
    assert!(rig.engine.subscribe().0.files.dragging);
    assert_eq!(rig.ask(true, "null"), Ok(()));
}

#[test]
fn only_known_pages_are_shown() {
    let mut rig = rig();
    rig.greet();
    rig.say(&fixture("show"));
    let shown = rig.wait(|e| matches!(e, Event::Show(_)));
    assert_eq!(shown, Event::Show(Some("camera")));
    rig.say(r#"{"m":"show","page":"x';alert(1)//"}"#);
    let shown = rig.wait(|e| matches!(e, Event::Show(_)));
    assert_eq!(shown, Event::Show(None));
}

#[test]
fn end_of_input_quit_and_what_may_not_be_sent_close_the_app() {
    for name in ["quit", "hello-engine", "command-quit"] {
        let mut rig = rig();
        rig.greet();
        rig.say(&fixture(name));
        rig.closed();
    }
    let mut eof = rig();
    eof.greet();
    let Rig { to_app, events, .. } = eof;
    drop(to_app);
    while events.recv_timeout(WAIT).unwrap() != Event::Closed {}

    for first in [
        fixture("state"),
        "not json".into(),
        r#"{"m":"hello","protocol":2,"version":"6.0.0"}"#.into(),
        r#"{"m":"hello","protocol":1,"version":"6.0.1"}"#.into(),
    ] {
        let rig = rig();
        rig.say(&first);
        rig.closed();
    }

    let garbage = rig();
    garbage.to_app.send(vec![0xFF; 64]).unwrap();
    garbage.closed();
}

#[test]
fn a_silent_engine_is_given_up_on() {
    let (_to_app, app_in) = channel();
    let (app_out, _from_app) = channel();
    let short = Duration::from_millis(50);
    let (_, events, _) =
        PipeEngine::start_with(PipeIn(app_in, Vec::new()), PipeOut(app_out), "6.0.0", short);
    assert_eq!(events.recv_timeout(WAIT), Ok(Event::Closed));
}

#[test]
fn the_engines_words_replace_the_english_ones() {
    let table = [("tray.stopViewing".into(), "Stop {name} viewing".into())];
    set_strings(table.into_iter().collect());
    assert_eq!(text("tray.stopViewing", "Pixel"), "Stop Pixel viewing");
    assert_eq!(text("tray.quit", ""), "Quit Edgepad");
}

#[test]
fn pictures_go_their_own_way_and_wait_two_at_most() {
    let mut rig = rig();
    rig.greet();
    for flags in [1, 0, 0] {
        let mut frame = vec![2, 11, 0, 0, 0, 2, flags];
        frame.extend_from_slice(&[0; 8]);
        frame.push(9);
        rig.to_app.send(frame).unwrap();
    }
    for _ in 0..2 {
        let unit = rig.pictures.recv_timeout(WAIT).unwrap();
        assert_eq!(
            (unit.stream, unit.payload.len(), unit.payload[10]),
            (2, 11, 9)
        );
    }
    rig.wait(|e| *e == Event::Keyframe(2));
    assert!(rig.pictures.try_recv().is_err());

    rig.say(&fixture("video"));
    rig.wait(|e| matches!(e, Event::Video(v) if v.state == Stage::Live));
    rig.say(r#"{"m":"video","stream":4,"state":"live","width":1,"height":1,"turn":0}"#);
    rig.closed();
}
