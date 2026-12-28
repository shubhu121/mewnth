mod controls;
mod day;
mod month;
mod print;
mod year;

use std::collections::BTreeMap;
use std::ops::Range;
use std::time::{Duration, Instant};

use chrono::{Datelike, NaiveDate, Weekday};
use desk_art::Layout;
use gpui::{
    Animation, AnimationExt, App, Context, Div, Entity, EventEmitter, FocusHandle, Focusable, Font,
    Hsla, KeyDownEvent, Point, Resource, RetainAllImageCache, ScrollEvent, ScrollHandle,
    SharedString, Window, div, ease_out_quint, point, prelude::*, px, retain_all,
};

pub struct Print {
    pub art: SharedString,
    pub back: Option<SharedString>,
    pub title_font: Font,
    pub paper: Hsla,
    pub backdrop: Hsla,
    pub ink: Hsla,
    pub accent: Hsla,
    pub weekend: Hsla,
    pub today_fill: Hsla,
    pub today_ink: Hsla,
}

pub struct Theme {
    pub id: SharedString,
    pub name: SharedString,
    pub layout: Layout,
    pub grid_font: Font,
    pub months: [Print; 12],
    pub stickers: Vec<SharedString>,
}

pub struct Event {
    pub id: i64,
    pub title: SharedString,
    pub minutes: Option<Range<u16>>,
}

pub struct CalendarData {
    pub date: NaiveDate,
    pub today: NaiveDate,
    pub now_minute: u16,
    pub week_start: Weekday,
    pub theme: SharedString,
    pub stickers: BTreeMap<NaiveDate, SharedString>,
    pub events: BTreeMap<NaiveDate, Vec<Event>>,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Face {
    Day,
    Month,
    Year,
}

#[derive(Clone, Debug)]
pub enum Intent {
    Focus(NaiveDate),
    Step(Face, i32),
    Theme(SharedString),
    Sticker {
        date: NaiveDate,
        asset: Option<SharedString>,
    },
    NewEvent {
        date: NaiveDate,
        minute: Option<u16>,
    },
    EditEvent(i64),
}

#[derive(Clone, Copy)]
enum Sheet {
    Months,
    Themes,
    Stickers(Option<NaiveDate>),
}

#[derive(Clone)]
enum Stamp {
    Place(SharedString),
    Erase,
}

impl Stamp {
    fn asset(self) -> Option<SharedString> {
        match self {
            Self::Place(asset) => Some(asset),
            Self::Erase => None,
        }
    }
}

#[derive(Clone)]
enum Action {
    Show(Face),
    Open(Sheet),
    Back,
    Date(NaiveDate),
    Month(u32),
    Stamp(Stamp),
    Send(Intent),
}

struct Swipe {
    pixels: f32,
    last: Instant,
    committed: bool,
}

pub struct Calendar {
    themes: Vec<Theme>,
    data: CalendarData,
    face: Face,
    sheet: Option<Sheet>,
    stamp: Option<Stamp>,
    art_cache: Entity<RetainAllImageCache>,
    warmed: Vec<SharedString>,
    focus: FocusHandle,
    scroll: ScrollHandle,
    rail: ScrollHandle,
    event_focus: Vec<FocusHandle>,
    reveal_event: Option<usize>,
    reveal_date: bool,
    turn: usize,
    turning: Option<(Instant, CalendarData)>,
    direction: f32,
    swipe: Option<Swipe>,
    drag: Option<Point<gpui::Pixels>>,
}

impl EventEmitter<Intent> for Calendar {}

impl Focusable for Calendar {
    fn focus_handle(&self, _: &App) -> FocusHandle {
        self.focus.clone()
    }
}

impl Calendar {
    pub fn new(
        themes: Vec<Theme>,
        data: CalendarData,
        window: &mut Window,
        cx: &mut Context<Self>,
    ) -> Self {
        assert!(!themes.is_empty(), "Mewnth requires a theme");
        let focus = cx.focus_handle();
        window.focus(&focus, cx);
        Self {
            themes,
            data,
            focus,
            face: Face::Month,
            sheet: None,
            stamp: None,
            art_cache: RetainAllImageCache::new(cx),
            warmed: Vec::new(),
            scroll: ScrollHandle::new(),
            rail: ScrollHandle::new(),
            event_focus: Vec::new(),
            reveal_event: None,
            reveal_date: false,
            turn: 0,
            turning: None,
            direction: 0.,
            swipe: None,
            drag: None,
        }
    }

    pub fn replace(&mut self, data: CalendarData, cx: &mut Context<Self>) {
        let old = self.data.date;
        let new = data.date;
        if old != new {
            self.rail = ScrollHandle::new();
            self.reveal_date = true;
            if old.year() != new.year()
                || (self.face == Face::Month && old.month() != new.month())
                || self.face == Face::Day
            {
                self.turn += 1;
                self.direction = if new > old { 1. } else { -1. };
            }
        }
        let changed_theme = self.data.theme != data.theme;
        let previous = std::mem::replace(&mut self.data, data);
        if changed_theme {
            self.turning = None;
        } else if self.face == Face::Month
            && (old.year(), old.month()) != (new.year(), new.month())
            && !cx.reduce_motion()
        {
            self.turning = Some((Instant::now(), previous));
            self.direction = 0.;
        }
        cx.notify();
    }

    fn theme(&self) -> &Theme {
        self.themes
            .iter()
            .find(|t| t.id == self.data.theme)
            .unwrap_or(&self.themes[0])
    }

    fn print(&self) -> &Print {
        &self.theme().months[self.data.date.month0() as usize]
    }

    fn prepare_art(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let index = self.data.date.month0() as usize;
        let months = &self.theme().months;
        let mut paths = vec![
            months[index].art.clone(),
            months[(index + 1) % 12].art.clone(),
            months[(index + 11) % 12].art.clone(),
        ];
        if let Some((_, previous)) = &self.turning {
            let old = &months[previous.date.month0() as usize];
            if !paths.contains(&old.art) {
                paths.push(old.art.clone());
            }
            paths.extend(old.back.clone());
        }
        if matches!(self.sheet, Some(Sheet::Themes)) {
            paths.extend(
                self.themes
                    .iter()
                    .filter(|t| t.id != self.data.theme)
                    .map(|t| t.months[index].art.clone()),
            );
        }
        if self.warmed == paths {
            return;
        }
        self.art_cache.update(cx, |cache, cx| {
            for old in self.warmed.iter().filter(|p| !paths.contains(p)) {
                cache.remove(&Resource::Embedded(old.clone()), window, cx);
            }
            for new in paths.iter().filter(|p| !self.warmed.contains(p)) {
                cache.load(&Resource::Embedded(new.clone()), window, cx);
            }
        });
        self.warmed = paths;
    }

    fn show(&mut self, face: Face) {
        if self.face != face {
            self.direction = if face == Face::Day || self.face == Face::Year {
                1.
            } else {
                -1.
            };
            self.turn += 1;
            self.scroll = ScrollHandle::new();
            self.reveal_date = true;
        }
        self.face = face;
        self.stamp = None;
        self.sheet = None;
    }

    fn stickers(&self) -> Action {
        Action::Open(Sheet::Stickers(
            (self.face == Face::Day).then_some(self.data.date),
        ))
    }

    fn create(&self, minute: Option<u16>) -> Action {
        Action::Send(Intent::NewEvent {
            date: self.data.date,
            minute,
        })
    }

    fn act(&mut self, action: Action, window: &mut Window, cx: &mut Context<Self>) {
        window.focus(&self.focus, cx);
        self.turning = None;
        self.drag = None;
        match action {
            Action::Show(face) => self.show(face),
            Action::Open(sheet) => {
                self.sheet = Some(sheet);
                self.stamp = None;
            }
            Action::Back => {
                if self.sheet.take().is_none() && self.stamp.take().is_none() {
                    self.show(Face::Month);
                }
            }
            Action::Month(month) => {
                let offset = month as i32 - self.data.date.month() as i32;
                self.show(Face::Month);
                if offset != 0 {
                    cx.emit(Intent::Step(Face::Month, offset));
                }
            }
            Action::Date(date) => {
                if let Some(stamp) = self.stamp.take() {
                    cx.emit(Intent::Sticker {
                        date,
                        asset: stamp.asset(),
                    });
                } else {
                    self.show(Face::Day);
                    cx.emit(Intent::Focus(date));
                }
            }
            Action::Stamp(stamp) => {
                if let Some(Sheet::Stickers(Some(date))) = self.sheet.take() {
                    cx.emit(Intent::Sticker {
                        date,
                        asset: stamp.asset(),
                    });
                } else {
                    self.stamp = Some(stamp);
                }
            }
            Action::Send(intent) => {
                self.sheet = None;
                if !matches!(intent, Intent::Step(..) | Intent::Focus(_)) {
                    self.stamp = None;
                }
                cx.emit(intent);
            }
        }
        cx.notify();
    }

    fn key(&mut self, event: &KeyDownEvent, window: &mut Window, cx: &mut Context<Self>) {
        let key = &event.keystroke;
        let mods = key.modifiers;
        if mods.control || mods.platform || mods.alt {
            return;
        }
        let action = match key.key.as_str() {
            "tab" => {
                self.turning = None;
                if mods.shift {
                    window.focus_prev(cx)
                } else {
                    window.focus_next(cx)
                }
                if self.face == Face::Day && self.sheet.is_none() {
                    self.reveal_event = self.event_focus.iter().position(|f| f.is_focused(window));
                    cx.notify();
                }
                cx.stop_propagation();
                return;
            }
            "escape" => Action::Back,
            _ if self.sheet.is_some() => return,
            "left" | "right" | "up" | "down" => {
                let vertical = matches!(key.key.as_str(), "up" | "down");
                let sign = if matches!(key.key.as_str(), "up" | "left") {
                    -1
                } else {
                    1
                };
                match self.face {
                    Face::Year => {
                        let cols = year::columns(window.viewport_size().width.into());
                        Action::Send(Intent::Step(
                            Face::Month,
                            sign * if vertical { cols as i32 } else { 1 },
                        ))
                    }
                    Face::Day if vertical => {
                        let pos = self.scroll.offset();
                        self.scroll
                            .set_offset(point(pos.x, pos.y - px(sign as f32 * day::HOUR)));
                        cx.notify();
                        cx.stop_propagation();
                        return;
                    }
                    _ => Action::Send(Intent::Step(Face::Day, sign * if vertical { 7 } else { 1 })),
                }
            }
            "pageup" => Action::Send(Intent::Step(self.face, -1)),
            "pagedown" => Action::Send(Intent::Step(self.face, 1)),
            "home" | "t" => Action::Send(Intent::Focus(self.data.today)),
            "m" => Action::Show(Face::Month),
            "y" => Action::Show(Face::Year),
            "d" => Action::Show(Face::Day),
            "n" => self.create(None),
            "s" if self.face != Face::Year => self.stickers(),
            "p" => Action::Open(Sheet::Themes),
            "enter" | "space" if self.focus.is_focused(window) => match self.face {
                Face::Year => Action::Show(Face::Month),
                Face::Month => Action::Date(self.data.date),
                Face::Day => self.create(None),
            },
            _ => return,
        };
        self.act(action, window, cx);
        cx.stop_propagation();
    }

    fn wheel(&mut self, event: &ScrollEvent, window: &mut Window, cx: &mut Context<Self>) {
        let delta = event.delta.pixel_delta(px(24.));
        if self.sheet.is_some()
            || delta.x.abs() <= delta.y.abs()
            || event.modifiers.modified()
            || (self.face == Face::Day && self.scroll.max_offset().x > px(0.))
        {
            return;
        }
        let now = Instant::now();
        if self
            .swipe
            .as_ref()
            .is_none_or(|s| now.duration_since(s.last) > Duration::from_millis(175))
        {
            self.swipe = Some(Swipe {
                pixels: 0.,
                last: now,
                committed: false,
            });
        }
        if let Some(swipe) = &mut self.swipe {
            swipe.last = now;
            swipe.pixels += f32::from(delta.x);
            if !swipe.committed && swipe.pixels.abs() >= 54. {
                swipe.committed = true;
                let step = if swipe.pixels < 0. { 1 } else { -1 };
                self.act(Action::Send(Intent::Step(self.face, step)), window, cx);
            }
        }
    }
}

impl Render for Calendar {
    fn render(&mut self, window: &mut Window, cx: &mut Context<Self>) -> impl IntoElement {
        if let Some((started, _)) = &self.turning
            && (self.face != Face::Month
                || started.elapsed() >= month::TURN_TIME
                || cx.reduce_motion())
        {
            self.turning = None;
        }
        self.prepare_art(window, cx);
        let events = if self.face == Face::Day {
            self.data.events.get(&self.data.date).map_or(0, Vec::len)
        } else {
            0
        };
        self.event_focus
            .resize_with(events, || cx.focus_handle().tab_stop(true));
        let viewport = window.viewport_size();
        let width = f32::from(viewport.width).max(320.);
        let height = f32::from(viewport.height).max(412.);
        let page: Div = match self.face {
            Face::Month => self.month_page(width, height, window, cx),
            Face::Day => self.day(width, height, window, cx),
            Face::Year => self.year(width, height, cx),
        };
        self.reveal_date = false;
        self.reveal_event = None;
        let distance = self.direction * (width * 0.12).min(120.);
        let page = page
            .relative()
            .flex_none()
            .w(px(width))
            .h(px(height))
            .with_animation(
                ("turn", self.turn),
                Animation::new(Duration::from_millis(235)).with_easing(ease_out_quint()),
                move |page, progress| page.left(px(distance * (1. - progress))),
            );
        div()
            .image_cache(retain_all(self.theme().id.clone()))
            .id("calendar")
            .track_focus(&self.focus)
            .tab_group()
            .tab_stop(false)
            .relative()
            .size_full()
            .bg(self.print().paper)
            .font(self.theme().grid_font.clone())
            .text_color(self.print().ink)
            .on_key_down(cx.listener(Self::key))
            .on_scroll(cx.listener(Self::wheel))
            .child(
                div()
                    .id("page")
                    .size_full()
                    .overflow_hidden()
                    .when(
                        viewport.width < px(width) || viewport.height < px(height),
                        |v| v.overflow_scroll(),
                    )
                    .child(page),
            )
            .when_some(self.sheet, |root, sheet| {
                root.child(self.sheet(sheet, width, height, cx))
            })
    }
}
