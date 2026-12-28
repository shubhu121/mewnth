use super::{Control, EventEditor};
use gpui::{
    App, Bounds, Context, EntityInputHandler, Hsla, Pixels, Point, ShapedLine, TextAlign,
    UTF16Selection, Window, fill, point, px, size,
};
use std::ops::Range;
use unicode_bidi::{BidiInfo, Level};
use unicode_segmentation::UnicodeSegmentation;

struct Cluster {
    bytes: Range<usize>,
    left: Pixels,
    right: Pixels,
    level: Level,
}

impl Cluster {
    fn visual_order(
        text: &str,
        width: Pixels,
        glyphs: impl Iterator<Item = (usize, Pixels)>,
        base: Option<Level>,
    ) -> Vec<Self> {
        if text.is_ascii() {
            return Vec::new();
        }
        let bidi = BidiInfo::new(text, base);
        if !bidi.has_rtl() {
            return Vec::new();
        }
        let starts: Vec<_> = text.grapheme_indices(true).map(|(i, _)| i).collect();
        let mut clusters: Vec<_> = glyphs
            .filter(|(index, _)| *index < text.len())
            .map(|(index, x)| {
                let start = starts[starts.partition_point(|&byte| byte <= index) - 1];
                Self {
                    bytes: start..text.len(),
                    left: x,
                    right: width,
                    level: bidi.levels[start],
                }
            })
            .collect();
        clusters.sort_by_key(|c| (c.bytes.start, c.left));
        clusters.dedup_by_key(|c| c.bytes.start);
        for i in 1..clusters.len() {
            clusters[i - 1].bytes.end = clusters[i].bytes.start;
        }
        clusters.sort_by_key(|c| c.left);
        for i in 1..clusters.len() {
            clusters[i - 1].right = clusters[i].left;
        }
        let mut cells = Vec::with_capacity(starts.len());
        for cluster in clusters {
            let from = starts.partition_point(|&i| i < cluster.bytes.start);
            let to = starts.partition_point(|&i| i < cluster.bytes.end);
            let count = to - from;
            if count == 1 {
                cells.push(cluster);
                continue;
            }
            let advance = (cluster.right - cluster.left) / count as f32;
            for i in 0..count {
                let logical = if cluster.level.is_rtl() {
                    to - i - 1
                } else {
                    from + i
                };
                let end = starts.get(logical + 1).copied().unwrap_or(text.len());
                cells.push(Self {
                    bytes: starts[logical]..end,
                    left: cluster.left + advance * i as f32,
                    right: if i + 1 == count {
                        cluster.right
                    } else {
                        cluster.left + advance * (i + 1) as f32
                    },
                    level: cluster.level,
                });
            }
        }
        cells
    }

    fn edge(&self, trailing: bool) -> (usize, Pixels) {
        let index = if trailing {
            self.bytes.end
        } else {
            self.bytes.start
        };
        let x = if trailing != self.level.is_rtl() {
            self.right
        } else {
            self.left
        };
        (index, x)
    }
}

#[derive(Clone, Copy)]
struct VisualOrigin {
    index: usize,
    level: Level,
}

struct Layout {
    shaped: ShapedLine,
    bounds: Bounds<Pixels>,
    scroll: Pixels,
    clusters: Vec<Cluster>,
    trailing: bool,
}

impl Layout {
    fn offset(&self, index: usize) -> Pixels {
        self.offset_at(index, self.trailing)
    }

    fn offset_at(&self, index: usize, affinity: bool) -> Pixels {
        for trailing in [affinity, !affinity] {
            for cluster in &self.clusters {
                let (byte, x) = cluster.edge(trailing);
                if byte == index {
                    return x;
                }
            }
        }
        self.shaped.x_for_index(index)
    }

    fn cluster_at(&self, x: Pixels) -> Option<&Cluster> {
        self.clusters
            .iter()
            .find(|c| x < c.right)
            .or_else(|| self.clusters.last())
    }

    fn hit(&self, x: Pixels) -> (usize, bool) {
        let x = x - self.bounds.left() + self.scroll;
        let Some(cluster) = self.cluster_at(x) else {
            return (self.shaped.closest_index_for_x(x), false);
        };
        let trailing = (x > (cluster.left + cluster.right) / 2.) != cluster.level.is_rtl();
        (cluster.edge(trailing).0, trailing)
    }

    fn byte_under(&self, x: Pixels) -> usize {
        let x = x - self.bounds.left() + self.scroll;
        self.cluster_at(x)
            .map(|c| c.bytes.start)
            .or_else(|| self.shaped.index_for_x(x))
            .unwrap_or_else(|| self.shaped.len().saturating_sub(1))
    }

    fn visual_step(
        &self,
        index: usize,
        affinity: bool,
        left: bool,
        origin: Option<VisualOrigin>,
    ) -> (usize, bool, VisualOrigin) {
        let x = self.offset_at(index, affinity);
        let origin = origin.unwrap_or_else(|| VisualOrigin {
            index,
            level: self
                .clusters
                .iter()
                .find(|c| c.edge(affinity) == (index, x))
                .map_or_else(Level::ltr, |c| c.level),
        });
        let boundary = if left {
            self.clusters
                .iter()
                .rev()
                .find(|c| c.left < x)
                .map(|c| c.left)
        } else {
            self.clusters.iter().find(|c| c.right > x).map(|c| c.right)
        };
        let Some(boundary) = boundary else {
            return (index, affinity, origin);
        };
        let (index, trailing) = self
            .clusters
            .iter()
            .filter(|c| c.left == boundary || c.right == boundary)
            .map(|c| {
                let trailing = (boundary == c.left) == c.level.is_rtl();
                (c.edge(trailing).0, trailing, c.level)
            })
            .min_by_key(|(index, _, level)| (*level != origin.level, index.abs_diff(origin.index)))
            .map(|(index, trailing, _)| (index, trailing))
            .expect("boundary belongs to a visual cluster");
        (index, trailing, origin)
    }

    fn collapse(&self, selection: Range<usize>, left: bool) -> Option<(usize, bool, VisualOrigin)> {
        let mut selected = self
            .clusters
            .iter()
            .filter(|c| c.bytes.start < selection.end && c.bytes.end > selection.start);
        let cluster = if left {
            selected.next()?
        } else {
            selected.next_back()?
        };
        let trailing = left == cluster.level.is_rtl();
        let index = cluster.edge(trailing).0;
        Some((
            index,
            trailing,
            VisualOrigin {
                index,
                level: cluster.level,
            },
        ))
    }

    fn rects(&self, range: Range<usize>) -> Vec<Bounds<Pixels>> {
        let rect = |start: Pixels, end: Pixels| {
            Bounds::new(
                point(
                    self.bounds.left() - self.scroll + start.min(end),
                    self.bounds.top(),
                ),
                size((end - start).abs().max(px(1.5)), self.bounds.size.height),
            )
        };
        if range.is_empty() || self.clusters.is_empty() {
            return vec![rect(self.offset(range.start), self.offset(range.end))];
        }
        let mut result: Vec<Bounds<Pixels>> = Vec::new();
        for c in &self.clusters {
            if c.bytes.start < range.end && c.bytes.end > range.start {
                let span = rect(c.left, c.right);
                if let Some(last) = result.last_mut()
                    && span.left() <= last.right()
                {
                    *last = last.union(&span);
                } else {
                    result.push(span);
                }
            }
        }
        result
    }
}

pub(super) struct Line {
    pub text: String,
    anchor: usize,
    head: usize,
    trailing: bool,
    visual_origin: Option<VisualOrigin>,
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
            trailing: true,
            visual_origin: None,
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
        self.trailing = true;
        self.visual_origin = None;
    }

    pub fn select_all(&mut self) {
        self.select(0..self.text.len());
    }

    fn move_to(&mut self, index: usize, extend: bool) {
        self.visual_origin = None;
        self.trailing = index > self.head;
        if !extend {
            self.anchor = index;
        }
        self.head = index;
    }

    pub fn navigate(&mut self, key: &str, extend: bool, word: bool) {
        if !word
            && !extend
            && matches!(key, "left" | "right")
            && let Some(layout) = &self.layout
            && !layout.clusters.is_empty()
            && layout.shaped.text.as_ref() == self.text
        {
            let left = key == "left";
            let (index, affinity, origin) =
                layout.collapse(self.selection(), left).unwrap_or_else(|| {
                    layout.visual_step(self.head, self.trailing, left, self.visual_origin)
                });
            self.move_to(index, false);
            self.trailing = affinity;
            self.visual_origin = Some(origin);
            return;
        }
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

    fn index_at(&self, x: Pixels) -> Option<(usize, bool)> {
        let layout = self.layout.as_ref()?;
        if self.text.is_empty() {
            return Some((0, false));
        }
        if layout.shaped.text.as_ref() != self.text {
            return None;
        }
        let (index, trailing) = layout.hit(x);
        if index >= self.text.len() {
            return Some((self.text.len(), trailing));
        }
        self.text
            .grapheme_indices(true)
            .rev()
            .find(|(i, _)| *i <= index)
            .map(|(i, _)| (i, trailing))
    }

    pub fn point_at(&mut self, x: Pixels, extend: bool, clicks: usize) {
        let Some((index, trailing)) = self.index_at(x) else {
            return;
        };
        if clicks >= 3 {
            self.select_all();
        } else if clicks == 2
            && let Some(layout) = &self.layout
        {
            let byte = layout.byte_under(x);
            if let Some((i, word)) = self
                .text
                .split_word_bound_indices()
                .find(|(i, word)| i + word.len() > byte)
            {
                self.select(i..i + word.len());
            }
        } else {
            self.move_to(index, extend);
            self.trailing = trailing;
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
        let clusters = Cluster::visual_order(
            text,
            shaped.width(),
            shaped
                .runs
                .iter()
                .flat_map(|run| run.glyphs.iter())
                .map(|g| (g.index, g.position.x)),
            cfg!(windows).then(Level::ltr),
        );
        let mut layout = Layout {
            shaped,
            bounds,
            scroll: px(0.),
            clusters,
            trailing: self.trailing,
        };
        if accent.is_some() && !empty {
            let caret = layout.offset(self.head);
            let previous = self.layout.as_ref().map_or(px(0.), |layout| layout.scroll);
            layout.scroll = previous
                .min(caret)
                .max(caret - width)
                .min((layout.shaped.width() - width).max(px(0.)));
        }
        if let Some(ink) = accent
            && self.head != self.anchor
        {
            for rect in layout.rects(self.selection()) {
                window.paint_quad(fill(rect, ink.opacity(0.22)));
            }
        }
        let origin = point(bounds.left() - layout.scroll, bounds.top());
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
                for mut underline in layout.rects(marked) {
                    underline.origin.y = bounds.bottom() - px(2.);
                    underline.size.height = px(1.);
                    window.paint_quad(fill(underline, ink));
                }
            }
            if self.head == self.anchor {
                window.paint_quad(fill(layout.rects(self.selection())[0], ink));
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
        line.layout
            .as_ref()?
            .rects(byte_range(&line.text, range))
            .into_iter()
            .reduce(|a, b| a.union(&b))
    }

    fn selection_bounds_for_range(
        &mut self,
        range: Range<usize>,
        _: Bounds<Pixels>,
        _: &mut Window,
        _: &mut Context<Self>,
    ) -> Vec<Bounds<Pixels>> {
        let Some(line) = self.active_line() else {
            return Vec::new();
        };
        line.layout.as_ref().map_or_else(Vec::new, |layout| {
            layout.rects(byte_range(&line.text, range))
        })
    }

    fn character_index_for_point(
        &mut self,
        point: Point<Pixels>,
        _: &mut Window,
        _: &mut Context<Self>,
    ) -> Option<usize> {
        let line = self.active_line()?;
        line.layout.as_ref()?.bounds.localize(&point)?;
        Some(
            line.text[..line.index_at(point.x)?.0]
                .encode_utf16()
                .count(),
        )
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn bidi_layout(text: &str, visual_indices: &[usize]) -> Layout {
        let mut layout = Layout {
            shaped: ShapedLine::default(),
            bounds: Bounds::default(),
            scroll: px(0.),
            clusters: Cluster::visual_order(
                text,
                px(10. * visual_indices.len() as f32),
                visual_indices
                    .iter()
                    .enumerate()
                    .map(|(i, &index)| (index, px(10. * i as f32))),
                Some(Level::ltr()),
            ),
            trailing: false,
        };
        layout.shaped.text = text.to_owned().into();
        layout
    }

    #[test]
    fn numeric_run_round_trips_do_not_change_the_deletion_target() {
        for (click, index, expected) in [(41., 8, "abc א12"), (39., 4, "abcאב12")] {
            let mut line = Line::new("abc אב12".into());
            line.layout = Some(bidi_layout(&line.text, &[0, 1, 2, 3, 8, 9, 6, 4]));
            line.point_at(px(click), false, 1);
            assert_eq!(line.head, index);
            for key in ["right", "left", "left", "right"] {
                line.navigate(key, false, false);
            }
            assert_eq!(line.head, index);
            line.erase(true, false);
            assert_eq!(line.text, expected);
        }
    }

    #[test]
    fn visual_round_trips_restore_the_logical_side_of_a_mixed_boundary() {
        for (click, original, expected) in [(31., 5, "aאb"), (29., 1, "אבb")] {
            let mut line = Line::new("aאבb".into());
            line.layout = Some(bidi_layout(&line.text, &[0, 3, 1, 5]));
            line.point_at(px(click), false, 1);
            assert_eq!(line.head, original);
            for key in ["left", "right"] {
                line.navigate(key, false, false);
            }
            assert_eq!(line.head, original);
            assert_eq!(
                line.layout
                    .as_ref()
                    .unwrap()
                    .offset_at(line.head, line.trailing),
                px(30.)
            );
            line.erase(true, false);
            assert_eq!(line.text, expected);
        }
    }

    #[test]
    fn arrows_collapse_selections_to_the_corresponding_visual_edge() {
        let mut line = Line::new("שלום".into());
        line.layout = Some(bidi_layout(&line.text, &[6, 4, 2, 0]));
        for (key, expected) in [("right", 0), ("left", 8)] {
            line.select_all();
            for _ in 0..2 {
                line.navigate(key, false, false);
                assert_eq!(line.head, expected);
                assert_eq!(line.anchor, expected);
            }
        }
    }

    #[test]
    fn a_ligature_retains_internal_grapheme_caret_stops() {
        let mut line = Line::new("لا".into());
        line.layout = Some(bidi_layout(&line.text, &[0]));
        assert_eq!(line.layout.as_ref().unwrap().hit(px(6.)), (2, true));
        for (key, expected) in [("right", 2), ("right", 0), ("left", 2), ("left", 4)] {
            line.navigate(key, false, false);
            assert_eq!(line.head, expected);
        }
    }

    #[test]
    fn plain_arrows_step_visually_while_delete_uses_logical_graphemes() {
        let mut line = Line::new("aאבb".into());
        line.layout = Some(bidi_layout(&line.text, &[0, 3, 1, 5]));
        for (key, positions) in [
            ("left", [30., 20., 10., 0.]),
            ("right", [10., 20., 30., 40.]),
        ] {
            for expected in positions {
                line.navigate(key, false, false);
                let x = line
                    .layout
                    .as_ref()
                    .unwrap()
                    .offset_at(line.head, line.trailing);
                assert_eq!(x, px(expected));
            }
        }
        line.navigate("left", false, false);
        line.erase(true, false);
        assert_eq!(line.text, "aאb");
    }

    #[test]
    fn double_click_uses_the_hit_glyph_not_its_trailing_insertion_point() {
        let mut line = Line::new("ab שלום cd".into());
        line.layout = Some(bidi_layout(&line.text, &[0, 1, 2, 9, 7, 5, 3, 11, 12, 13]));
        line.point_at(px(31.), false, 2);
        assert_eq!(line.selected(), "שלום");
    }

    #[test]
    fn directwrite_uses_a_left_to_right_paragraph_for_neutral_spaces() {
        let layout = bidi_layout("שלום abc", &[6, 4, 2, 0, 8, 9, 10, 11]);
        assert_eq!(layout.hit(px(41.)), (8, false));
        assert_eq!(layout.hit(px(49.)), (9, true));
    }

    #[test]
    fn rtl_carets_hit_the_logical_start_at_the_right_edge() {
        let layout = bidi_layout("שלום", &[6, 4, 2, 0]);
        assert_eq!(layout.hit(px(42.)), (0, false));
        assert_eq!(layout.hit(px(-2.)), (8, true));
        assert_eq!(layout.offset(0), px(40.));
        assert_eq!(layout.offset(8), px(0.));
        assert_eq!(layout.offset(2), px(30.));
    }

    #[test]
    fn mixed_titles_retain_visual_affinity_and_disjoint_selections() {
        let mut layout = bidi_layout("aאבb", &[0, 3, 1, 5]);
        assert_eq!(layout.hit(px(9.)), (1, true));
        assert_eq!(layout.hit(px(29.)), (1, false));
        assert_eq!(layout.offset(1), px(30.));
        layout.trailing = true;
        assert_eq!(layout.offset(1), px(10.));
        let selected = layout.rects(0..3);
        assert_eq!(selected.len(), 2);
        assert_eq!(selected[0].right(), px(10.));
        assert_eq!(selected[1].left(), px(20.));
    }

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
