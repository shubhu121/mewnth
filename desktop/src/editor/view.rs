use super::{Control, Control::*, EventEditor, Field, Field::*};
use gpui::{
    Context, CursorStyle, Div, ElementInputHandler, FontWeight, Hsla, MouseButton, ObjectFit, Role,
    Toggled, Window, canvas, div, img, prelude::*, px, rgb, rgba,
};

const PAPER: u32 = 0xfffbf0;
const INK: u32 = 0x382e29;
const MUTED: u32 = 0x706454;
const RULE: u32 = 0xd9cebb;
const RED: u32 = 0xa52832;

fn row() -> Div {
    div().flex().items_center().gap(px(8.))
}

fn column() -> Div {
    div().flex().flex_col().gap(px(5.)).min_w_0()
}

fn label(text: &'static str) -> Div {
    div()
        .text_size(px(14.))
        .font_weight(FontWeight::SEMIBOLD)
        .child(text)
}

impl EventEditor {
    fn field(&self, field: Field, cx: &mut Context<Self>) -> impl IntoElement {
        let (name, hint) = match field {
            Title => ("Title", "What’s happening?"),
            Date => ("Date", "YYYY-MM-DD"),
            Start => ("Start", "09:00"),
            End => ("End", "10:00"),
        };
        let active = self.active == Input(field);
        let invalid = self.error.is_some_and(|(bad, _)| bad == field);
        let accent = self.theme.accent;
        let view = cx.entity();
        div()
            .id(name)
            .role(Role::TextInput)
            .aria_label(name)
            .aria_value(self.form.line(field).text.clone())
            .flex_1()
            .min_w_0()
            .h(px(if field == Title { 46. } else { 40. }))
            .flex()
            .items_center()
            .px(px(10.))
            .bg(rgb(0xfffefa))
            .rounded(px(10.))
            .border_color(rgb(RULE))
            .border_1()
            .when(active, |el| el.border_2().border_color(accent).px(px(9.)))
            .when(invalid, |el| el.border_color(rgb(RED)))
            .when(!active && !invalid, |el| {
                el.hover(move |s| s.border_color(accent.opacity(0.7)))
            })
            .cursor(CursorStyle::IBeam)
            .text_size(px(if field == Title { 18. } else { 16. }))
            .on_mouse_down(
                MouseButton::Left,
                cx.listener(move |this, event, window, cx| {
                    this.mouse_down(field, event, window, cx);
                }),
            )
            .child(
                div().w_full().overflow_hidden().child(
                    canvas(
                        |_, _, _| (),
                        move |bounds, _, window, cx| {
                            view.update(cx, |this, cx| {
                                let focused = active && this.focus.is_focused(window);
                                if focused {
                                    window.handle_input(
                                        &this.focus,
                                        ElementInputHandler::new(bounds, cx.entity()),
                                        cx,
                                    );
                                }
                                this.form.line_mut(field).paint(
                                    bounds,
                                    hint,
                                    focused.then_some(accent),
                                    window,
                                    cx,
                                );
                            });
                        },
                    )
                    .w_full()
                    .h(px(24.)),
                ),
            )
    }

    fn day_button(&self, next: bool, cx: &mut Context<Self>) -> impl IntoElement {
        let accent = self.theme.accent;
        let name = if next { "Next day" } else { "Previous day" };
        div()
            .id(name)
            .role(Role::Button)
            .aria_label(name)
            .flex()
            .items_center()
            .justify_center()
            .w(px(28.))
            .h(px(38.))
            .rounded(px(8.))
            .text_color(accent)
            .text_size(px(24.))
            .cursor_pointer()
            .hover(move |s| s.bg(accent.opacity(0.12)))
            .on_click(cx.listener(move |this, _, window, cx| this.step(Date, next, window, cx)))
            .child(if next { "›" } else { "‹" })
    }

    fn toggle(&self, cx: &mut Context<Self>) -> impl IntoElement {
        let accent = self.theme.accent;
        let on = self.form.all_day;
        row()
            .id("all-day")
            .role(Role::Switch)
            .aria_label("All day")
            .aria_toggled(Toggled::from(on))
            .flex_none()
            .h(px(40.))
            .px(px(5.))
            .rounded(px(10.))
            .border_2()
            .border_color(rgba(0))
            .when(self.active == AllDay, |el| el.border_color(accent))
            .cursor_pointer()
            .hover(move |s| s.bg(accent.opacity(0.08)))
            .on_click(cx.listener(|this, _, window, cx| this.activate(AllDay, window, cx)))
            .child(label("All day"))
            .child(
                div()
                    .flex()
                    .items_center()
                    .w(px(38.))
                    .h(px(22.))
                    .p(px(3.))
                    .rounded_full()
                    .bg(rgb(0x928979))
                    .when(on, |el| el.justify_end().bg(accent))
                    .child(div().size(px(16.)).rounded_full().bg(rgb(0xffffff))),
            )
    }

    fn button(
        &self,
        target: Control,
        label: &'static str,
        cx: &mut Context<Self>,
    ) -> impl IntoElement {
        let ink: Hsla = if matches!(target, Confirm | Delete) {
            rgb(RED).into()
        } else {
            self.theme.accent
        };
        let solid = matches!(target, Save | Confirm);
        div()
            .id(label)
            .role(Role::Button)
            .aria_label(label)
            .h(px(40.))
            .px(px(12.))
            .flex()
            .items_center()
            .justify_center()
            .rounded(px(11.))
            .cursor_pointer()
            .text_size(px(15.))
            .font_weight(FontWeight::SEMIBOLD)
            .text_color(ink)
            .border_2()
            .border_color(rgba(0))
            .when(solid, |el| el.bg(ink).text_color(rgb(PAPER)).px(px(20.)))
            .when(self.active == target, |el| {
                el.border_color(if solid { rgb(INK).into() } else { ink })
                    .bg(if solid {
                        ink.blend(rgba(0x00000033).into())
                    } else {
                        ink.opacity(0.1)
                    })
            })
            .hover(move |s| {
                s.bg(if solid {
                    ink.blend(rgba(0x00000025).into())
                } else {
                    ink.opacity(0.12)
                })
            })
            .on_click(cx.listener(move |this, _, window, cx| this.activate(target, window, cx)))
            .child(label)
    }

    fn header(&self) -> Div {
        let heading = if self.confirming() {
            "Delete event?"
        } else if self.form.original.id.is_some() {
            "Edit event"
        } else {
            "New event"
        };
        let date = if self.confirming() {
            Some(self.form.original.date)
        } else {
            self.form.date()
        };
        row()
            .justify_between()
            .child(
                column()
                    .gap_0()
                    .child(
                        div()
                            .id("editor-heading")
                            .role(Role::Heading)
                            .font_family(self.theme.heading_font.clone())
                            .text_color(self.theme.accent)
                            .text_size(px(32.))
                            .line_height(px(38.))
                            .child(heading),
                    )
                    .when_some(date, |el, date| {
                        el.child(
                            div()
                                .text_size(px(15.))
                                .text_color(rgb(MUTED))
                                .child(date.format("%A, %-d %B %Y").to_string()),
                        )
                    }),
            )
            .child(
                img(self.theme.sticker.clone())
                    .size(px(68.))
                    .object_fit(ObjectFit::Contain),
            )
    }

    fn fields(&self, narrow: bool, cx: &mut Context<Self>) -> Div {
        column()
            .gap(px(12.))
            .child(
                column()
                    .child(label("Title"))
                    .child(row().child(self.field(Title, cx))),
            )
            .child(
                column().child(label("Date")).child(
                    row()
                        .child(self.field(Date, cx))
                        .child(
                            row()
                                .gap_0()
                                .child(self.day_button(false, cx))
                                .child(self.day_button(true, cx)),
                        )
                        .when(!narrow, |el| el.child(div().w(px(20.))))
                        .child(self.toggle(cx)),
                ),
            )
            .when(!self.form.all_day, |el| {
                el.child(
                    row()
                        .gap(px(14.))
                        .child(
                            column()
                                .flex_1()
                                .child(label("Start"))
                                .child(row().child(self.field(Start, cx))),
                        )
                        .child(
                            column()
                                .flex_1()
                                .child(label("End"))
                                .child(row().child(self.field(End, cx))),
                        ),
                )
            })
            .when_some(self.error, |el, (_, message)| {
                el.child(
                    div()
                        .id("editor-error")
                        .role(Role::Alert)
                        .text_size(px(14.))
                        .text_color(rgb(RED))
                        .child(message),
                )
            })
            .when(!self.form.all_day && self.error.is_none(), |el| {
                el.child(
                    div()
                        .text_size(px(13.))
                        .text_color(rgb(MUTED))
                        .child("Local time  ·  Try 9:30 or 2pm"),
                )
            })
            .child(
                row()
                    .pt(px(14.))
                    .border_t_1()
                    .border_dashed()
                    .border_color(rgb(RULE))
                    .when(self.form.original.id.is_some(), |el| {
                        el.child(self.button(Delete, "Delete", cx))
                    })
                    .child(div().flex_1())
                    .child(self.button(Cancel, "Cancel", cx))
                    .child(self.button(Save, "Save", cx)),
            )
    }
}

impl Render for EventEditor {
    fn render(&mut self, window: &mut Window, cx: &mut Context<Self>) -> impl IntoElement {
        let narrow = window.viewport_size().width < px(430.);
        let body = if self.confirming() {
            column()
                .gap(px(20.))
                .child(div().truncate().child(self.form.original.title.clone()))
                .child(
                    row()
                        .justify_end()
                        .child(self.button(Keep, "Keep event", cx))
                        .child(self.button(Confirm, "Delete", cx)),
                )
        } else {
            self.fields(narrow, cx)
        };
        div()
            .id("event-editor")
            .role(Role::Dialog)
            .aria_label("Event editor")
            .absolute()
            .inset_0()
            .size_full()
            .occlude()
            .track_focus(&self.focus)
            .key_context("EventEditor")
            .on_key_down(cx.listener(Self::key_down))
            .on_mouse_move(cx.listener(Self::mouse_move))
            .on_mouse_up(
                MouseButton::Left,
                cx.listener(|this, _, _, _| this.dragging = false),
            )
            .on_mouse_up_out(
                MouseButton::Left,
                cx.listener(|this, _, _, _| this.dragging = false),
            )
            .flex()
            .items_center()
            .justify_center()
            .p(px(12.))
            .bg(rgba(0x211b3380))
            .text_size(px(16.))
            .text_color(rgb(INK))
            .child(
                div()
                    .id("event-paper")
                    .w_full()
                    .max_w(px(436.))
                    .max_h_full()
                    .overflow_y_scroll()
                    .rounded(px(20.))
                    .bg(rgb(PAPER))
                    .shadow_xl()
                    .child(
                        column()
                            .gap(px(14.))
                            .py(px(22.))
                            .px(px(if narrow { 16. } else { 22. }))
                            .child(self.header())
                            .child(body),
                    ),
            )
    }
}
