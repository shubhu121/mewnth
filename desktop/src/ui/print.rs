use chrono::{Datelike, NaiveDate, Weekday};
use gpui::{
    Div, Font, Hsla, ImageSource, LineCap, LineJoin, ObjectFit, PathBuilder, PathStyle, Resource,
    SharedString, StrokeOptions, TextRun, Window, canvas, div, img, point, prelude::*, px, rgb,
};

use super::{Layout, Print, Theme};

pub(super) fn row() -> Div {
    div().flex().items_center()
}

pub(super) fn center() -> Div {
    row().justify_center()
}

pub(super) fn column() -> Div {
    div().flex().flex_col()
}

pub(super) fn text(value: impl Into<SharedString>, size: f32) -> Div {
    div()
        .text_size(px(size))
        .line_height(px(size * 1.15))
        .whitespace_nowrap()
        .child(value.into())
}

fn fit(value: &str, font: &Font, size: f32, width: f32, window: &Window) -> f32 {
    let run = TextRun {
        len: value.len(),
        font: font.clone(),
        ..Default::default()
    };
    let line = window
        .text_system()
        .shape_line(value.to_owned().into(), px(size), &[run], None);
    size * (width / f32::from(line.width())).min(1.)
}

pub(super) fn fitted(value: String, font: &Font, size: f32, width: f32, window: &Window) -> Div {
    let size = fit(&value, font, size, width, window);
    text(value, size).font(font.clone())
}

pub(super) fn pantry_title(
    date: NaiveDate,
    p: &Print,
    size: f32,
    width: f32,
    window: &Window,
) -> Div {
    let name = title(date, Layout::Strip);
    if !matches!(date.month(), 2 | 5 | 6 | 10 | 11 | 12) {
        return fitted(name, &p.title_font, size, width, window);
    }
    let factor = if date.month() == 11 { 0.82 } else { 0.94 };
    let size = fit(&name, &p.title_font, size, width * factor, window);
    let last = (name.len() - 1) as f32;
    row()
        .font(p.title_font.clone())
        .children(name.chars().enumerate().map(|(i, c)| {
            let t = i as f32 / last;
            let alt = if i % 2 == 0 { -1. } else { 1. };
            let lift = match date.month() {
                2 | 11 => alt * 0.06,
                6 => (t - 0.5).powi(2) * 0.8 - 0.08,
                12 => -(t * std::f32::consts::TAU).sin() * 0.13,
                _ => 0.,
            };
            let scale = if date.month() == 10 {
                1. - alt * 0.12
            } else {
                1.
            };
            let color = if i % 2 == 1 { p.ink } else { p.accent };
            text(c.to_string(), size * scale)
                .relative()
                .top(px(lift * size))
                .when(matches!(date.month(), 5 | 10), |v| v.text_color(color))
                .when(date.month() == 11, |v| {
                    v.bg(color)
                        .text_color(p.paper)
                        .px(px(size * 0.045))
                        .rounded(px(size * 0.06))
                })
        }))
}

pub(super) fn first(date: NaiveDate, month: u32) -> NaiveDate {
    NaiveDate::from_ymd_opt(date.year(), month, 1).unwrap()
}

pub(super) fn offset(date: NaiveDate, week_start: Weekday) -> u32 {
    date.weekday().days_since(week_start)
}

pub(super) fn weekdays(start: Weekday) -> impl Iterator<Item = Weekday> {
    std::iter::successors(Some(start), |d| Some(d.succ())).take(7)
}

pub(super) fn weekend(day: Weekday) -> bool {
    matches!(day, Weekday::Sat | Weekday::Sun)
}

pub(super) fn title(date: NaiveDate, layout: Layout) -> String {
    let name = date.format("%B").to_string();
    match layout {
        Layout::Split => name.to_uppercase(),
        Layout::Strip if matches!(date.month(), 1 | 5 | 11) => name.to_uppercase(),
        _ => name,
    }
}

impl Print {
    pub(super) fn on_light(&self) -> Hsla {
        if self.ink.l > 0.7 {
            self.paper
        } else {
            self.weekend
        }
    }

    pub(super) fn dark_ink(&self) -> Hsla {
        if self.ink.l > 0.7 {
            rgb(0x291f33).into()
        } else {
            self.ink
        }
    }
}

pub(super) fn art(theme: &Theme, print: &Print, width: f32, height: f32) -> Div {
    let bleed = matches!(theme.layout, Layout::Postcard | Layout::Split);
    let image_height = (width * 9. / 16.).min(height);
    center()
        .relative()
        .flex_none()
        .overflow_hidden()
        .w(px(width))
        .h(px(height))
        .bg(print.paper)
        .when(theme.layout == Layout::Stand, |v| {
            v.child(
                div()
                    .absolute()
                    .top_0()
                    .left_0()
                    .w_full()
                    .h(px(height * 0.5 + image_height * 0.345))
                    .bg(print.backdrop),
            )
        })
        .child(
            img(ImageSource::Resource(Resource::Embedded(print.art.clone())))
                .size_full()
                .object_fit(if bleed {
                    ObjectFit::Cover
                } else {
                    ObjectFit::Contain
                }),
        )
}

pub(super) fn sticker(path: &SharedString, size: f32) -> impl IntoElement {
    img(ImageSource::Resource(Resource::Embedded(path.clone())))
        .object_fit(ObjectFit::Contain)
        .size(px(size))
        .flex_none()
}

pub(super) fn sticker_name(path: &str) -> &str {
    path.rsplit('/')
        .next()
        .unwrap_or(path)
        .trim_end_matches(".webp")
}

fn pen(width: f32) -> PathBuilder {
    PathBuilder::stroke(px(width)).with_style(PathStyle::Stroke(StrokeOptions {
        line_width: width,
        line_cap: LineCap::Round,
        line_join: LineJoin::Round,
        ..Default::default()
    }))
}

#[derive(Clone, Copy)]
pub(super) enum Icon {
    Left,
    Right,
    Plus,
    Today,
    Sticker,
    Themes,
    Close,
    Check,
}

pub(super) fn icon(icon: Icon, ink: Hsla, size: f32) -> impl IntoElement {
    canvas(
        |_, _, _| (),
        move |bounds, _, window, _| {
            let p = |x, y| bounds.origin + point(px(x * size / 24.), px(y * size / 24.));
            let mut path = pen(size * 0.09);
            match icon {
                Icon::Left | Icon::Right => {
                    let dir = if matches!(icon, Icon::Left) { 1. } else { -1. };
                    path.move_to(p(12. + dir * 3., 5.));
                    path.line_to(p(12. - dir * 3.5, 12.));
                    path.line_to(p(12. + dir * 3., 19.));
                }
                Icon::Plus => {
                    path.move_to(p(4., 12.));
                    path.line_to(p(20., 12.));
                    path.move_to(p(12., 4.));
                    path.line_to(p(12., 20.));
                }
                Icon::Today => {
                    path.move_to(p(4., 9.));
                    path.line_to(p(20., 9.));
                    path.line_to(p(20., 18.));
                    path.curve_to(p(17., 21.), p(20., 21.));
                    path.line_to(p(7., 21.));
                    path.curve_to(p(4., 18.), p(4., 21.));
                    path.line_to(p(4., 7.));
                    path.curve_to(p(7., 4.), p(4., 4.));
                    path.line_to(p(17., 4.));
                    path.curve_to(p(20., 7.), p(20., 4.));
                    path.line_to(p(20., 9.));
                    for x in [8., 16.] {
                        path.move_to(p(x, 2.));
                        path.line_to(p(x, 6.));
                    }
                    path.move_to(p(9., 15.));
                    path.line_to(p(11., 17.));
                    path.line_to(p(15., 13.));
                }
                Icon::Sticker => {
                    path.move_to(p(14., 21.));
                    path.cubic_bezier_to(p(3., 11.), p(6., 22.), p(3., 19.));
                    path.cubic_bezier_to(p(12., 3.), p(3., 5.), p(6., 3.));
                    path.cubic_bezier_to(p(21., 14.), p(19., 3.), p(22., 6.));
                    path.line_to(p(14., 21.));
                    path.curve_to(p(21., 14.), p(12., 12.));
                    for x in [8., 14.] {
                        path.move_to(p(x, 9.));
                        path.line_to(p(x, 10.));
                    }
                    path.move_to(p(8., 13.));
                    path.curve_to(p(11., 14.), p(9., 15.));
                }
                Icon::Themes => {
                    path.move_to(p(12., 2.));
                    path.line_to(p(22., 7.));
                    path.line_to(p(12., 12.));
                    path.line_to(p(2., 7.));
                    path.close();
                    for y in [12., 17.] {
                        path.move_to(p(2., y));
                        path.line_to(p(12., y + 5.));
                        path.line_to(p(22., y));
                    }
                }
                Icon::Close => {
                    path.move_to(p(5., 5.));
                    path.line_to(p(19., 19.));
                    path.move_to(p(19., 5.));
                    path.line_to(p(5., 19.));
                }
                Icon::Check => {
                    path.move_to(p(4., 12.));
                    path.line_to(p(10., 18.));
                    path.line_to(p(20., 6.));
                }
            }
            if let Ok(path) = path.build() {
                window.paint_path(path, ink);
            }
        },
    )
    .size(px(size))
    .flex_none()
}

pub(super) fn today_mark(layout: Layout, fill: Hsla, size: f32) -> Div {
    let mark = div().absolute().size(px(size));
    match layout {
        Layout::Postcard => mark.rounded(px(size * 0.22)).bg(fill),
        Layout::Split => mark.rounded_full().bg(fill).child(
            div()
                .absolute()
                .left(px(size * 0.06))
                .top(px(size * 0.04))
                .size_full()
                .rounded_full()
                .bg(fill.opacity(0.44)),
        ),
        Layout::Card | Layout::Stand | Layout::Strip => mark.child(
            canvas(
                |_, _, _| (),
                move |bounds, _, window, _| {
                    let p = |x, y| bounds.origin + point(px(x * size), px(y * size));
                    let mut path = if layout == Layout::Card {
                        pen(size * 0.064)
                    } else {
                        PathBuilder::fill()
                    };
                    match layout {
                        Layout::Card => {
                            path.move_to(p(0.81, 0.17));
                            path.cubic_bezier_to(p(0.05, 0.53), p(0.5, -0.04), p(0.06, 0.1));
                            path.cubic_bezier_to(p(0.95, 0.48), p(0.04, 1.14), p(0.97, 1.07));
                            path.cubic_bezier_to(p(0.42, 0.01), p(0.94, 0.18), p(0.68, -0.01));
                        }
                        Layout::Stand => {
                            path.move_to(p(0.05, -0.11));
                            path.line_to(p(0.38, 0.12));
                            path.line_to(p(0.62, 0.12));
                            path.line_to(p(0.95, -0.11));
                            path.line_to(p(1., 0.53));
                            path.cubic_bezier_to(p(0., 0.53), p(1., 1.14), p(0., 1.14));
                            path.close();
                        }
                        _ => {
                            path.move_to(p(0.46, 0.02));
                            path.cubic_bezier_to(p(0.57, 0.99), p(1.08, -0.12), p(1.24, 0.94));
                            path.cubic_bezier_to(p(0.46, 0.02), p(-0.14, 1.06), p(-0.18, 0.15));
                        }
                    }
                    if let Ok(path) = path.build() {
                        window.paint_path(path, fill);
                    }
                },
            )
            .size_full(),
        ),
    }
}

pub(super) fn event_mark(count: usize, layout: Layout, ink: Hsla, size: f32) -> Div {
    let dots = center().absolute().bottom(px(size * 0.07));
    if layout == Layout::Card {
        return dots.child(
            canvas(
                |_, _, _| (),
                move |b, _, window, _| {
                    let mut path = pen((size * 0.047).max(1.6));
                    path.move_to(b.bottom_left());
                    path.cubic_bezier_to(b.top_right(), b.origin, b.bottom_right());
                    if let Ok(path) = path.build() {
                        window.paint_path(path, ink);
                    }
                },
            )
            .w(px(size * (0.26 + 0.07 * count.min(3) as f32)))
            .h(px(size * 0.10)),
        );
    }
    let dot = (size * 0.082).clamp(3., 6.);
    dots.gap(px(dot * 0.65))
        .children((0..count.min(3)).map(|_| {
            div()
                .size(px(dot))
                .bg(ink)
                .when(layout != Layout::Split, |v| v.rounded_full())
        }))
}
