//! Every word on screen goes through here.
//!
//! egui shapes with harfrust, which joins Arabic and turns a right-to-left run around by itself, but
//! egui has no bidirectional text (emilk/egui#8577). So each line is cut into its bidi runs, the runs are
//! put in the order they are seen, and each is handed over as written, as a section of its own.

use std::path::PathBuf;
use std::sync::Arc;

use egui::text::{LayoutJob, TextFormat};
use egui::{Color32, FontData, FontDefinitions, FontFamily, FontId, Galley, Painter};
use unicode_bidi::{BidiInfo, Level};

#[derive(Clone, Copy, PartialEq)]
pub enum Weight {
    Regular,
    Bold,
    Black,
}

/// The script that decides a run's first font. A space must come from the same font as the words
/// around it, or a right-to-left run falls apart into words laid out left to right.
#[derive(Clone, Copy)]
enum Script {
    Latin,
    Arabic,
    Devanagari,
}

fn script(run: &str) -> Script {
    for c in run.chars() {
        match c {
            '\u{0590}'..='\u{08FF}' | '\u{FB1D}'..='\u{FDFF}' | '\u{FE70}'..='\u{FEFF}' => {
                return Script::Arabic;
            }
            '\u{0900}'..='\u{097F}' => return Script::Devanagari,
            _ => {}
        }
    }
    Script::Latin
}

fn family(script: Script, weight: Weight) -> FontFamily {
    let script = match script {
        Script::Latin => "latin",
        Script::Arabic => "arabic",
        Script::Devanagari => "devanagari",
    };
    let weight = match weight {
        Weight::Regular => 400,
        Weight::Bold => 700,
        Weight::Black => 900,
    };
    FontFamily::Name(format!("{script}{weight}").into())
}

/// The first of the files that Windows has, by name in its font folder.
fn system(names: &[&str]) -> Option<FontData> {
    let folder = PathBuf::from(std::env::var_os("SystemRoot")?).join("Fonts");
    names
        .iter()
        .find_map(|name| std::fs::read(folder.join(name)).ok())
        .map(FontData::from_owned)
}

/// Lato as shipped; the system's own for what Lato has no letters for. `language` decides whose
/// shapes the shared Chinese, Japanese and Korean characters take.
pub fn fonts(language: &str) -> FontDefinitions {
    let mut fonts = FontDefinitions::default();
    let lato: [(&str, &[u8]); 3] = [
        ("lato400", include_bytes!("../../ui/fonts/Lato-Regular.ttf")),
        ("lato700", include_bytes!("../../ui/fonts/Lato-Bold.ttf")),
        ("lato900", include_bytes!("../../ui/fonts/Lato-Black.ttf")),
    ];
    for (name, bytes) in lato {
        fonts
            .font_data
            .insert(name.into(), Arc::new(FontData::from_static(bytes)));
    }
    let mut cjk = vec![
        ("chinese", ["msyh.ttc", "simsun.ttc"]),
        ("japanese", ["YuGothM.ttc", "msgothic.ttc"]),
        ("korean", ["malgun.ttf", "gulim.ttc"]),
    ];
    match language {
        "ja" => cjk.swap(0, 1),
        "ko" => cjk.swap(0, 2),
        _ => {}
    }
    let mut others = Vec::new();
    let wanted = [
        ("arabic", ["segoeui.ttf", "tahoma.ttf"]),
        ("devanagari", ["Nirmala.ttc", "Nirmala.ttf"]),
    ];
    for (name, files) in wanted.into_iter().chain(cjk) {
        if let Some(data) = system(&files) {
            fonts.font_data.insert(name.into(), Arc::new(data));
            others.push(name.to_string());
        }
    }
    let scripts = [
        (Script::Latin, ""),
        (Script::Arabic, "arabic"),
        (Script::Devanagari, "devanagari"),
    ];
    for (kind, own) in scripts {
        for (weight, number) in [
            (Weight::Regular, 400),
            (Weight::Bold, 700),
            (Weight::Black, 900),
        ] {
            let mut list = vec![format!("lato{number}")];
            list.extend(others.iter().cloned());
            if others.iter().any(|n| n == own) {
                list.insert(0, own.to_string());
            }
            fonts.families.insert(family(kind, weight), list);
        }
    }
    fonts
}

#[derive(Clone, Copy)]
pub struct Style {
    pub size: f32,
    pub weight: Weight,
    pub colour: Color32,
}

/// One line, ready to paint.
pub fn line(painter: &Painter, text: &str, style: Style, rtl: bool) -> Arc<Galley> {
    let mut job = LayoutJob::default();
    for piece in pieces(text, rtl) {
        let format = TextFormat {
            font_id: FontId::new(style.size, family(script(&piece), style.weight)),
            color: style.colour,
            ..TextFormat::default()
        };
        // Any leading space at all keeps the piece a section of its own: egui merges sections that look
        // alike, and would shape them as one again.
        job.append(&piece, f32::MIN_POSITIVE, format);
    }
    painter.layout_job(job)
}

/// Marks that steer the order and are never seen. The order is taken from them first; left in the text
/// they can come from another font and cut a run in two.
fn is_control(c: char) -> bool {
    matches!(c, '\u{061C}' | '\u{200E}' | '\u{200F}' | '\u{202A}'..='\u{202E}' | '\u{2066}'..='\u{2069}')
}

/// The line in the pieces to shape one by one, left to right as seen.
///
/// A right-to-left run is handed over word by word, last word first: egui lays the parts of a run it has
/// to cut (another font, a neutral mark) left to right. Arabic digits are handed over one by one, since
/// the shaper would take them for Arabic writing and turn the number around.
pub fn pieces(text: &str, rtl: bool) -> Vec<String> {
    let bidi = BidiInfo::new(text, rtl.then(Level::rtl));
    let mut pieces = Vec::new();
    for paragraph in &bidi.paragraphs {
        let (levels, runs) = bidi.visual_runs(paragraph, paragraph.range.clone());
        for run in runs {
            let level = levels[run.start];
            let seen: String = text[run].chars().filter(|c| !is_control(*c)).collect();
            if level.is_rtl() {
                pieces.extend(words(&seen).into_iter().rev());
            } else {
                pieces.push(seen);
            }
        }
    }
    pieces.retain(|p| !p.is_empty());
    pieces.into_iter().flat_map(number_apart).collect()
}

/// A number in Arabic digits, one digit at a time, whatever run it came in.
fn number_apart(piece: String) -> Vec<String> {
    let digits = piece.chars().any(is_arabic_digit);
    let letters = piece
        .chars()
        .any(|c| c.is_alphabetic() && !is_arabic_digit(c));
    if digits && !letters {
        return piece.chars().map(String::from).collect();
    }
    vec![piece]
}

fn is_arabic_digit(c: char) -> bool {
    matches!(c, '\u{0660}'..='\u{0669}' | '\u{06F0}'..='\u{06F9}')
}

/// The words, and between them each space or dot on its own.
fn words(run: &str) -> Vec<String> {
    let mut words = vec![String::new()];
    for c in run.chars() {
        if c.is_whitespace() || c == '\u{B7}' {
            words.push(c.to_string());
            words.push(String::new());
        } else if let Some(word) = words.last_mut() {
            word.push(c);
        }
    }
    words.retain(|w| !w.is_empty());
    words
}

/// Lines no wider than `width`, broken in the order the text is written, so that the first line holds
/// the first words in every language.
pub fn wrap(
    painter: &Painter,
    text: &str,
    style: Style,
    rtl: bool,
    width: f32,
) -> Vec<Arc<Galley>> {
    let fits = |s: &str| line(painter, s, style, rtl).size().x <= width;
    if fits(text) {
        return vec![line(painter, text, style, rtl)];
    }
    let mut lines = Vec::new();
    let mut held = String::new();
    for word in text.split_inclusive(' ') {
        if !held.is_empty() && !fits(&format!("{held}{word}")) {
            lines.push(held.trim_end().to_string());
            held.clear();
        }
        // Chinese and Japanese have no spaces: a word too long for a line breaks anywhere.
        for c in word.chars() {
            if !held.is_empty() && !fits(&format!("{held}{c}")) {
                lines.push(std::mem::take(&mut held));
            }
            held.push(c);
        }
    }
    if !held.is_empty() {
        lines.push(held);
    }
    lines.iter().map(|l| line(painter, l, style, rtl)).collect()
}
