use super::{Control, EventEditor};
use gpui::{
    App, Bounds, Context, EntityInputHandler, Hsla, Pixels, Point, ShapedLine, TextAlign,
    UTF16Selection, Window, fill, point, px, size,
};
use std::ops::Range;
use unicode_segmentation::UnicodeSegmentation;

struct Layout {
    shaped: ShapedLine,
    bounds: Bounds<Pixels>,
    scroll: Pixels,
}

impl Layout {
    fn x(&self, index: usize) -> Pixels {
        self.bounds.left() - self.scroll + self.shaped.x_for_index(index)
    }

    fn rect(&self, range: Range<usize>) -> Bounds<Pixels> {
        let start = self.x(range.start);
        let end = self.x(range.end);
        Bounds::new(
            point(start.min(end), self.bounds.top()),
            size((end - start).abs().max(px(1.5)), self.bounds.size.height),
        )
    }
}

pub(super) struct Line {
    pub text: String,
    anchor: usize,
    head: usize,
    pub marked: Option<Range<usize>>,
    layout: Option<Layout>,
}

fn byte_range(text: &str, utf16: Range<usize>) -> Range<usize> {
    let byte = |offset| {
        let mut units = 0;
        for (index, c) in text.char_indices() {
            if units >= offset {
                return index;
            }
            units += c.len_utf16();
        }
        text.len()
    };
    byte(utf16.start)..byte(utf16.end.max(utf16.start))
}

fn single_line(text: &str) -> String {
    text.replace("\r\n", " ").replace(
        |c: char| c.is_control() || matches!(c, '\u{2028}' | '\u{2029}'),
        " ",
    )
}

impl Line {
    pub fn new(text: String) -> Self {
        let text = single_line(&text);
        Self {
            anchor: text.len(),
            head: text.len(),
            text,
            marked: None,
            layout: None,
        }
    }

    fn utf16(&self, bytes: Range<usize>) -> Range<usize> {
        self.text[..bytes.start].encode_utf16().count()
            ..self.text[..bytes.end].encode_utf16().count()
    }

    fn selection(&self) -> Range<usize> {
        self.head.min(self.anchor)..self.head.max(self.anchor)
    }

    pub fn selected(&self) -> &str {
        &self.text[self.selection()]
    }

    fn select(&mut self, range: Range<usize>) {
        self.anchor = range.start;
        self.head = range.end;
    }

    pub fn select_all(&mut self) {
        self.select(0..self.text.len());
    }

    fn move_to(&mut self, index: usize, extend: bool) {
        if !extend {
            self.anchor = index;
        }
        self.head = index;
    }

    pub fn navigate(&mut self, key: &str, extend: bool, word: bool) {
        let next = match key {
            "home" => 0,
            "end" => self.text.len(),
            "left" if !extend && self.head != self.anchor => self.selection().start,
            "right" if !extend && self.head != self.anchor => self.selection().end,
            "left" if word => self
                .text
                .unicode_word_indices()
                .rev()
                .find(|(i, _)| *i < self.head)
                .map_or(0, |(i, _)| i),
            "right" if word => self
                .text
                .unicode_word_indices()
                .find(|(i, _)| *i > self.head)
                .map_or(self.text.len(), |(i, _)| i),
            "left" => self
                .text
                .grapheme_indices(true)
                .rev()
                .find(|(i, _)| *i < self.head)
                .map_or(0, |(i, _)| i),
            _ => self
                .text
                .grapheme_indices(true)
                .find(|(i, _)| *i > self.head)
                .map_or(self.text.len(), |(i, _)| i),
        };
        self.move_to(next, extend);
    }

    pub fn erase(&mut self, backward: bool, word: bool) {
        if self.anchor == self.head {
            self.navigate(if backward { "left" } else { "right" }, true, word);
        }
        self.replace(None, "", false, None);
    }

    pub fn replace(
        &mut self,
        range: Option<Range<usize>>,
        text: &str,
        composing: bool,
        selection: Option<Range<usize>>,
    ) {
        let range = range
            .map(|r| byte_range(&self.text, r))
            .or_else(|| self.marked.take())
            .unwrap_or_else(|| self.selection());
        let text = single_line(text);
        let start = range.start;
        let end = start + text.len();
        self.text.replace_range(range, &text);
        self.marked = (composing && start != end).then_some(start..end);
        if let Some(selection) = selection {
            let relative = byte_range(&text, selection);
            self.select(start + relative.start..start + relative.end);
        } else {
            self.move_to(end, false);
        }
    }

    fn index_at(&self, x: Pixels) -> Option<usize> {
        let layout = self.layout.as_ref()?;
        if self.text.is_empty() {
            return Some(0);
        }
        if layout.shaped.text.as_ref() != self.text {
            return None;
        }
        let index = layout
            .shaped
            .closest_index_for_x(x - layout.bounds.left() + layout.scroll);
        if index >= self.text.len() {
            return Some(self.text.len());
        }
        self.text
            .grapheme_indices(true)
            .rev()
            .find(|(i, _)| *i <= index)
            .map(|(i, _)| i)
    }

    pub fn point_at(&mut self, x: Pixels, extend: bool, clicks: usize) {
        let Some(index) = self.index_at(x) else {
            return;
        };
        if clicks >= 3 {
            self.select_all();
        } else if clicks == 2
            && let Some((i, word)) = self
                .text
                .split_word_bound_indices()
                .find(|(i, word)| i + word.len() > index.min(self.text.len().saturating_sub(1)))
        {
            self.select(i..i + word.len());
        } else {
            self.move_to(index, extend);
        }
    }

    pub fn paint(
        &mut self,
        bounds: Bounds<Pixels>,
        placeholder: &'static str,
        accent: Option<Hsla>,
        window: &mut Window,
        cx: &mut App,
    ) {
        let style = window.text_style();
        let empty = self.text.is_empty();
        let text = if empty { placeholder } else { &self.text };
        let mut run = style.to_run(text.len());
        if empty {
            run.color = run.color.opacity(0.58);
        }
        let font_size = style.font_size.to_pixels(window.rem_size());
        let shaped =
            window
                .text_system()
                .shape_line(text.to_owned().into(), font_size, &[run], None);
        let width = (bounds.size.width - px(2.)).max(px(0.));
        let mut scroll = px(0.);
        if accent.is_some() && !empty {
            let caret = shaped.x_for_index(self.head);
            let previous = self.layout.as_ref().map_or(px(0.), |layout| layout.scroll);
            scroll = previous
                .min(caret)
                .max(caret - width)
                .min((shaped.width() - width).max(px(0.)));
        }
        let layout = Layout {
            shaped,
            bounds,
            scroll,
        };
        if let Some(ink) = accent
            && self.head != self.anchor
        {
            window.paint_quad(fill(layout.rect(self.selection()), ink.opacity(0.22)));
        }
        let origin = point(bounds.left() - scroll, bounds.top());
        let _ = layout.shaped.paint(
            origin,
            bounds.size.height,
            TextAlign::Left,
            None,
            window,
            cx,
        );
        if let Some(ink) = accent {
            if let Some(marked) = self.marked.clone() {
                let mut underline = layout.rect(marked);
                underline.origin.y = bounds.bottom() - px(2.);
                underline.size.height = px(1.);
                window.paint_quad(fill(underline, ink));
            }
            if self.head == self.anchor {
                window.paint_quad(fill(layout.rect(self.selection()), ink));
            }
        }
        self.layout = Some(layout);
    }
}

impl EventEditor {
    fn active_line(&self) -> Option<&Line> {
        match self.active {
            Control::Input(field) => Some(self.form.line(field)),
            _ => None,
        }
    }

    fn insert(
        &mut self,
        range: Option<Range<usize>>,
        text: &str,
        composing: bool,
        selection: Option<Range<usize>>,
        window: &mut Window,
        cx: &mut Context<Self>,
    ) {
        if let Control::Input(field) = self.active {
            self.form
                .line_mut(field)
                .replace(range, text, composing, selection);
            self.edited(field, window, cx);
        }
    }
}

impl EntityInputHandler for EventEditor {
    fn accepts_text_input(&self, _: &mut Window, _: &mut Context<Self>) -> bool {
        self.active_line().is_some()
    }

    fn text_for_range(
        &mut self,
        range: Range<usize>,
        actual: &mut Option<Range<usize>>,
        _: &mut Window,
        _: &mut Context<Self>,
    ) -> Option<String> {
        let line = self.active_line()?;
        let bytes = byte_range(&line.text, range);
        *actual = Some(line.utf16(bytes.clone()));
        Some(line.text[bytes].into())
    }

    fn text_length_utf16(&mut self, _: &mut Window, _: &mut Context<Self>) -> Option<usize> {
        Some(self.active_line()?.text.encode_utf16().count())
    }

    fn selected_text_range(
        &mut self,
        _: bool,
        _: &mut Window,
        _: &mut Context<Self>,
    ) -> Option<UTF16Selection> {
        let line = self.active_line()?;
        Some(UTF16Selection {
            range: line.utf16(line.selection()),
            reversed: line.head < line.anchor,
        })
    }

    fn set_selected_text_range(
        &mut self,
        range: Range<usize>,
        window: &mut Window,
        cx: &mut Context<Self>,
    ) {
        if let Control::Input(field) = self.active {
            let line = self.form.line_mut(field);
            line.select(byte_range(&line.text, range));
            window.notify_text_selection_changed(&self.focus);
            cx.notify();
        }
    }

    fn marked_text_range(&self, _: &mut Window, _: &mut Context<Self>) -> Option<Range<usize>> {
        let line = self.active_line()?;
        Some(line.utf16(line.marked.clone()?))
    }

    fn unmark_text(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        if let Control::Input(field) = self.active {
            self.form.line_mut(field).marked = None;
            window.notify_text_input_changed(&self.focus);
            cx.notify();
        }
    }

    fn replace_text_in_range(
        &mut self,
        range: Option<Range<usize>>,
        text: &str,
        window: &mut Window,
        cx: &mut Context<Self>,
    ) {
        self.insert(range, text, false, None, window, cx);
    }

    fn replace_and_mark_text_in_range(
        &mut self,
        range: Option<Range<usize>>,
        text: &str,
        selection: Option<Range<usize>>,
        window: &mut Window,
        cx: &mut Context<Self>,
    ) {
        self.insert(range, text, true, selection, window, cx);
    }

    fn bounds_for_range(
        &mut self,
        range: Range<usize>,
        _: Bounds<Pixels>,
        _: &mut Window,
        _: &mut Context<Self>,
    ) -> Option<Bounds<Pixels>> {
        let line = self.active_line()?;
        Some(line.layout.as_ref()?.rect(byte_range(&line.text, range)))
    }

    fn selection_bounds_for_range(
        &mut self,
        range: Range<usize>,
        bounds: Bounds<Pixels>,
        window: &mut Window,
        cx: &mut Context<Self>,
    ) -> Vec<Bounds<Pixels>> {
        self.bounds_for_range(range, bounds, window, cx)
            .into_iter()
            .collect()
    }

    fn character_index_for_point(
        &mut self,
        point: Point<Pixels>,
        _: &mut Window,
        _: &mut Context<Self>,
    ) -> Option<usize> {
        let line = self.active_line()?;
        line.layout.as_ref()?.bounds.localize(&point)?;
        Some(line.text[..line.index_at(point.x)?].encode_utf16().count())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn arrows_and_erase_respect_grapheme_clusters_and_reversed_selections() {
        let mut line = Line::new("a 👩🏽‍💻e\u{301}".into());
        line.navigate("left", true, false);
        assert_eq!(line.selected(), "e\u{301}");
        line.navigate("left", true, false);
        assert_eq!(line.selected(), "👩🏽‍💻e\u{301}");
        line.navigate("left", false, false);
        line.erase(false, false);
        assert_eq!(line.text, "a e\u{301}");
        line.navigate("end", false, false);
        line.erase(true, false);
        assert_eq!(line.text, "a ");
    }

    #[test]
    fn native_offsets_are_utf16_and_marked_selection_is_relative() {
        let mut line = Line::new("🦋 tea".into());
        line.replace(Some(3..6), "🌿日", true, Some(2..3));
        assert_eq!(line.text, "🦋 🌿日");
        assert_eq!(line.selected(), "日");
        assert_eq!(line.utf16(line.selection()), 5..6);
        line.replace(None, "お茶", false, None);
        assert_eq!(line.text, "🦋 お茶");
        assert!(line.marked.is_none());
        assert_eq!(line.utf16(line.selection()), 5..5);
        assert_eq!(&line.text[byte_range(&line.text, 1..usize::MAX)], " お茶");
    }

    #[test]
    fn replace_word_keeps_spaces_and_flattens_multiline_clipboard_text() {
        let mut line = Line::new("Afternoon tea".into());
        line.navigate("left", true, true);
        assert_eq!(line.selected(), "tea");
        line.replace(None, "café\r\nwith  Zoë\t☕", false, None);
        assert_eq!(line.text, "Afternoon café with  Zoë ☕");
        line.select_all();
        line.replace(None, "予定", false, None);
        assert_eq!(line.text, "予定");
    }
}
