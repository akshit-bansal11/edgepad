//! The colours of ui/tokens.css, light and dark.

use egui::Color32;

#[derive(Clone, Copy)]
pub struct Colours {
    pub panel: Color32,
    pub card: Color32,
    pub faint: Color32,
    pub ink: Color32,
    pub dim: Color32,
    pub accent: Color32,
    pub on_accent: Color32,
    pub accent_soft: Color32,
    pub line: Color32,
    pub edge: Color32,
    pub danger: Color32,
    pub raised: Color32,
    pub scrim: Color32,
}

const fn rgb(hex: u32) -> Color32 {
    Color32::from_rgb((hex >> 16) as u8, (hex >> 8) as u8, hex as u8)
}

pub fn colours(dark: bool) -> Colours {
    if dark {
        Colours {
            panel: rgb(0x0E0F12),
            card: rgb(0x1B1C20),
            faint: rgb(0x2A2B31),
            ink: rgb(0xF2F3F5),
            dim: rgb(0x9A9CA3),
            accent: rgb(0x4DA3FF),
            on_accent: rgb(0x0B1A2E),
            accent_soft: rgb(0x1B2A3D),
            line: rgb(0x2B2C30),
            edge: rgb(0x6B6D75),
            danger: rgb(0xFF6961),
            raised: rgb(0x222328),
            scrim: Color32::from_black_alpha(128),
        }
    } else {
        Colours {
            panel: rgb(0xF2F3F7),
            card: rgb(0xFBFBFD),
            faint: rgb(0xEBEDF2),
            ink: rgb(0x16171A),
            dim: rgb(0x5F626A),
            accent: rgb(0x0068D6),
            on_accent: rgb(0xFFFFFF),
            accent_soft: rgb(0xE6F0FC),
            line: rgb(0xDEDFE3),
            edge: rgb(0x878A92),
            danger: rgb(0xD70015),
            raised: rgb(0xFBFBFD),
            scrim: Color32::from_black_alpha(102),
        }
    }
}
