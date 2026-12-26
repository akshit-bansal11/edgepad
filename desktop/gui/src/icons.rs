//! The pages' icons (ui/icons.js, Lucide) stroked by egui, read from the same file.

use std::f32::consts::TAU;

use egui::{pos2, vec2, Color32, Painter, Pos2, Rect, Shape, Stroke};

const ICONS: &str = include_str!("../../ui/icons.js");
const CURVE_STEPS: usize = 8;

/// One SVG attribute of an element.
fn attribute<'a>(element: &'a str, name: &str) -> Option<&'a str> {
    let at = element.find(&format!(" {name}=\""))? + name.len() + 3;
    element[at..].split('"').next()
}

fn number(element: &str, name: &str) -> f32 {
    attribute(element, name)
        .and_then(|v| v.parse().ok())
        .unwrap_or(0.0)
}

/// Path data as numbers, which SVG lets run into each other: "1.5-2.3.4".
struct Scan<'a>(&'a [u8], usize);

impl Scan<'_> {
    fn skip(&mut self) {
        while self
            .0
            .get(self.1)
            .is_some_and(|c| c.is_ascii_whitespace() || *c == b',')
        {
            self.1 += 1;
        }
    }

    fn command(&mut self) -> Option<u8> {
        self.skip();
        let c = *self.0.get(self.1)?;
        c.is_ascii_alphabetic().then(|| {
            self.1 += 1;
            c
        })
    }

    fn done(&mut self) -> bool {
        self.skip();
        self.1 >= self.0.len()
    }

    /// The flags of an arc are single digits, often with nothing between them.
    fn flag(&mut self) -> bool {
        self.skip();
        let set = self.0.get(self.1) == Some(&b'1');
        self.1 += 1;
        set
    }

    fn value(&mut self) -> f32 {
        self.skip();
        let start = self.1;
        let mut dot = false;
        while let Some(&c) = self.0.get(self.1) {
            let sign = (c == b'-' || c == b'+') && self.1 == start;
            if !(c.is_ascii_digit() || sign || (c == b'.' && !dot)) {
                break;
            }
            dot |= c == b'.';
            self.1 += 1;
        }
        std::str::from_utf8(&self.0[start..self.1.min(self.0.len())])
            .ok()
            .and_then(|s| s.parse().ok())
            .unwrap_or(0.0)
    }
}

/// The points of an SVG arc from `from` to `to`.
fn arc(from: Pos2, radius: f32, large: bool, sweep: bool, to: Pos2, out: &mut Vec<Pos2>) {
    let half = (to - from) / 2.0;
    let distance = half.length();
    if distance < 1e-4 {
        return;
    }
    let radius = radius.max(distance);
    let height = (radius * radius - distance * distance).max(0.0).sqrt() / distance;
    let side = if large == sweep { -1.0 } else { 1.0 };
    let centre = from + half + vec2(-half.y, half.x) * height * side;
    let start = (from - centre).angle();
    let mut turn = (to - centre).angle() - start;
    if sweep && turn < 0.0 {
        turn += TAU;
    } else if !sweep && turn > 0.0 {
        turn -= TAU;
    }
    let steps = ((turn.abs() / TAU) * 32.0).ceil().max(2.0) as usize;
    for i in 1..=steps {
        let angle = start + turn * i as f32 / steps as f32;
        out.push(centre + vec2(angle.cos(), angle.sin()) * radius);
    }
}

fn cubic(a: Pos2, b: Pos2, c: Pos2, d: Pos2, out: &mut Vec<Pos2>) {
    for i in 1..=CURVE_STEPS {
        let t = i as f32 / CURVE_STEPS as f32;
        let u = 1.0 - t;
        let at = |a: f32, b: f32, c: f32, d: f32| {
            u * u * u * a + 3.0 * u * u * t * b + 3.0 * u * t * t * c + t * t * t * d
        };
        out.push(pos2(at(a.x, b.x, c.x, d.x), at(a.y, b.y, c.y, d.y)));
    }
}

/// The path's lines, each with whether it is closed. Knows the commands the icons use.
pub fn path(data: &str) -> Vec<(Vec<Pos2>, bool)> {
    let mut scan = Scan(data.as_bytes(), 0);
    let mut lines = Vec::new();
    let mut points: Vec<Pos2> = Vec::new();
    let (mut at, mut start, mut control) = (Pos2::ZERO, Pos2::ZERO, Pos2::ZERO);
    let mut command = b'M';
    while !scan.done() {
        command = scan.command().unwrap_or(command);
        let base = if command.is_ascii_lowercase() {
            at.to_vec2()
        } else {
            egui::Vec2::ZERO
        };
        let mut point = |scan: &mut Scan<'_>| pos2(scan.value(), scan.value()) + base;
        let kind = command.to_ascii_uppercase();
        match kind {
            b'M' => {
                if points.len() > 1 {
                    lines.push((std::mem::take(&mut points), false));
                }
                at = point(&mut scan);
                start = at;
                points = vec![at];
                // Further pairs after a move are lines.
                command = if command == b'm' { b'l' } else { b'L' };
            }
            b'L' => {
                at = point(&mut scan);
                points.push(at);
            }
            b'H' => {
                at.x = scan.value() + base.x;
                points.push(at);
            }
            b'V' => {
                at.y = scan.value() + base.y;
                points.push(at);
            }
            b'C' | b'S' => {
                let first = if kind == b'C' {
                    point(&mut scan)
                } else {
                    at + (at - control)
                };
                control = point(&mut scan);
                let end = point(&mut scan);
                cubic(at, first, control, end, &mut points);
                at = end;
            }
            b'A' => {
                let radius = scan.value();
                let _ = (scan.value(), scan.value());
                let large = scan.flag();
                let sweep = scan.flag();
                let end = point(&mut scan);
                arc(at, radius, large, sweep, end, &mut points);
                at = end;
            }
            b'Z' => {
                at = start;
                if points.len() > 1 {
                    lines.push((std::mem::take(&mut points), true));
                }
                points = vec![at];
                command = b'M';
            }
            _ => break,
        }
        if !matches!(kind, b'C' | b'S') {
            control = at;
        }
    }
    if points.len() > 1 {
        lines.push((points, false));
    }
    lines
}

/// Draws the icon `name` to fill `rect`, with lines 2 of its 24 units wide.
pub fn icon(painter: &Painter, name: &str, rect: Rect, colour: Color32) {
    let Some(source) = ICONS
        .split(&format!("'{name}': '"))
        .nth(1)
        .and_then(|rest| rest.split("',").next())
    else {
        return;
    };
    let scale = rect.width() / 24.0;
    let stroke = Stroke::new(2.0 * scale, colour);
    let place = |p: Pos2| rect.min + p.to_vec2() * scale;
    for element in source.split('<').skip(1) {
        match element.split(' ').next().unwrap_or("") {
            "path" => {
                for (points, closed) in path(attribute(element, "d").unwrap_or("")) {
                    // A dot: a line too short to be seen as one.
                    if points.len() == 2 && points[0].distance(points[1]) < 0.1 {
                        painter.circle_filled(place(points[0]), scale, colour);
                        continue;
                    }
                    let points: Vec<Pos2> = points.into_iter().map(place).collect();
                    painter.add(if closed {
                        Shape::closed_line(points, stroke)
                    } else {
                        Shape::line(points, stroke)
                    });
                }
            }
            "rect" => {
                let min = pos2(number(element, "x"), number(element, "y"));
                let size = vec2(number(element, "width"), number(element, "height"));
                painter.rect_stroke(
                    Rect::from_min_size(place(min), size * scale),
                    number(element, "rx") * scale,
                    stroke,
                    egui::StrokeKind::Middle,
                );
            }
            "circle" => {
                let centre = pos2(number(element, "cx"), number(element, "cy"));
                painter.circle_stroke(place(centre), number(element, "r") * scale, stroke);
            }
            "line" => {
                let a = pos2(number(element, "x1"), number(element, "y1"));
                let b = pos2(number(element, "x2"), number(element, "y2"));
                painter.line_segment([place(a), place(b)], stroke);
            }
            _ => {}
        }
    }
}
