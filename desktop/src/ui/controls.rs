use chrono::{Datelike, NaiveDate};
use gpui::{
    Animation, AnimationExt, Context, Div, ElementId, Hsla, Role, SharedString, Stateful, div,
    prelude::*, px, rgb, rgba,
};
use std::time::Duration;

use super::print::{
    Icon, art, center, column, first, icon, row, sticker, sticker_name, text, title,
};
use super::{Action, Calendar, Face, Intent, Layout, Sheet, Stamp, Theme};

pub(super) const FOOT: f32 = 68.;

impl Calendar {
    pub(super) fn button(
        &self,
        id: impl Into<ElementId>,
        label: impl Into<SharedString>,
        ink: Hsla,
        action: Action,
        cx: &Context<Self>,
    ) -> Stateful<Div> {
        self.target(id, label, ink, action, cx)
            .hover(move |v| v.bg(ink.opacity(0.09)))
            .active(move |v| v.bg(ink.opacity(0.17)))
    }

    pub(super) fn target(
        &self,
        id: impl Into<ElementId>,
        label: impl Into<SharedString>,
        ink: Hsla,
        action: Action,
        cx: &Context<Self>,
    ) -> Stateful<Div> {
        center()
            .id(id)
            .role(Role::Button)
            .aria_label(label)
            .tab_index(0)
            .tab_stop(self.sheet.is_none())
            .cursor_pointer()
            .border_2()
            .border_color(gpui::transparent_black())
            .rounded(px(12.))
            .focus_visible(move |v| v.border_2().border_color(ink))
            .on_click(cx.listener(move |this, _, window, cx| {
                cx.stop_propagation();
                this.act(action.clone(), window, cx);
            }))
    }

    pub(super) fn footer(&self, width: f32, cx: &Context<Self>) -> Div {
        let p = self.print();
        let ink = p.ink;
        let tight = width < 390.;
        let size = (width * 0.032).clamp(14., 17.);
        let date = self.data.date;
        let nav = |forward| {
            let (name, arrow, delta) = if forward {
                ("Next", Icon::Right, 1)
            } else {
                ("Previous", Icon::Left, -1)
            };
            self.button(
                name,
                format!("{name} {:?}", self.face),
                ink,
                Action::Send(Intent::Step(self.face, delta)),
                cx,
            )
            .rounded_full()
            .size(px(if tight { 33. } else { 40. }))
            .flex_none()
            .border_1()
            .border_color(ink.opacity(0.22))
            .child(icon(arrow, ink, 20.))
        };
        let tool = |label: &'static str, symbol, action| {
            self.button(label, label, ink, action, cx)
                .h(px(42.))
                .px(px(if tight { 3. } else { 7. }))
                .gap(px(6.))
                .when(width >= 518. || (tight && label == "Today"), |v| {
                    v.child(icon(symbol, ink, 19.))
                })
                .when(!tight || label != "Today", |v| v.child(text(label, size)))
        };
        let base = row()
            .justify_between()
            .flex_none()
            .self_center()
            .w(px(width.min(740.)))
            .h(px(FOOT))
            .px(px((width * 0.03).clamp(7., 23.)));
        if let Some(stamp) = &self.stamp {
            return base
                .child(nav(false))
                .child(match stamp {
                    Stamp::Place(path) => row()
                        .gap(px(8.))
                        .child(sticker(path, 34.))
                        .child(text("Pick a date", size)),
                    Stamp::Erase => text("Erase on a date", size),
                })
                .child(
                    self.button("cancel", "Cancel", ink, Action::Back, cx)
                        .p(px(7.))
                        .child(text("Cancel", size)),
                )
                .child(nav(true));
        }
        let today = tool(
            "Today",
            Icon::Today,
            Action::Send(Intent::Focus(self.data.today)),
        );
        let themes = tool("Themes", Icon::Themes, Action::Open(Sheet::Themes));
        let add = self
            .button(
                "add",
                format!("Add event on {date}"),
                p.today_fill,
                self.create(None),
                cx,
            )
            .rounded_full()
            .child(
                center()
                    .h(px(42.))
                    .px(px(if tight { 9. } else { 15. }))
                    .rounded_full()
                    .bg(p.today_fill)
                    .text_color(p.today_ink)
                    .gap(px(5.))
                    .child(icon(Icon::Plus, p.today_ink, 19.))
                    .child(text("Event", size)),
            );
        base.child(nav(false))
            .child(today)
            .map(|v| {
                if self.face == Face::Year {
                    v.child(
                        self.button(
                            "month-view",
                            "Show month",
                            ink,
                            Action::Show(Face::Month),
                            cx,
                        )
                        .p(px(7.))
                        .child(text(date.format("%B").to_string(), size)),
                    )
                } else {
                    v.child(tool("Stickers", Icon::Sticker, self.stickers()))
                        .child(add)
                }
            })
            .child(themes)
            .child(nav(true))
    }

    pub(super) fn sheet(
        &self,
        sheet: Sheet,
        width: f32,
        height: f32,
        cx: &Context<Self>,
    ) -> Stateful<Div> {
        let ink = self.print().dark_ink();
        let (heading, max_width) = match sheet {
            Sheet::Themes => ("Choose a theme".to_owned(), 1150.),
            Sheet::Months => (format!("Months of {}", self.data.date.year()), 510.),
            Sheet::Stickers(target) => (
                target.map_or_else(
                    || "Choose a sticker".to_owned(),
                    |date| date.format("Stickers for %b %-d").to_string(),
                ),
                420.,
            ),
        };
        let panel_width = (width - 28.).min(max_width);
        let content_width = panel_width - 32.;
        let choices = match sheet {
            Sheet::Themes => self.themes(content_width, height, cx),
            Sheet::Months => self.months(content_width, cx),
            Sheet::Stickers(date) => self.sticker_sheet(date, content_width, cx),
        };
        let panel = column()
            .occlude()
            .w(px(panel_width))
            .max_h(px(height - 28.))
            .rounded(px(22.))
            .p(px(16.))
            .bg(rgb(0xfffbf4))
            .text_color(ink)
            .shadow_xl()
            .child(
                row()
                    .flex_none()
                    .justify_between()
                    .pb(px(12.))
                    .pl(px(6.))
                    .child(text(heading, 24.))
                    .child(
                        self.button("dismiss", "Close", ink, Action::Back, cx)
                            .tab_stop(true)
                            .size(px(36.))
                            .child(icon(Icon::Close, ink, 18.)),
                    ),
            )
            .child(
                div()
                    .id("options")
                    .min_h_0()
                    .overflow_y_scroll()
                    .child(choices),
            )
            .with_animation(
                "open",
                Animation::new(Duration::from_millis(125)),
                |v, t| v.relative().top(px(12. * (1. - t).powi(2))),
            );
        center()
            .id("sheet")
            .absolute()
            .inset_0()
            .role(Role::Dialog)
            .child(
                div()
                    .id("dismiss-outside")
                    .absolute()
                    .inset_0()
                    .occlude()
                    .bg(rgba(0x1e142c8c))
                    .on_click(
                        cx.listener(|this, _, window, cx| this.act(Action::Back, window, cx)),
                    ),
            )
            .child(panel)
    }

    fn themes(&self, width: f32, height: f32, cx: &Context<Self>) -> Div {
        let columns = if width >= 740. {
            5
        } else if width >= 485. {
            3
        } else {
            2
        };
        let gap = 8.;
        let card = (width - gap * (columns - 1) as f32) / columns as f32;
        let large = columns == 5 || (columns == 3 && height >= 640.);
        column()
            .gap(px(gap))
            .children(self.themes.chunks(columns).map(|themes| {
                center().gap(px(gap)).children(
                    themes
                        .iter()
                        .map(|theme| self.preview(theme, card, large, cx)),
                )
            }))
    }

    fn preview(&self, theme: &Theme, width: f32, large: bool, cx: &Context<Self>) -> Stateful<Div> {
        let date = self.data.date;
        let p = &theme.months[date.month0() as usize];
        let selected = self.data.theme == theme.id;
        let ink = self.print().dark_ink();
        let inner = width - 14.;
        let cover = column()
            .w(px(inner))
            .overflow_hidden()
            .rounded(px(11.))
            .bg(p.paper)
            .text_color(p.ink)
            .font(theme.grid_font.clone())
            .child(
                art(theme, p, inner, inner * if large { 0.75 } else { 0.53 })
                    .image_cache(self.art_cache.clone()),
            )
            .when(large, |v| {
                v.child(center().h(px(inner * 0.18)).child(
                    text(title(date, theme.layout), inner * 0.112).font(p.title_font.clone()),
                ))
                .child(center().pb(px(7.)).child(self.mini(
                    theme,
                    date,
                    inner * 0.91,
                    inner * 0.7,
                    false,
                )))
            })
            .child(
                center()
                    .h(px(38.))
                    .gap(px(6.))
                    .bg(p.ink.opacity(0.06))
                    .when(selected, |v| v.child(icon(Icon::Check, p.ink, 16.)))
                    .child(text(theme.name.clone(), 17.)),
            );
        self.button(
            theme.id.clone(),
            theme.name.clone(),
            ink,
            Action::Send(Intent::Theme(theme.id.clone())),
            cx,
        )
        .tab_stop(true)
        .aria_selected(selected)
        .w(px(width))
        .flex_none()
        .rounded(px(16.))
        .p(px(5.))
        .when(selected, |v| v.border_color(ink))
        .child(cover)
    }

    fn months(&self, width: f32, cx: &Context<Self>) -> Div {
        let theme = self.theme();
        let date = self.data.date;
        let size = (width / 21.).clamp(14., 19.);
        div()
            .grid()
            .grid_cols(3)
            .gap(px(5.))
            .children((1..=12).map(|month| {
                let p = &theme.months[month as usize - 1];
                let month_name = first(date, month)
                    .format(if width < 390. { "%b" } else { "%B" })
                    .to_string();
                let selected = month == date.month();
                let ink = p.on_light();
                self.button(
                    ("pick", month),
                    month_name.clone(),
                    ink,
                    Action::Month(month),
                    cx,
                )
                .tab_stop(true)
                .aria_selected(selected)
                .h(px(53.))
                .text_color(ink)
                .when(selected, |v| v.border_color(ink).bg(ink.opacity(0.09)))
                .when(theme.layout == Layout::Split, |v| v.rounded_none())
                .child(text(month_name, size))
            }))
    }

    fn sticker_sheet(&self, target: Option<NaiveDate>, width: f32, cx: &Context<Self>) -> Div {
        let ink = self.print().dark_ink();
        let stickers = &self.theme().stickers;
        let current = target.and_then(|d| self.data.stickers.get(&d));
        let size = (width / 4. - 10.).max(42.);
        column()
            .image_cache(gpui::retain_all("sticker-sheet"))
            .child(
                div()
                    .grid()
                    .grid_cols(4)
                    .gap(px(3.))
                    .children(stickers.iter().map(|asset| {
                        let selected = Some(asset) == current;
                        self.button(
                            asset.clone(),
                            sticker_name(asset).to_owned(),
                            ink,
                            Action::Stamp(Stamp::Place(asset.clone())),
                            cx,
                        )
                        .tab_stop(true)
                        .aria_selected(selected)
                        .h(px(size + 6.))
                        .when(selected, |v| v.border_color(ink))
                        .child(sticker(asset, size))
                    })),
            )
            .when(target.is_none() || current.is_some(), |v| {
                let label = if target.is_none() {
                    "Eraser"
                } else {
                    "Remove sticker"
                };
                v.child(
                    self.button("erase", label, ink, Action::Stamp(Stamp::Erase), cx)
                        .tab_stop(true)
                        .mt(px(8.))
                        .h(px(40.))
                        .child(text(label, 17.)),
                )
            })
    }
}
