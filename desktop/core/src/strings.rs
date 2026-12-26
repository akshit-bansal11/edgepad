use std::collections::BTreeMap;
use std::sync::{OnceLock, PoisonError, RwLock};

/// The same file the pages read; what is said when the engine has sent nothing for a key.
const EN: &str = include_str!("../../gui/strings/en.json");

fn sent() -> &'static RwLock<BTreeMap<String, String>> {
    static SENT: OnceLock<RwLock<BTreeMap<String, String>>> = OnceLock::new();
    SENT.get_or_init(RwLock::default)
}

/// Takes the engine's words, in the user's language, in place of any it sent before.
pub fn set_strings(table: BTreeMap<String, String>) {
    *sent().write().unwrap_or_else(PoisonError::into_inner) = table;
}

/// The text for `key` with `{name}` filled in, or the key itself when there is none.
pub fn text(key: &str, name: &str) -> String {
    static TABLE: OnceLock<BTreeMap<String, String>> = OnceLock::new();
    let table = TABLE.get_or_init(|| serde_json::from_str(EN).unwrap_or_default());
    let sent = sent().read().unwrap_or_else(PoisonError::into_inner);
    sent.get(key)
        .or_else(|| table.get(key))
        .map_or_else(|| key.to_string(), |s| s.replace("{name}", name))
}
