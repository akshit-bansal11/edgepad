//! The pages Macros, Integrations and For developers against the sample engine.

use edgepad_core::*;

fn state(engine: &SampleEngine) -> Snapshot {
    engine.subscribe().0
}

fn save(engine: &SampleEngine, items: Vec<Macro>) -> Result<(), EngineError> {
    let macros = state(engine).macros;
    engine.dispatch(Command::SaveMacros {
        revision: macros.revision,
        items,
        folders: macros.folders,
    })
}

fn item(name: &str, target: &str) -> Macro {
    Macro {
        name: name.into(),
        target: target.into(),
        ..Macro::default()
    }
}

#[test]
fn a_save_from_an_old_list_is_a_conflict_and_changes_nothing() {
    let engine = SampleEngine::new(Scenario::Connected);
    let before = state(&engine).macros;
    save(&engine, before.items.clone()).unwrap();

    let stale = engine.dispatch(Command::SaveMacros {
        revision: before.revision,
        items: Vec::new(),
        folders: Vec::new(),
    });

    assert_eq!(stale, Err(EngineError::Conflict));
    assert_eq!(state(&engine).macros.items, before.items);
}

#[test]
fn every_limit_is_checked_and_a_macro_needs_a_target() {
    let engine = SampleEngine::new(Scenario::Empty);
    let text = |length| Macro {
        kind: MacroKind::Text,
        ..item("a", &"x".repeat(length))
    };

    assert_eq!(
        save(&engine, vec![item("a", "")]),
        Err(EngineError::Invalid)
    );
    // Eight two-byte characters fit, nine do not.
    assert_eq!(save(&engine, vec![item(&"é".repeat(8), "a")]), Ok(()));
    assert_eq!(
        save(&engine, vec![item(&"é".repeat(9), "a")]),
        Err(EngineError::Invalid)
    );
    assert_eq!(save(&engine, vec![item("a", &"x".repeat(4096))]), Ok(()));
    assert_eq!(
        save(&engine, vec![item("a", &"x".repeat(4097))]),
        Err(EngineError::Invalid)
    );
    assert_eq!(save(&engine, vec![text(1000)]), Ok(()));
    assert_eq!(save(&engine, vec![text(1001)]), Err(EngineError::Invalid));
    assert_eq!(save(&engine, vec![item("a", "a"); 1000]), Ok(()));
    assert_eq!(
        save(&engine, vec![item("a", "a"); 1001]),
        Err(EngineError::Invalid)
    );
}

#[test]
fn folders_are_twelve_at_most_and_named_once() {
    let engine = SampleEngine::new(Scenario::Empty);
    let save_folders = |names: Vec<String>| {
        engine.dispatch(Command::SaveMacros {
            revision: state(&engine).macros.revision,
            items: Vec::new(),
            folders: names
                .into_iter()
                .map(|name| MacroFolder {
                    name,
                    ..MacroFolder::default()
                })
                .collect(),
        })
    };
    let numbered = |n: usize| (0..n).map(|i| i.to_string()).collect();

    assert_eq!(save_folders(numbered(12)), Ok(()));
    assert_eq!(save_folders(numbered(13)), Err(EngineError::Invalid));
    assert_eq!(
        save_folders(vec!["Work".into(), "work".into()]),
        Err(EngineError::Invalid)
    );
    assert_eq!(save_folders(vec!["a/b".into()]), Err(EngineError::Invalid));
}

#[test]
fn an_agent_is_connected_only_with_developer_mode_on() {
    let engine = SampleEngine::new(Scenario::Connected);
    let connect = || {
        engine.dispatch(Command::ConnectAgent {
            id: "claude".into(),
        })
    };
    assert_eq!(connect(), Err(EngineError::Unsupported));

    engine
        .dispatch(Command::SetSwitch {
            key: Switch::Developer,
            on: true,
        })
        .unwrap();
    connect().unwrap();

    let agents = state(&engine).integrations.agents;
    assert_eq!(agents.len(), 4);
    assert!(agents.iter().any(|a| a.id == "claude" && a.connected));
}
