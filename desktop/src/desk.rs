use crate::{
    calendar::{snapshot, themes, visible_bounds},
    database::Database,
    editor::{EditorEvent, EditorTheme, EventDraft, EventEditor},
    ui::{Calendar, Face, Intent},
};
use chrono::{Datelike, Local, Timelike};
use desk_core::{Agenda, DateCursor, Event, NaiveDate, Period, Sticker, Store};
use gpui::{
    Context, Entity, Role, Subscription, Task, Window, div, image_cache, prelude::*, px,
    retain_all, rgb, rgba,
};
use std::time::Duration;

struct Editing {
    view: Entity<EventEditor>,
    _subscription: Subscription,
    original: Option<Event>,
}

enum Change {
    Theme(&'static str),
    Sticker(NaiveDate, Option<Sticker>),
    Save(Option<Event>, desk_core::EventDraft),
    Delete(Event),
}

impl Change {
    fn apply(self, store: &mut Store) -> desk_core::Result<Option<(NaiveDate, i64)>> {
        match self {
            Self::Theme(id) => store.set_theme(id)?,
            Self::Sticker(date, sticker) => store.set_sticker(date, sticker.as_ref())?,
            Self::Delete(event) => store.edit_event(&event, None)?,
            Self::Save(original, draft) => {
                let id = if let Some(event) = original {
                    store.edit_event(&event, Some(&draft))?;
                    event.id
                } else {
                    store.save_event(None, &draft)?
                };
                return Ok(Some((draft.start, id)));
            }
        }
        Ok(None)
    }
}

pub struct Desk {
    db: Database,
    calendar: Entity<Calendar>,
    cursor: DateCursor,
    agenda: Option<Agenda>,
    load: Option<Task<()>>,
    editor: Option<Editing>,
    saving: bool,
    error: Option<String>,
}

impl Desk {
    pub fn new(db: Database, window: &mut Window, cx: &mut Context<Self>) -> Self {
        let date = desk_core::today();
        let calendar = cx.new(|cx| Calendar::new(themes(), snapshot(date, None), window, cx));
        cx.subscribe_in(&calendar, window, |desk, _, intent, window, cx| {
            desk.act(intent, window, cx);
        })
        .detach();
        cx.spawn(async move |this, cx| {
            loop {
                let until_next_minute = 60 - Local::now().second();
                cx.background_executor()
                    .timer(Duration::from_secs(until_next_minute.into()))
                    .await;
                if this.update(cx, |desk, cx| desk.refresh(cx)).is_err() {
                    break;
                }
            }
        })
        .detach();
        let mut desk = Self {
            db,
            calendar,
            cursor: DateCursor::new(date),
            agenda: None,
            load: None,
            editor: None,
            saving: false,
            error: None,
        };
        desk.reload(None, cx);
        desk
    }

    fn refresh(&self, cx: &mut Context<Self>) {
        let data = snapshot(self.cursor.focus(), self.agenda.as_ref());
        self.calendar.update(cx, |view, cx| view.replace(data, cx));
    }

    fn reload(&mut self, saved: Option<(NaiveDate, i64)>, cx: &mut Context<Self>) {
        let (first, last) = visible_bounds(self.cursor.focus());
        let read = self.db.submit(move |store| store.load(first, last));
        self.load = Some(cx.spawn(async move |this, cx| {
            let result = read.await;
            let _ = this.update(cx, |desk, cx| {
                match result {
                    Ok(agenda) => {
                        desk.agenda = Some(agenda);
                        desk.refresh(cx);
                        if let Some((day, id)) = saved
                            && day == desk.cursor.focus()
                        {
                            desk.calendar
                                .update(cx, |view, cx| view.reveal_saved(id, cx));
                        }
                    }
                    Err(error) => desk.error = Some(format!("Could not read calendar: {error}")),
                }
                cx.notify();
            });
        }));
    }

    fn act(&mut self, intent: &Intent, window: &mut Window, cx: &mut Context<Self>) {
        if self.editor.is_some() {
            return;
        }
        let previous = self.cursor.focus();
        match intent {
            Intent::Focus(date) => self.cursor.select(*date),
            Intent::Step(face, count) => {
                let period = match face {
                    Face::Day => Period::Day,
                    Face::Month => Period::Month,
                    Face::Year => Period::Year,
                };
                self.cursor.shift(period, *count);
            }
            Intent::Theme(id) => {
                if let Some(theme) = desk_art::theme(id) {
                    self.commit(Change::Theme(theme.id), window, cx);
                }
            }
            Intent::Sticker { date, asset } => {
                let day = *date;
                let sticker = match asset {
                    Some(key) => {
                        let Some(image) = desk_art::sticker(key) else {
                            return;
                        };
                        Some(Sticker {
                            image: image.into(),
                            tilt: 0.,
                        })
                    }
                    None => None,
                };
                self.commit(Change::Sticker(day, sticker), window, cx);
            }
            Intent::NewEvent { date, minute } => {
                self.open_editor(EventDraft::at(*date, *minute), None, window, cx);
            }
            Intent::EditEvent(id) => {
                if let Some(event) = self
                    .agenda
                    .as_ref()
                    .and_then(|agenda| agenda.events.iter().find(|event| event.id == *id))
                {
                    let draft = &event.draft;
                    if draft.start != draft.end {
                        self.error = Some("Only single-day events can be edited.".into());
                        cx.notify();
                        return;
                    }
                    self.open_editor(
                        EventDraft {
                            id: Some(event.id),
                            date: draft.start,
                            title: draft.title.clone(),
                            minutes: draft.minutes,
                        },
                        Some(event.clone()),
                        window,
                        cx,
                    );
                }
            }
        }
        let date = self.cursor.focus();
        if date != previous {
            self.refresh(cx);
            if date.month0() != previous.month0() || date.year() != previous.year() {
                self.reload(None, cx);
            }
        }
    }

    fn open_editor(
        &mut self,
        draft: EventDraft,
        original: Option<Event>,
        window: &mut Window,
        cx: &mut Context<Self>,
    ) {
        let theme = self
            .agenda
            .as_ref()
            .and_then(|agenda| desk_art::theme(&agenda.theme))
            .unwrap_or(&desk_art::THEMES[0]);
        let month = &theme.months[draft.date.month0() as usize];
        let style = EditorTheme {
            heading_font: theme.title_for(month, "New event").family.into(),
            accent: rgb(month.accent).into(),
            sticker: theme.stickers[draft.date.month0() as usize].into(),
        };
        let view = cx.new(|cx| EventEditor::new(draft, style, window, cx));
        let subscription = cx.subscribe_in(&view, window, |desk, _, event, window, cx| {
            desk.edit(event, window, cx);
        });
        self.editor = Some(Editing {
            view,
            _subscription: subscription,
            original,
        });
        cx.notify();
    }

    fn close_editor(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        self.editor = None;
        cx.focus_view(&self.calendar, window);
        cx.notify();
    }

    fn edit(&mut self, event: &EditorEvent, window: &mut Window, cx: &mut Context<Self>) {
        let Some(editor) = &self.editor else { return };
        if self.saving {
            return;
        }
        match event {
            EditorEvent::Cancel => self.close_editor(window, cx),
            EditorEvent::Delete(id) => {
                if let Some(original) = &editor.original
                    && original.id == *id
                {
                    self.commit(Change::Delete(original.clone()), window, cx);
                }
            }
            EditorEvent::Save(event) => {
                let draft = desk_core::EventDraft {
                    title: event.title.clone(),
                    note: editor
                        .original
                        .as_ref()
                        .map(|e| e.draft.note.clone())
                        .unwrap_or_default(),
                    start: event.date,
                    end: event.date,
                    minutes: event.minutes,
                };
                self.commit(Change::Save(editor.original.clone(), draft), window, cx);
            }
        }
    }

    fn commit(&mut self, change: Change, window: &mut Window, cx: &mut Context<Self>) {
        self.error = None;
        let editing = matches!(change, Change::Save(..) | Change::Delete(_));
        if editing {
            self.saving = true;
            window.blur(cx);
        }
        cx.notify();
        let result = self.db.submit(move |store| change.apply(store));
        cx.spawn_in(window, async move |this, cx| {
            let saved = result.await;
            let _ = this.update_in(cx, |desk, window, cx| {
                if editing {
                    desk.saving = false;
                }
                match saved {
                    Ok(saved) => {
                        if let Some((date, _)) = saved {
                            desk.cursor.select(date);
                        }
                        if editing {
                            desk.close_editor(window, cx);
                        }
                        desk.reload(saved, cx);
                    }
                    Err(error) => {
                        if matches!(
                            error,
                            desk_core::Error::ChangedEvent | desk_core::Error::MissingEvent(_)
                        ) {
                            desk.reload(None, cx);
                        }
                        if let Some(editor) = &desk.editor {
                            cx.focus_view(&editor.view, window);
                        }
                        desk.error = Some(format!("Could not save: {error}"));
                    }
                }
                cx.notify();
            });
        })
        .detach();
    }
}

impl Render for Desk {
    fn render(&mut self, _: &mut Window, cx: &mut Context<Self>) -> impl IntoElement {
        div()
            .relative()
            .size_full()
            .child(self.calendar.clone())
            .when_some(self.editor.as_ref(), |root, editor| {
                root.child(
                    image_cache(retain_all("editor-art"))
                        .absolute()
                        .inset_0()
                        .size_full()
                        .child(editor.view.clone()),
                )
            })
            .when(self.saving, |root| {
                root.child(div().absolute().inset_0().occlude().bg(rgba(0x211b331c)))
            })
            .when_some(self.error.clone(), |root, message| {
                root.child(
                    div()
                        .id("storage-error")
                        .role(Role::Alert)
                        .absolute()
                        .top(px(8.))
                        .left(px(8.))
                        .right(px(8.))
                        .occlude()
                        .cursor_pointer()
                        .px(px(14.))
                        .py(px(8.))
                        .rounded(px(9.))
                        .bg(rgb(0x852230))
                        .text_color(rgb(0xfffdf4))
                        .text_size(px(15.))
                        .child(format!("{message}  ·  Reload"))
                        .on_click(cx.listener(|desk, _, _, cx| {
                            desk.error = None;
                            desk.reload(None, cx);
                            cx.notify();
                        })),
                )
            })
    }
}
