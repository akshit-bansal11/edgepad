use edgepad_core::*;

fn engine(scenario: Scenario) -> SampleEngine {
    SampleEngine::new(scenario)
}

#[test]
fn updates_rebuild_the_engines_state() {
    let engine = engine(Scenario::Connected);
    let (mut mirror, updates) = engine.subscribe();
    let commands = [
        Command::Mirror { on: true },
        Command::Record { on: true },
        Command::SendFiles {
            paths: vec!["C:\\a\\b.txt".into()],
        },
        Command::SetSwitch {
            key: Switch::Webcam,
            on: true,
        },
        Command::RemoveDevice { id: 2 },
    ];
    for command in commands {
        engine.dispatch(command).unwrap();
    }
    engine.tick();
    for update in updates.try_iter() {
        mirror.apply(update);
    }
    assert_eq!(mirror, engine.subscribe().0);
    assert_eq!(mirror.camera.recording, Some(1));
    assert_eq!(mirror.files.transfers.last().unwrap().name, "b.txt");
}

#[test]
fn a_finished_transfer_moves_to_history() {
    let engine = engine(Scenario::Connected);
    for _ in 0..200 {
        engine.tick();
    }
    let files = engine.subscribe().0.files;
    assert!(files.transfers.is_empty());
    assert_eq!(files.history[0].name, "Holiday clips.zip");
}

#[test]
fn commands_are_refused_with_a_reason() {
    let engine = engine(Scenario::Disconnected);
    assert_eq!(
        engine.dispatch(Command::Mirror { on: true }),
        Err(EngineError::NoPhone)
    );
    let rename = Command::RenameDevice {
        id: 1,
        name: "  ".into(),
    };
    assert_eq!(engine.dispatch(rename), Err(EngineError::EmptyName));
    for error in [
        EngineError::NoPhone,
        EngineError::EmptyName,
        EngineError::NotFound,
    ] {
        assert_ne!(text(error.key(), ""), error.key());
    }
}

#[test]
fn every_scenario_is_reachable() {
    for scenario in [
        Scenario::Connected,
        Scenario::Viewed,
        Scenario::Attention,
        Scenario::Empty,
        Scenario::Disconnected,
        Scenario::Loading,
        Scenario::Error,
    ] {
        let state = engine(scenario).subscribe().0;
        assert_eq!(state.settings.scenario, scenario);
    }
}

#[test]
fn the_pages_commands_are_understood() {
    let json = r#"{"type":"pauseTransfer","id":10,"paused":true}"#;
    let command: Command = serde_json::from_str(json).unwrap();
    assert_eq!(
        command,
        Command::PauseTransfer {
            id: 10,
            paused: true
        }
    );
}
