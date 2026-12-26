//! What the Macros page decides without drawing.
#![cfg(windows)]

use edgepad_core::{Command, Macro, MacroFolder, MacroList};
use edgepad_gui::pages::macros::{cut, filtered, moved, After, Folders, State};

fn item(name: &str, folder: Option<&str>) -> Macro {
    Macro {
        name: name.into(),
        target: format!("{name}.exe"),
        folder: folder.map(Into::into),
        ..Macro::default()
    }
}

fn list() -> MacroList {
    MacroList {
        revision: 1,
        max: 1000,
        folders: vec![MacroFolder {
            name: "Work".into(),
            ..MacroFolder::default()
        }],
        items: vec![item("Notes", Some("Work")), item("Lock", None)],
        ..MacroList::default()
    }
}

#[test]
fn a_name_is_cut_to_sixteen_bytes_between_characters() {
    assert_eq!(cut("short"), "short");
    assert_eq!(cut("abcdefghijklmnopq"), "abcdefghijklmnop");
    assert_eq!(cut("abcdefghijklmnoé"), "abcdefghijklmno");
}

#[test]
fn an_item_moves_to_the_place_of_another() {
    let items = list().items;
    let after = moved(&items, 1, 0).unwrap_or_default();
    assert_eq!(after.first().map(|m| m.name.as_str()), Some("Lock"));
    assert_eq!(moved(&items, 0, 0), None);
    assert_eq!(moved(&items, 0, 2), None);
}

#[test]
fn the_list_narrows_by_folder_and_search() {
    let items = list().items;
    assert_eq!(filtered(&items, "", "", "New"), [0, 1]);
    assert_eq!(filtered(&items, "Work", "", "New"), [0]);
    assert_eq!(filtered(&items, "", "LOC", "New"), [1]);
}

#[test]
fn only_a_changed_draft_holds_the_window() {
    let list = list();
    let mut state = State::default();
    let _ = state.show(&list, Some(0));
    assert!(!state.hold(&list, After::Window));
    if let Some(draft) = &mut state.draft {
        draft.item.name.push('!');
    }
    assert!(state.hold(&list, After::Quit));
}

#[test]
fn folders_have_a_limit_and_names_of_their_own() {
    let mut folders = Folders::of(&list().folders);
    assert!(!folders.is_dirty(&list().folders));
    for _ in 0..20 {
        folders.add("Folder");
    }
    assert_eq!(folders.rows.len(), 12);
    assert_eq!(
        folders.rows.get(2).map(|f| f.name.as_str()),
        Some("Folder 2")
    );
    assert!(folders.is_dirty(&list().folders));
}

#[test]
fn a_draft_survives_an_update_and_closes_when_its_save_is_back() {
    let mut list = list();
    let mut state = State::default();
    let mut dialog = None;
    let _ = state.show(&list, Some(1));
    if let Some(draft) = &mut state.draft {
        draft.item.name = "Away".into();
    }
    // The phone added one in front of it.
    list.items.insert(0, item("Mail", None));
    list.revision += 1;
    assert!(state.heard(&list, &mut dialog).is_empty());
    let place = state.draft.as_ref().and_then(|d| d.place(&list.items));
    assert_eq!(place, Some(2));
    let told = state.save(&list, &mut dialog, (true, false), After::Stay);
    let Some(Command::SaveMacros { items, .. }) = told.first() else {
        panic!("nothing was saved");
    };
    assert_eq!(items.get(2).map(|m| m.name.as_str()), Some("Away"));
    assert!(state.draft.is_some());
    list.items = items.clone();
    list.revision += 1;
    let _ = state.heard(&list, &mut dialog);
    assert!(state.draft.is_none());
}
