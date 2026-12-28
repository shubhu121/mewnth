use chrono::{Datelike, Duration};
use gpui::{Context, Div, Hsla, Pixels, Stateful, Window, div, point, prelude::*, px, rgb};

use super::controls::FOOT;
use super::print::{Icon, art, center, column, fitted, icon, offset, row, text, title, weekend};
use super::{Action, Calendar, Event, Face, Intent};

pub(super) const HOUR: f32 = 76.;
const GUTTER: f32 = 68.;

fn clock(minute: u16) -> String {
    format!("{:02}:{:02}", minute / 60, minute % 60)
}

fn y(minute: u16) -> f32 {
    minute as f32 * HOUR / 60.
}

fn reveal(offset: Pixels, start: f32, length: f32, viewport: Pixels) -> Pixels {
    let slack = (viewport - px(length)).max(px(0.));
    offset.clamp(-px(start), -px(start) + slack)
}

struct Slot<'a> {
    event: &'a Event,
    start: u16,
    end: u16,
    column: usize,
    columns: usize,
}

fn slots(events: &[Event]) -> Vec<Slot<'_>> {
    let mut timed: Vec<_> = events
        .iter()
        .filter_map(|event| {
            let minutes = event.minutes.as_ref()?;
            Some(Slot {
                event,
                start: minutes.start,
                end: minutes.end,
                column: 0,
                columns: 1,
            })
        })
        .collect();
    timed.sort_by_key(|s| (s.start, std::cmp::Reverse(s.end), s.event.id));
    let mut remaining = timed.as_mut_slice();
    while !remaining.is_empty() {
        let mut ends = Vec::new();
        let mut group_end = 0;
        let mut count = 0;
        for slot in remaining.iter_mut() {
            if count > 0 && slot.start >= group_end {
                break;
            }
            let end = slot.end.max(slot.start.saturating_add(30));
            slot.column = ends
                .iter()
                .position(|&m| m <= slot.start)
                .unwrap_or(ends.len());
            if slot.column == ends.len() {
                ends.push(end);
            } else {
                ends[slot.column] = end;
            }
            group_end = group_end.max(end);
            count += 1;
        }
        let (group, rest) = remaining.split_at_mut(count);
        for slot in group {
            slot.columns = ends.len();
        }
        remaining = rest;
    }
    timed
}

impl Calendar {
    pub fn reveal_saved(&mut self, id: i64, cx: &mut Context<Self>) {
        self.show(Face::Day);
        if let Some(events) = self.data.events.get(&self.data.date) {
            let all_day = events.iter().filter(|event| event.minutes.is_none());
            self.reveal_event = all_day
                .map(|event| event.id)
                .chain(slots(events).iter().map(|slot| slot.event.id))
                .position(|event| event == id);
            self.reveal_date = true;
        }
        cx.notify();
    }

    pub(super) fn day(&self, width: f32, height: f32, window: &Window, cx: &Context<Self>) -> Div {
        let date = self.data.date;
        let events = self.data.events.get(&date).map_or(&[][..], Vec::as_slice);
        let all_day: Vec<_> = events.iter().filter(|e| e.minutes.is_none()).collect();
        let timed = slots(events);
        let p = self.print();
        let ink = p.dark_ink();
        let accent = p.on_light();
        let paper = Hsla::from(rgb(0xfffdfa)).blend(accent.opacity(0.048));
        let head = (height * 0.11).clamp(58., 104.);
        let week = (height * 0.096).clamp(60., 88.);
        let strip = width.min(1180.);
        let header = self.day_heading(strip, head, window, cx);
        let day_width = (strip - 12.) / 7.;
        let lead = offset(date, self.data.week_start);
        let days = row()
            .h(px(week))
            .flex_none()
            .self_center()
            .children((0..7).map(|i| {
                let d = date.checked_add_signed(Duration::days(i - i64::from(lead)));
                column()
                    .items_center()
                    .w(px(day_width))
                    .when_some(d, |v, day| {
                        let color = if weekend(day.weekday()) {
                            p.weekend
                        } else {
                            p.ink
                        };
                        v.child(text(day.format("%a").to_string(), 14.).text_color(color))
                            .child(self.date_cell(day, day_width, week - 21., cx))
                    })
            }));
        let rail = if all_day.is_empty() && !events.is_empty() {
            0.
        } else {
            (all_day.len().max(1) as f32 * 40. + 8.).min(height * 0.18)
        };
        let banner = row()
            .h(px(rail))
            .flex_none()
            .px(px(8.))
            .border_b_1()
            .border_color(ink.opacity(0.14))
            .map(|v| {
                if all_day.is_empty() {
                    v.justify_center()
                        .gap(px(8.))
                        .child(text("No events", 15.))
                        .child(
                            self.button("empty", "Add event", accent, self.create(None), cx)
                                .h(px(36.))
                                .px(px(8.))
                                .gap(px(4.))
                                .text_color(accent)
                                .child(icon(Icon::Plus, accent, 16.))
                                .child(text("Add event", 15.)),
                        )
                } else {
                    v.child(text("All day", 14.).w(px(GUTTER - 8.))).child(
                        column()
                            .id("all-day")
                            .track_scroll(&self.rail)
                            .overflow_y_scroll()
                            .flex_1()
                            .max_h(px(rail))
                            .py(px(6.))
                            .gap(px(4.))
                            .children(all_day.into_iter().enumerate().map(|(index, e)| {
                                if self.reveal_event == Some(index) {
                                    self.rail.scroll_to_item(index);
                                }
                                self.event(index, e, accent, cx)
                                    .flex_none()
                                    .h(px(36.))
                                    .child(event_title(e, 16.))
                            })),
                    )
                }
            });
        let schedule_height = height - FOOT - head - week;
        let view_height = schedule_height - rail;
        if self.reveal_date {
            let start = self
                .reveal_event
                .and_then(|i| i.checked_sub(events.len() - timed.len()))
                .and_then(|i| timed.get(i))
                .or_else(|| timed.first())
                .map_or(9 * 60, |s| s.start);
            let offset =
                (y(start) - view_height * 0.18).clamp(0., 24. * HOUR - view_height.min(24. * HOUR));
            self.scroll.set_offset(point(px(0.), px(-offset)));
        }
        column()
            .child(header)
            .child(days)
            .child(
                column()
                    .flex_none()
                    .h(px(schedule_height))
                    .bg(paper)
                    .text_color(ink)
                    .when(rail > 0., |v| v.child(banner))
                    .child(self.timeline(width, view_height, timed, cx)),
            )
            .child(self.footer(width, cx))
    }

    fn day_heading(&self, width: f32, height: f32, window: &Window, cx: &Context<Self>) -> Div {
        let date = self.data.date;
        let p = self.print();
        let theme = self.theme();
        let art_width = (width * 0.2).min(height * 1.58);
        let year_width = (width * 0.19).min(126.);
        let name_width = (width - year_width - art_width - 66.).min(340.);
        let back = Action::Show(Face::Month);
        row()
            .self_center()
            .w(px(width))
            .h(px(height))
            .flex_none()
            .px(px(9.))
            .child(
                self.button("back", "Back to month", p.ink, back.clone(), cx)
                    .size(px(37.))
                    .child(icon(Icon::Left, p.ink, 18.)),
            )
            .child(
                self.button("month", "Show month", p.accent, back, cx)
                    .px(px(4.))
                    .h(px(height - 8.))
                    .text_color(p.accent)
                    .child(fitted(
                        title(date, theme.layout),
                        &p.title_font,
                        height * 0.52,
                        name_width - 12.,
                        window,
                    )),
            )
            .child(
                self.button("year", "Show year", p.ink, Action::Show(Face::Year), cx)
                    .w(px(year_width))
                    .h(px(height - 12.))
                    .child(fitted(
                        date.year().to_string(),
                        &theme.grid_font,
                        height * 0.35,
                        year_width - 10.,
                        window,
                    )),
            )
            .child(div().flex_1())
            .when(width >= 840., |v| {
                v.child(text(date.format("%A, %b %-d").to_string(), 21.).mr(px(25.)))
            })
            .child(art(theme, p, art_width, height - 9.).image_cache(self.art_cache.clone()))
    }

    fn event(
        &self,
        index: usize,
        event: &Event,
        accent: Hsla,
        cx: &Context<Self>,
    ) -> Stateful<Div> {
        let ink = self.print().dark_ink();
        let tint = move |opacity| Hsla::from(rgb(0xfffdfa)).blend(accent.opacity(opacity));
        self.target(
            ("event", event.id as u64),
            event.title.clone(),
            ink,
            Action::Send(Intent::EditEvent(event.id)),
            cx,
        )
        .when(self.sheet.is_none(), |v| {
            v.track_focus(&self.event_focus[index])
        })
        .items_start()
        .flex_col()
        .block_mouse_except_scroll()
        .overflow_hidden()
        .px(px(9.))
        .border_0()
        .border_l_4()
        .border_color(accent)
        .rounded(px(7.))
        .bg(tint(0.16))
        .hover(move |v| v.bg(tint(0.23)))
        .active(move |v| v.bg(tint(0.29)))
    }

    fn timeline(
        &self,
        width: f32,
        height: f32,
        timed: Vec<Slot<'_>>,
        cx: &Context<Self>,
    ) -> Stateful<Div> {
        let columns = timed.iter().map(|s| s.columns).max().unwrap_or(1);
        let all_day_count = self.event_focus.len() - timed.len();
        let width = width.max(GUTTER + columns as f32 * 132.);
        let p = self.print();
        let ink = p.dark_ink();
        let accent = p.on_light();
        let now = self.data.now_minute;
        let sheet = column()
            .relative()
            .flex_none()
            .w(px(width))
            .pt(px(14.))
            .h(px(HOUR * 24. + 56.))
            .children((0u16..24).map(|hour| {
                let minute = hour * 60;
                let label = clock(minute);
                row()
                    .w_full()
                    .flex_none()
                    .h(px(HOUR))
                    .items_start()
                    .child(
                        center()
                            .w(px(GUTTER))
                            .relative()
                            .top(px(-9.))
                            .child(text(label.clone(), 14.).text_color(ink.opacity(0.84))),
                    )
                    .child(
                        self.button(
                            ("hour", hour as u32),
                            format!("Add event at {label}"),
                            accent,
                            self.create(Some(minute)),
                            cx,
                        )
                        .tab_stop(false)
                        .h_full()
                        .flex_1()
                        .rounded_none()
                        .border_0()
                        .border_t_1()
                        .border_color(ink.opacity(0.17)),
                    )
            }))
            .children(timed.into_iter().enumerate().map(|(i, s)| {
                let index = i + all_day_count;
                let span = (width - GUTTER - 6.) / s.columns as f32;
                let height = (y(s.end) - y(s.start)).max(HOUR * 0.5) - 4.;
                let left = GUTTER + span * s.column as f32;
                let top = 16. + y(s.start);
                if self.reveal_event == Some(index) {
                    let size = self.scroll.bounds().size;
                    if size.width <= px(0.) {
                        self.scroll
                            .set_offset(point(px(-left + GUTTER), self.scroll.offset().y));
                    } else {
                        let offset = self.scroll.offset();
                        self.scroll.set_offset(point(
                            reveal(offset.x, left, span, size.width),
                            reveal(offset.y, top, height, size.height),
                        ));
                    }
                }
                let color = if s.column % 2 == 0 { accent } else { ink };
                let time = format!("{} – {}", clock(s.start), clock(s.end));
                self.event(index, s.event, color, cx)
                    .aria_label(format!("{}, {time}", s.event.title))
                    .absolute()
                    .top(px(top))
                    .left(px(left))
                    .w(px(span - 5.))
                    .h(px(height))
                    .gap(px(2.))
                    .when(height >= 50., |v| v.justify_start().pt(px(6.)))
                    .map(|v| {
                        if height < 50. && span >= 242. {
                            v.flex_row()
                                .justify_start()
                                .items_center()
                                .gap(px(8.))
                                .child(event_title(s.event, 16.).w_auto())
                                .child(text(time, 13.).flex_none())
                        } else {
                            v.child(event_title(s.event, 16.)).when(height >= 50., |v| {
                                v.child(text(time, 13.).truncate().w_full())
                            })
                        }
                    })
            }))
            .when(self.data.date == self.data.today, |v| {
                v.child(
                    row()
                        .absolute()
                        .top(px(y(now) + 3.))
                        .left(px(5.))
                        .right_0()
                        .h(px(22.))
                        .child(
                            center()
                                .w(px(GUTTER - 10.))
                                .h_full()
                                .bg(accent)
                                .rounded_full()
                                .text_color(rgb(0xfffbf4))
                                .child(text(clock(now), 13.)),
                        )
                        .child(div().h(px(1.5)).flex_1().bg(accent)),
                )
            });
        div()
            .id("schedule")
            .h(px(height))
            .overflow_scroll()
            .track_scroll(&self.scroll)
            .child(sheet)
    }
}

fn event_title(event: &Event, size: f32) -> Div {
    text(event.title.clone(), size).truncate().w_full()
}
