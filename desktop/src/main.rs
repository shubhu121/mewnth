#![cfg_attr(target_os = "windows", windows_subsystem = "windows")]

mod runtime;

use gpui::{Context, Window, div, img, prelude::*, px, rgb};

const ART: &str = "themes/doodle/months/12.webp";

fn main() -> gpui::Result<()> {
    let files: [(&str, &[u8]); 2] = [
        (
            ART,
            include_bytes!(
                "../../shared/src/commonMain/composeResources/files/themes/doodle/months/12.webp"
            ),
        ),
        (
            "themes/doodle/fonts/PatrickHand-Regular.ttf",
            include_bytes!(
                "../../shared/src/commonMain/composeResources/files/themes/doodle/fonts/PatrickHand-Regular.ttf"
            ),
        ),
    ];
    runtime::run(files, |_, _| Cover)
}

struct Cover;

impl Render for Cover {
    fn render(&mut self, window: &mut Window, _: &mut Context<Self>) -> impl IntoElement {
        let width = window
            .viewport_size()
            .width
            .min(window.viewport_size().height * 1.35);
        div()
            .size_full()
            .flex()
            .flex_col()
            .items_center()
            .justify_center()
            .bg(rgb(0xce2732))
            .font_family("Patrick Hand")
            .text_color(rgb(0xfffdf0))
            .text_size((width * 0.085).max(px(40.)))
            .child(img(ART).w(width).h(width * 9. / 16.))
            .child(runtime::TITLE)
    }
}
