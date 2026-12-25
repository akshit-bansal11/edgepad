//! The sample engine's side of the pages Macros, Integrations and For developers, with the engine's
//! limits and refusals.

use crate::*;

const MAX_NAME_BYTES: usize = 16;
const MAX_FOLDERS: usize = 12;
const MAX_TARGET: usize = 4096;
const MAX_TEXT: usize = 1000;

pub(crate) fn run(state: &mut Snapshot, command: Command) -> Result<(), EngineError> {
    match command {
        Command::SaveMacros {
            revision,
            items,
            folders,
        } => {
            let macros = &mut state.macros;
            if revision != macros.revision {
                return Err(EngineError::Conflict);
            }
            if !valid(&items, &folders, macros.max) {
                return Err(EngineError::Invalid);
            }
            macros.items = items;
            macros.folders = folders;
            macros.revision += 1;
        }
        Command::PickMacroTarget => pick(state, Pick::Target, "C:\\Sample\\Notes.exe"),
        Command::PickMacroIcon => pick(state, Pick::Icon, "C:\\Sample\\Notes.ico"),
        Command::RecordShortcut { .. } => pick(state, Pick::Shortcut, "Ctrl+Shift+S"),
        Command::PreviewMacro { target, icon } => {
            state.macros.preview = Some(Preview {
                target,
                icon,
                png: None,
            });
        }
        Command::SetStats { on } => state.integrations.stats = on,
        Command::ConnectAgent { id } => connect(state, &id, true)?,
        Command::DisconnectAgent { id } => connect(state, &id, false)?,
        Command::RefreshAgents => {}
        Command::CopyAgentCommands { id } => {
            let manual = |a: &Agent| {
                a.id == id && a.state == AgentState::ManualSteps && !a.commands.is_empty()
            };
            if !state.integrations.agents.iter().any(manual) {
                return Err(EngineError::NotFound);
            }
        }
        _ => return Err(EngineError::Unsupported),
    }
    Ok(())
}

fn pick(state: &mut Snapshot, what: Pick, value: &str) {
    let seq = state.macros.picked.as_ref().map_or(0, |p| p.seq) + 1;
    state.macros.picked = Some(Picked {
        seq,
        what,
        value: value.to_string(),
    });
}

fn valid(items: &[Macro], folders: &[MacroFolder], max: u32) -> bool {
    let fits = |name: &str| name.len() <= MAX_NAME_BYTES;
    let mut names: Vec<String> = Vec::new();
    for folder in folders {
        let name = folder.name.trim().to_lowercase();
        if name.is_empty()
            || !fits(&folder.name)
            || folder.name.contains('/')
            || names.contains(&name)
        {
            return false;
        }
        names.push(name);
    }
    folders.len() <= MAX_FOLDERS
        && items.len() <= max as usize
        && items.iter().all(|m| {
            let limit = match m.kind {
                MacroKind::Text => MAX_TEXT,
                _ => MAX_TARGET,
            };
            fits(&m.name)
                && !m.target.is_empty()
                && m.target.encode_utf16().count() <= limit
                && m.folder
                    .as_ref()
                    .is_none_or(|f| names.contains(&f.to_lowercase()))
        })
}

fn connect(state: &mut Snapshot, id: &str, on: bool) -> Result<(), EngineError> {
    if !state.settings.is_on(Switch::Developer) {
        return Err(EngineError::Unsupported);
    }
    let agent = state.integrations.agents.iter_mut().find(|a| a.id == id);
    let agent = agent.ok_or(EngineError::NotFound)?;
    agent.connected = on;
    agent.state = match on {
        true => AgentState::Connected,
        false => AgentState::NotConnected,
    };
    agent.commands.clear();
    agent.restart = on;
    Ok(())
}
