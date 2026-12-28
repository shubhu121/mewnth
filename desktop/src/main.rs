#![cfg_attr(target_os = "windows", windows_subsystem = "windows")]

mod calendar;
mod database;
mod desk;
mod editor;
mod runtime;
mod ui;

fn main() -> gpui::Result<()> {
    let files = desk_art::list("").map(|key| (key, desk_art::load(key).expect("indexed asset")));
    database::with_database(desk_core::Store::open, |db| {
        runtime::run(files, move |window, cx| desk::Desk::new(db, window, cx))
    })
}
