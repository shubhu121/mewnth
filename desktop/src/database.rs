use async_channel::{Sender, bounded, unbounded};
use desk_core::{Error, Result, Store};
use std::thread;

type Job = Box<dyn FnOnce(Result<&mut Store>) + Send>;

pub struct Database(Sender<Job>);

impl Database {
    pub fn submit<T: Send + 'static>(
        &self,
        task: impl FnOnce(&mut Store) -> Result<T> + Send + 'static,
    ) -> impl Future<Output = Result<T>> + 'static {
        let (tx, rx) = bounded(1);
        let _ = self.0.try_send(Box::new(move |store| {
            let _ = tx.try_send(store.and_then(task));
        }));
        async move {
            rx.recv()
                .await
                .unwrap_or(Err(Error::Invalid("Calendar storage is unavailable")))
        }
    }
}

pub fn with_database<T>(
    open: impl Fn() -> Result<Store> + Send,
    run: impl FnOnce(Database) -> T,
) -> T {
    thread::scope(|scope| {
        let (tx, rx) = unbounded::<Job>();
        scope.spawn(move || {
            let mut store = None;
            while let Ok(task) = rx.recv_blocking() {
                let connection = match &mut store {
                    Some(db) => Ok(db),
                    None => open().map(|db| store.insert(db)),
                };
                task(connection);
            }
        });
        let result = run(Database(tx.clone()));
        tx.close();
        result
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use desk_core::{EventDraft, NaiveDate, Sticker};

    #[test]
    fn closing_the_window_drains_pending_writes_in_order() {
        let dir = tempfile::tempdir().unwrap();
        let day = NaiveDate::from_ymd_opt(2028, 2, 29).unwrap();
        let key = desk_art::THEMES[0].stickers[0];
        with_database(
            || Store::open_in(dir.path()),
            |db| {
                drop(db.submit(|store| store.set_theme("meadow")));
                drop(db.submit(move |store| {
                    store.set_sticker(
                        day,
                        Some(&Sticker {
                            image: key.into(),
                            tilt: 0.0,
                        }),
                    )
                }));
                drop(db.submit(|store| store.set_theme("pantry")));
                drop(db.submit(move |store| {
                    store.save_event(None, &EventDraft::all_day(day, "Studio day"))
                }));
            },
        );
        let agenda = Store::open_in(dir.path()).unwrap().load(day, day).unwrap();
        assert_eq!(agenda.theme, "pantry");
        assert_eq!(desk_art::sticker(&agenda.stickers[&day].image), Some(key));
        assert_eq!(agenda.events[0].draft.title, "Studio day");
    }
}
