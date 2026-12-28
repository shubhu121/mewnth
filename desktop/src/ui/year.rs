use chrono::{Datelike, NaiveDate};
use gpui::{
    Bounds, Context, Div, Hsla, TextAlign, TextRun, canvas, div, fill, point, prelude::*, px, rgb,
    size,
};

use super::controls::FOOT;
use super::print::{
    Icon, center, column, first, icon, offset, row, sticker, text, title, weekdays, weekend,
};
use super::{Action, Calendar, Face, Layout, Theme};

pub(super) fn columns(width: f32) -> u32 {
    if width >= 780. {
        4
    } else if width >= 360. {
        3
    } else {
        2
    }
}

impl Calendar {
    pub(super) fn year(&self, width: f32, height: f32, cx: &Context<Self>) -> Div {
        let p = self.print();
        let theme = self.theme();
        let date = self.data.date;
        let banner = (height * 0.12).clamp(61., 115.);
        let star = (banner * 0.75).min(width * 0.13);
        let number = (banner * 0.72).min(width * 0.14);
        let right = match theme.layout {
            Layout::Split => 8,
            Layout::Stand | Layout::Postcard => 2,
            _ => 1,
        };
        let year_font = if theme.layout == Layout::Strip {
            &theme.grid_font
        } else {
            &p.title_font
        };
        let header = center()
            .h(px(banner))
            .flex_none()
            .gap(px(star * 0.24))
            .relative()
            .child(
                self.button(
                    "back",
                    "Back to month",
                    p.ink,
                    Action::Show(Face::Month),
                    cx,
                )
                .absolute()
                .left(px(12.))
                .size(px(40.))
                .child(icon(Icon::Left, p.ink, 21.)),
            )
            .when_some(theme.stickers.first(), |v, path| {
                v.child(sticker(path, star))
            })
            .child(
                text(date.year().to_string(), number)
                    .font(year_font.clone())
                    .text_color(p.accent),
            )
            .when_some(theme.stickers.get(right), |v, path| {
                v.child(sticker(path, star))
            });
        let cols = columns(width);
        let body = height - banner - FOOT;
        let gap = (width * 0.009).clamp(5., 14.);
        let tile_width = (width.min(1480.) - gap * (cols + 1) as f32) / cols as f32;
        let tile_height = ((body - gap) / (12 / cols) as f32 - gap).max(128.);
        if self.reveal_date {
            self.scroll.scroll_to_item((date.month0() / cols) as usize);
        }
        let paper: Hsla = match theme.layout {
            Layout::Postcard | Layout::Stand => p.paper,
            _ => rgb(0xfffbf3).into(),
        };
        let months = column()
            .id("year-grid")
            .h(px(body))
            .bg(paper)
            .overflow_y_scroll()
            .track_scroll(&self.scroll)
            .py(px(gap))
            .gap(px(gap))
            .children((0..12 / cols).map(|r| {
                row()
                    .justify_center()
                    .gap(px(gap))
                    .flex_none()
                    .children((1..=cols).map(|col| {
                        let month = r * cols + col;
                        let first = first(date, month);
                        let style = &theme.months[month as usize - 1];
                        let (bg, fg) = match theme.layout {
                            Layout::Card | Layout::Split => (style.paper, style.ink),
                            Layout::Strip => (style.paper, style.accent),
                            _ => (paper, style.accent),
                        };
                        let ink = style.on_light();
                        let selected = date.month() == month;
                        let head = (tile_height * 0.18).clamp(24., 44.);
                        let size = (tile_width * 0.15).min(head * 0.77);
                        self.button(
                            ("month", month),
                            first.format("%B %Y").to_string(),
                            ink,
                            Action::Month(month),
                            cx,
                        )
                        .w(px(tile_width))
                        .h(px(tile_height))
                        .flex_col()
                        .aria_selected(selected)
                        .tab_stop(selected && self.sheet.is_none())
                        .when(selected, |v| v.border_color(ink))
                        .when(theme.layout == Layout::Split, |v| v.rounded_none())
                        .child(
                            center()
                                .bg(bg)
                                .text_color(fg)
                                .w(px(tile_width * 0.86))
                                .h(px(head))
                                .when(theme.layout != Layout::Split, |v| {
                                    v.rounded(px(head * 0.45))
                                })
                                .child(
                                    text(title(first, theme.layout), size)
                                        .font(style.title_font.clone()),
                                ),
                        )
                        .child(self.mini(
                            theme,
                            first,
                            tile_width - 12.,
                            tile_height - head - 14.,
                            true,
                        ))
                    }))
            }));
        column()
            .child(header)
            .child(months)
            .child(self.footer(width, cx))
    }

    pub(super) fn mini(
        &self,
        theme: &Theme,
        date: NaiveDate,
        width: f32,
        height: f32,
        on_light: bool,
    ) -> Div {
        let start = first(date, date.month());
        let lead = offset(start, self.data.week_start);
        let days = u32::from(start.num_days_in_month());
        let p = &theme.months[date.month0() as usize];
        let (ink, accent, reverse) = if on_light {
            (p.dark_ink(), p.on_light(), rgb(0xfffbf3).into())
        } else {
            (p.ink, p.weekend, p.paper)
        };
        let today = self.data.today;
        let selected = self.data.date;
        let week_start = self.data.week_start;
        let family = theme.grid_font.clone();
        let w = width / 7.;
        let h = height / 7.;
        let size_px = (h * 0.79).min(w * 0.61).min(19.);
        div().w(px(width)).h(px(height)).child(
            canvas(
                |_, _, _| (),
                move |bounds, _, window, cx| {
                    for (col, weekday) in weekdays(week_start).enumerate() {
                        let color = if weekend(weekday) { accent } else { ink };
                        for row in 0..=6 {
                            let day = (row * 7 + col as u32 + 1).saturating_sub(lead + 7);
                            if row > 0 && !(1..=days).contains(&day) {
                                continue;
                            }
                            let center = bounds.origin
                                + point(px((col as f32 + 0.5) * w), px((row as f32 + 0.5) * h));
                            let date = start.with_day(day);
                            let is_today = date == Some(today);
                            if is_today || date == Some(selected) {
                                let side = px(h.min(w) * 0.99);
                                let mark = Bounds::centered_at(center, size(side, side));
                                let bg = if is_today {
                                    accent
                                } else {
                                    gpui::transparent_black()
                                };
                                window.paint_quad(
                                    fill(mark, bg)
                                        .corner_radii(side * 0.5)
                                        .border_widths(px(1.))
                                        .border_color(accent),
                                );
                            }
                            let value = if row == 0 {
                                weekday.to_string()[..1].to_owned()
                            } else {
                                day.to_string()
                            };
                            let color = if is_today {
                                reverse
                            } else if row == 0 {
                                color.opacity(0.85)
                            } else {
                                color
                            };
                            let run = TextRun {
                                len: value.len(),
                                font: family.clone(),
                                color,
                                ..Default::default()
                            };
                            let line = window.text_system().shape_line(
                                value.into(),
                                px(if row == 0 { size_px * 0.83 } else { size_px }),
                                &[run],
                                None,
                            );
                            let origin = center - point(line.width() * 0.5, px(h * 0.5));
                            let _ = line.paint(origin, px(h), TextAlign::Left, None, window, cx);
                        }
                    }
                },
            )
            .size_full(),
        )
    }
}
