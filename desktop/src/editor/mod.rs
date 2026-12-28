mod draft;
mod input;
mod view;

pub use draft::EventDraft;
use draft::{Field, Field::*, Form};
use gpui::{
    App, ClipboardItem, Context, EventEmitter, FocusHandle, Focusable, Hsla, ImageSource,
    KeyDownEvent, MouseDownEvent, MouseMoveEvent, SharedString, Window, rgb,
};

pub struct EditorTheme {
    pub accent: Hsla,
    pub heading_font: SharedString,
    pub sticker: ImageSource,
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub enum EditorEvent {
    Save(EventDraft),
    Delete(i64),
    Cancel,
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum Control {
    Input(Field),
    AllDay,
    Delete,
    Cancel,
    Save,
    Keep,
    Confirm,
}

use Control::*;

pub struct EventEditor {
    form: Form,
    theme: EditorTheme,
    focus: FocusHandle,
    active: Control,
    dragging: bool,
    error: Option<(Field, &'static str)>,
}

impl EventEmitter<EditorEvent> for EventEditor {}

impl Focusable for EventEditor {
    fn focus_handle(&self, _: &App) -> FocusHandle {
        self.focus.clone()
    }
}

impl EventEditor {
    pub fn new(
        draft: EventDraft,
        mut theme: EditorTheme,
        window: &mut Window,
        cx: &mut Context<Self>,
    ) -> Self {
        let focus = cx.focus_handle();
        window.focus(&focus, cx);
        if theme.accent.l > 0.65 {
            theme.accent = rgb(0x27213e).into();
        }
        Self {
            form: Form::new(draft),
            theme,
            focus,
            active: Input(Title),
            dragging: false,
            error: None,
        }
    }

    fn confirming(&self) -> bool {
        matches!(self.active, Keep | Confirm)
    }

    fn focus_control(&mut self, target: Control, window: &mut Window, cx: &mut Context<Self>) {
        if self.active != target
            && let Input(field) = self.active
        {
            self.form.finish(field);
        }
        self.active = target;
        self.dragging = false;
        window.notify_text_input_changed(&self.focus);
        cx.notify();
    }

    fn select_field(&mut self, field: Field, window: &mut Window, cx: &mut Context<Self>) {
        self.focus_control(Input(field), window, cx);
        self.form.line_mut(field).select_all();
        window.notify_text_selection_changed(&self.focus);
    }

    fn tab(&mut self, backwards: bool, window: &mut Window, cx: &mut Context<Self>) {
        let mut order = vec![Input(Title), Input(Date), AllDay];
        if !self.form.all_day {
            order.extend([Input(Start), Input(End)]);
        }
        if self.form.original.id.is_some() {
            order.push(Delete);
        }
        order.extend([Cancel, Save]);
        let order = if self.confirming() {
            &[Keep, Confirm]
        } else {
            order.as_slice()
        };
        let index = order.iter().position(|c| *c == self.active).unwrap_or(0);
        let delta = if backwards { order.len() - 1 } else { 1 };
        match order[(index + delta) % order.len()] {
            Input(field) => self.select_field(field, window, cx),
            target => self.focus_control(target, window, cx),
        }
    }

    fn activate(&mut self, target: Control, window: &mut Window, cx: &mut Context<Self>) {
        match target {
            Save | Input(_) => match self.form.validate() {
                Ok(draft) => cx.emit(EditorEvent::Save(draft)),
                Err(error) => {
                    self.error = Some(error);
                    self.select_field(error.0, window, cx);
                }
            },
            Cancel => cx.emit(EditorEvent::Cancel),
            AllDay => {
                self.form.all_day = !self.form.all_day;
                self.error = None;
                self.focus_control(AllDay, window, cx);
            }
            Delete => self.focus_control(Keep, window, cx),
            Keep => self.focus_control(Delete, window, cx),
            Confirm => {
                if let Some(id) = self.form.original.id {
                    cx.emit(EditorEvent::Delete(id));
                }
            }
        }
    }

    fn edited(&mut self, field: Field, window: &mut Window, cx: &mut Context<Self>) {
        self.error = None;
        self.form.edited(field);
        window.notify_text_input_changed(&self.focus);
        cx.notify();
    }

    fn step(&mut self, field: Field, up: bool, window: &mut Window, cx: &mut Context<Self>) {
        self.form.step(field, up);
        self.error = None;
        self.select_field(field, window, cx);
    }

    fn key_down(&mut self, event: &KeyDownEvent, window: &mut Window, cx: &mut Context<Self>) {
        let stroke = &event.keystroke;
        let key = stroke.key.as_str();
        let shift = stroke.modifiers.shift;
        let command = stroke.modifiers.secondary(cx);
        if event.prefer_character_input
            || stroke.modifiers.alt
            || matches!(self.active, Input(field) if self.form.line(field).marked.is_some())
        {
            return;
        }
        match key {
            "tab" => self.tab(shift, window, cx),
            "escape" => self.activate(if self.confirming() { Keep } else { Cancel }, window, cx),
            "s" if command && !self.confirming() => {
                if !event.is_held {
                    self.activate(Save, window, cx);
                }
            }
            "enter" | "space" if key == "enter" || !matches!(self.active, Input(_)) => {
                if !event.is_held {
                    self.activate(self.active, window, cx);
                }
            }
            _ => {
                let Input(field) = self.active else { return };
                let line = self.form.line_mut(field);
                match key {
                    "a" if command => line.select_all(),
                    "c" | "x" if command => {
                        if !line.selected().is_empty() {
                            cx.write_to_clipboard(ClipboardItem::new_string(
                                line.selected().into(),
                            ));
                            if key == "x" {
                                line.replace(None, "", false, None);
                                self.edited(field, window, cx);
                            }
                        }
                    }
                    "v" if command => {
                        if let Some(text) = cx.read_from_clipboard().and_then(|item| item.text()) {
                            line.replace(None, &text, false, None);
                            self.edited(field, window, cx);
                        }
                    }
                    "home" | "end" | "left" | "right" => line.navigate(key, shift, command),
                    "backspace" | "delete" => {
                        line.erase(key == "backspace", command);
                        self.edited(field, window, cx);
                    }
                    "up" | "down" if field != Title => self.step(field, key == "up", window, cx),
                    _ => return,
                }
                window.notify_text_selection_changed(&self.focus);
                cx.notify();
            }
        }
        window.prevent_default();
        cx.stop_propagation();
    }

    fn mouse_down(
        &mut self,
        field: Field,
        event: &MouseDownEvent,
        window: &mut Window,
        cx: &mut Context<Self>,
    ) {
        let extend = self.active == Input(field) && event.modifiers.shift;
        self.focus_control(Input(field), window, cx);
        self.form
            .line_mut(field)
            .point_at(event.position.x, extend, event.click_count);
        self.dragging = event.click_count == 1;
        window.notify_text_selection_changed(&self.focus);
    }

    fn mouse_move(&mut self, event: &MouseMoveEvent, window: &mut Window, cx: &mut Context<Self>) {
        if self.dragging
            && event.dragging()
            && let Input(field) = self.active
        {
            self.form
                .line_mut(field)
                .point_at(event.position.x, true, 1);
            window.notify_text_selection_changed(&self.focus);
            cx.notify();
        }
    }
}
