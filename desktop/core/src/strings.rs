use std::collections::BTreeMap;
use std::sync::OnceLock;

/// The same file the pages read.
const EN: &str = include_str!("../../ui/strings/en.json");

/// The text for `key` with `{name}` filled in, or the key itself when there is none.
pub fn text(key: &str, name: &str) -> String {
    static TABLE: OnceLock<BTreeMap<String, String>> = OnceLock::new();
    let table = TABLE.get_or_init(|| serde_json::from_str(EN).unwrap_or_default());
    table
        .get(key)
        .map_or_else(|| key.to_string(), |s| s.replace("{name}", name))
}
