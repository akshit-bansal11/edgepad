//! The order in which a line is handed to the shaper.
#![cfg(windows)]

use edgepad_gui::text::pieces;

#[test]
fn a_right_to_left_line_is_put_into_visual_order() {
    // "received · <RLM>12 kilobytes": the dot and the spaces stay between the words, the number keeps
    // its digits in order, the mark is gone.
    let line = "\u{62A}\u{645} \u{B7} \u{200F}\u{661}\u{662} \u{643}";
    assert_eq!(
        pieces(line, true),
        [
            "\u{643}",
            " ",
            "\u{661}",
            "\u{662}",
            " ",
            "\u{B7}",
            " ",
            "\u{62A}\u{645}"
        ]
    );
}

#[test]
fn a_left_to_right_line_is_one_piece() {
    assert_eq!(
        pieces("Received \u{B7} 12 kB", false),
        ["Received \u{B7} 12 kB"]
    );
}

#[test]
fn a_number_in_arabic_digits_is_never_turned_around() {
    // Alone, the line reads left to right or right to left; the digits keep their order both ways.
    for rtl in [false, true] {
        let got = pieces("\u{661}\u{668}\u{662}", rtl);
        assert_eq!(got, ["\u{661}", "\u{668}", "\u{662}"]);
    }
}
