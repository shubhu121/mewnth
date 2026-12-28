use chrono::{Datelike, NaiveDate};
use desk_core::MonthGrid;
use gpui::{
    Context, Div, MouseButton, MouseDownEvent, MouseUpEvent, ObjectFit, Stateful, Window, div, img,
    prelude::*, px,
};
use std::time::Duration;

use super::controls::FOOT;
use super::print::{
    art, center, column, event_mark, fitted, pantry_title, row, sticker, text, title, today_mark,
    weekdays, weekend,
};
use super::{Action, Calendar, Face, Intent, Layout, Sheet};

pub(super) const TURN_TIME: Duration = Duration::from_millis(390);

impl Calendar {
    pub(super) fn month_page(
        &mut self,
        width: f32,
        height: f32,
        window: &Window,
        cx: &Context<Self>,
    ) -> Div {
        let page = self.month(width, height, window, cx);
        let Some((start, mut old)) = self.turning.take() else {
            return page;
        };
        window.request_animation_frame();
        let t = (start.elapsed().as_secs_f32() / TURN_TIME.as_secs_f32()).min(1.);
        let direction = if self.data.date > old.date { -1. } else { 1. };
        let lift = (std::f32::consts::PI * t).sin();
        let flip = (t / 0.62).min(1.);
        let projection = (std::f32::consts::PI * flip * flip * (3. - 2. * flip)).cos();
        let card_h = height * (1. - 0.14 * lift);
        let card_w = (width * projection.abs() * (1. - 0.14 * lift)).max(2.);
        let travel = ((t - 0.24) / 0.76).max(0.).powf(1.7);
        let left = (width - card_w) / 2. + direction * width * 1.15 * travel;
        let p = &self.theme().months[old.date.month0() as usize];
        let mut leaf = center()
            .id("turning-sheet")
            .absolute()
            .left(px(left))
            .top(px((height - card_h) / 2.))
            .w(px(card_w))
            .h(px(card_h))
            .bg(p.paper)
            .rounded(px(22. * lift))
            .shadow_xl()
            .overflow_hidden();
        if projection >= 0. {
            std::mem::swap(&mut old, &mut self.data);
            let front = self.month(width, height, window, cx);
            std::mem::swap(&mut old, &mut self.data);
            leaf = leaf.child(front.flex_none().w(px(width)).h(px(height)));
        } else {
            let back = p.back.as_ref().unwrap_or(&p.art);
            leaf = leaf.child(
                img(back.clone())
                    .image_cache(&self.art_cache)
                    .size_full()
                    .object_fit(ObjectFit::Contain),
            );
        }
        self.turning = Some((start, old));
        div()
            .relative()
            .child(page)
            .child(leaf.child(div().absolute().inset_0().occlude()))
    }

    fn month(&self, width: f32, height: f32, window: &Window, cx: &Context<Self>) -> Div {
        let date = self.data.date;
        let grid = MonthGrid::new(date, self.data.week_start);
        let rows = grid.rows();
        let wide = width >= 680. && width >= height * 1.12;
        let calendar_width = if wide { (width * 0.5).max(360.) } else { width };
        let sheet = calendar_width.min(856.);
        let pad = (sheet * 0.052).clamp(10., 48.);
        let cell_width = (sheet - pad * 2.) / 7.;
        let min_grid = (rows as f32 * 38. + FOOT + 90.).max(height * 0.52);
        let art_height = if wide {
            height
        } else {
            let ratio = match self.theme().layout {
                Layout::Card | Layout::Stand => 0.64,
                Layout::Strip => 0.92,
                _ => 0.8,
            };
            (width * ratio).min(height - min_grid).max(66.)
        };
        let calendar_height = height - if wide { 0. } else { art_height };
        let art_width = if wide {
            width - calendar_width
        } else if matches!(self.theme().layout, Layout::Postcard | Layout::Split) {
            width.min(art_height * 1.92)
        } else {
            width
        };
        let head = (calendar_height * 0.19).clamp(55., 144.).min(sheet * 0.23);
        let week = (calendar_height * 0.066).clamp(25., 50.);
        let cell_height = (calendar_height - head - week - FOOT) / rows as f32;
        let weekday_size = (cell_width * 0.27).min(cell_height * 0.34).clamp(13., 22.);
        let picture = art(self.theme(), self.print(), art_width, art_height)
            .image_cache(self.art_cache.clone())
            .on_mouse_down(
                MouseButton::Left,
                cx.listener(|this, e: &MouseDownEvent, _, _| {
                    this.drag = Some(e.position);
                }),
            );
        let page = column()
            .w(px(calendar_width))
            .h(px(calendar_height))
            .items_center()
            .child(self.heading(sheet - pad * 2., head, window, cx))
            .child(
                row()
                    .h(px(week))
                    .flex_none()
                    .children(weekdays(self.data.week_start).map(|day| {
                        let color = if weekend(day) {
                            self.print().weekend
                        } else {
                            self.print().ink
                        };
                        center()
                            .w(px(cell_width))
                            .text_color(color.opacity(0.88))
                            .child(text(day.to_string(), weekday_size))
                    })),
            )
            .children((0..rows).map(|r| {
                row()
                    .h(px(cell_height))
                    .flex_none()
                    .children((0..7).map(|c| {
                        center()
                            .w(px(cell_width))
                            .h_full()
                            .when_some(grid.date_at(r, c), |v, day| {
                                v.child(self.date_cell(day, cell_width, cell_height, cx))
                            })
                    }))
            }))
            .child(self.footer(sheet, cx));
        div()
            .flex()
            .when(!wide, |v| v.flex_col().items_center())
            .on_mouse_up(
                MouseButton::Left,
                cx.listener(move |this, e: &MouseUpEvent, window, cx| {
                    if let Some(origin) = this.drag.take() {
                        let delta = e.position - origin;
                        if delta.x.abs() > px(48.) && delta.x.abs() > delta.y.abs() * 1.5 {
                            let sign = if delta.x < px(0.) { 1 } else { -1 };
                            this.act(Action::Send(Intent::Step(Face::Month, sign)), window, cx);
                        }
                    }
                }),
            )
            .on_mouse_up_out(
                MouseButton::Left,
                cx.listener(|this, _, _, _| this.drag = None),
            )
            .child(picture)
            .child(page)
    }

    fn heading(&self, width: f32, height: f32, window: &Window, cx: &Context<Self>) -> Div {
        let date = self.data.date;
        let p = self.print();
        let layout = self.theme().layout;
        let year_width = (width * 0.225).min(height * 1.14).clamp(70., 138.);
        let month_width = width - year_width;
        let year_size = (height * 0.39).min(year_width * 0.36);
        let name = title(date, layout);
        let month = self
            .button(
                "month",
                "Choose month",
                p.accent,
                Action::Open(Sheet::Months),
                cx,
            )
            .w(px(month_width))
            .h(px(height * 0.92))
            .text_color(p.accent)
            .px(px(6.))
            .map(|button| match layout {
                Layout::Postcard => {
                    let number = (height * 0.77).min(month_width * 0.32);
                    button
                        .justify_between()
                        .child(
                            text(format!("{:02}", date.month()), number)
                                .font(p.title_font.clone())
                                .text_color(p.ink),
                        )
                        .child(fitted(
                            name,
                            &self.theme().grid_font,
                            year_size,
                            month_width - number * 1.38 - 19.,
                            window,
                        ))
                }
                Layout::Stand => button.w_auto().child(fitted(
                    name,
                    &p.title_font,
                    height * 0.56,
                    month_width - 17.,
                    window,
                )),
                Layout::Split => button.justify_start().text_color(p.ink).child(fitted(
                    name,
                    &p.title_font,
                    height * 0.81,
                    month_width - 17.,
                    window,
                )),
                Layout::Strip => button.justify_start().child(pantry_title(
                    date,
                    p,
                    height * 0.67,
                    month_width - 17.,
                    window,
                )),
                Layout::Card => button.justify_start().child(fitted(
                    name,
                    &p.title_font,
                    height * 0.74,
                    month_width - 17.,
                    window,
                )),
            });
        let year_font = if layout == Layout::Stand {
            &p.title_font
        } else {
            &self.theme().grid_font
        };
        let year = self
            .button("year", "Show year", p.accent, Action::Show(Face::Year), cx)
            .w(px(year_width))
            .h(px((height * 0.8).max(40.)))
            .text_color(p.accent)
            .child(fitted(
                date.year().to_string(),
                year_font,
                year_size,
                year_width - 12.,
                window,
            ));
        row()
            .w(px(width))
            .h(px(height))
            .justify_center()
            .flex_none()
            .child(month)
            .child(year)
    }

    pub(super) fn date_cell(
        &self,
        date: NaiveDate,
        width: f32,
        height: f32,
        cx: &Context<Self>,
    ) -> Stateful<Div> {
        let p = self.print();
        let layout = self.theme().layout;
        let weekend = weekend(date.weekday());
        let selected = self.data.date == date;
        let today = self.data.today == date;
        let mark = if self.face == Face::Day {
            selected
        } else {
            today
        };
        let ring = (selected || today) && !mark;
        let count = self.data.events.get(&date).map_or(0, Vec::len);
        let color = if mark && layout != Layout::Card {
            p.today_ink
        } else if mark {
            p.today_fill
        } else if weekend {
            p.weekend
        } else {
            p.ink
        };
        let unit = width.min(height).min(106.);
        let side = unit * 0.81;
        let font_size = (unit * if layout == Layout::Split { 0.52 } else { 0.43 }).clamp(14., 43.);
        let path = self.data.stickers.get(&date);
        let label = format!(
            "{}{}{}",
            date.format("%A, %B %-d, %Y"),
            if today { ", today" } else { "" },
            if count > 0 {
                format!(", {count} events")
            } else {
                String::new()
            }
        );
        self.button(
            ("date", date.num_days_from_ce() as u32),
            label,
            p.ink,
            Action::Date(date),
            cx,
        )
        .aria_selected(selected)
        .tab_stop(selected && self.sheet.is_none())
        .w(px(width - 2.))
        .h(px(height - 2.))
        .relative()
        .on_mouse_down(
            MouseButton::Right,
            cx.listener(move |this, _, window, cx| {
                this.act(Action::Open(Sheet::Stickers(Some(date))), window, cx);
                cx.stop_propagation();
            }),
        )
        .child(
            center()
                .relative()
                .size(px(side))
                .when(mark, |tile| {
                    tile.child(today_mark(layout, p.today_fill, side))
                })
                .when(!mark && weekend && layout == Layout::Postcard, |tile| {
                    tile.bg(p.weekend.opacity(0.135)).rounded(px(side * 0.22))
                })
                .when(ring, |tile| {
                    tile.child(
                        div()
                            .absolute()
                            .size_full()
                            .rounded(px(if layout == Layout::Postcard {
                                side * 0.22
                            } else {
                                side * 0.5
                            }))
                            .border_1()
                            .border_color(p.accent.opacity(0.83)),
                    )
                })
                .child(text(date.day().to_string(), font_size).text_color(color))
                .when(count > 0, |tile| {
                    tile.child(event_mark(count, layout, color, side))
                })
                .when_some(path, |v, asset| {
                    v.child(
                        div()
                            .absolute()
                            .right(px(-unit * 0.10))
                            .top(px(-unit * 0.11))
                            .child(sticker(asset, unit * 0.44)),
                    )
                }),
        )
    }
}
