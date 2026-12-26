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
            key: Switch::KeepOnTop,
            on: true,
        },
        Command::OpenSecurity,
        Command::OpenPairing,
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
    assert_eq!(mirror.screen.status, MediaStatus::Starting);
    assert_eq!(mirror.files.transfers[0].name, "b.txt");
    assert!(!mirror.pairing.qr.is_empty());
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
    assert_eq!(
        engine.dispatch(Command::ForgetAll),
        Err(EngineError::NotHeld)
    );
    engine.dispatch(Command::OpenSecurity).unwrap();
    assert_eq!(
        engine.dispatch(Command::SaveSecurity { level: 2 }),
        Err(EngineError::NeedsPin)
    );
    for error in EngineError::all() {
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
        assert_eq!(state.settings.scenario, Some(scenario));
    }
}
