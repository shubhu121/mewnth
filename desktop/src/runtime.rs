use gpui::{
    AppContext, AssetSource, Context, QuitMode, Render, Result, SharedString, TitlebarOptions,
    Window, WindowBounds, WindowOptions, px, size,
};
use std::{
    borrow::Cow,
    cell::Cell,
    collections::{BTreeMap, BTreeSet},
    rc::Rc,
};

pub const TITLE: &str = "Mewnth Desk";

struct Assets(BTreeMap<&'static str, &'static [u8]>);

impl AssetSource for Assets {
    fn load(&self, path: &str) -> Result<Option<Cow<'static, [u8]>>> {
        Ok(self.0.get(path).copied().map(Cow::Borrowed))
    }

    fn list(&self, prefix: &str) -> Result<Vec<SharedString>> {
        Ok(self
            .0
            .keys()
            .copied()
            .filter(|path| path.starts_with(prefix))
            .map(Into::into)
            .collect())
    }
}

pub fn run<V: Render + 'static>(
    files: impl IntoIterator<Item = (&'static str, &'static [u8])>,
    create: impl FnOnce(&mut Window, &mut Context<V>) -> V + 'static,
) -> Result<()> {
    let assets = Assets(files.into_iter().collect());
    let fonts = assets
        .0
        .iter()
        .filter(|(path, _)| path.ends_with(".ttf"))
        .map(|(_, &bytes)| bytes)
        .collect::<BTreeSet<_>>();
    let app = gpui_platform::application()
        .with_assets(assets)
        .with_quit_mode(QuitMode::LastWindowClosed);
    app.text_system()
        .add_fonts(fonts.into_iter().map(Cow::Borrowed).collect())?;
    let error = Rc::new(Cell::new(None));
    let failure = error.clone();
    app.run(move |cx| {
        let preferred = size(px(1080.), px(720.));
        let initial = cx.primary_display().map_or(preferred, |display| {
            preferred.min(&display.visible_bounds().size.map(|length| length * 0.9))
        });
        let options = WindowOptions {
            titlebar: Some(TitlebarOptions {
                title: Some(TITLE.into()),
                ..Default::default()
            }),
            window_bounds: Some(WindowBounds::centered(None, initial, cx)),
            window_min_size: Some(initial.min(&size(px(360.), px(540.)))),
            app_id: Some("app.mewnth.desk".into()),
            ..Default::default()
        };
        let opening = cx.open_window(options, move |window, cx| cx.new(|cx| create(window, cx)));
        cx.spawn(async move |cx| match opening.await {
            Ok(_) => cx.update(|cx| cx.activate(true)),
            Err(err) => {
                failure.set(Some(err));
                cx.update(|cx| cx.quit());
            }
        })
        .detach();
    });
    error.take().map_or(Ok(()), Err)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn embedded_files_are_borrowed_and_lookup_is_exact() {
        let assets = Assets(BTreeMap::from([
            ("art/01.webp", b"january".as_slice()),
            ("art/12.webp", b"december".as_slice()),
            ("type/name.ttf", b"font".as_slice()),
        ]));
        assert!(matches!(
            assets.load("art/12.webp").unwrap(),
            Some(Cow::Borrowed(b"december"))
        ));
        assert!(assets.load("missing.webp").unwrap().is_none());
        assert_eq!(assets.list("art/").unwrap(), ["art/01.webp", "art/12.webp"]);
    }
}
