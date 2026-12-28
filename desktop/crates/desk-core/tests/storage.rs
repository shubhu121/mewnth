use desk_core::{Error, Event, EventDraft, NaiveDate, Sticker, Store, Weekday};
use rusqlite::Connection;
use tempfile::tempdir;

fn date(value: &str) -> NaiveDate {
    value.parse().unwrap()
}

#[test]
fn stale_windows_cannot_overwrite_or_delete_a_newer_edit() {
    let dir = tempdir().unwrap();
    let mut first = Store::open_in(dir.path()).unwrap();
    let mut second = Store::open_in(dir.path()).unwrap();
    let day = date("2028-02-29");
    let mut draft = EventDraft::all_day(day, "Drawing class");
    draft.minutes = Some((540, 600));
    first.save_event(None, &draft).unwrap();
    let original = second.load(day, day).unwrap().events.remove(0);
    draft.minutes = Some((600, 660));
    first.edit_event(&original, Some(&draft)).unwrap();
    let mut stale = original.draft.clone();
    stale.title = "Life drawing".into();
    assert!(matches!(
        second.edit_event(&original, Some(&stale)),
        Err(Error::ChangedEvent)
    ));
    assert!(matches!(
        second.edit_event(&original, None),
        Err(Error::ChangedEvent)
    ));
    let current = second.load(day, day).unwrap().events.remove(0);
    assert_eq!(current.draft, draft);
    second.edit_event(&current, None).unwrap();
    assert!(first.load(day, day).unwrap().events.is_empty());
}

#[test]
fn create_move_edit_and_delete_survive_reopens_without_reusing_ids() {
    let dir = tempdir().unwrap();
    let path = dir.path().join("Mewnth Desk 夏");
    let leap = date("2028-02-29");
    let march = date("2028-03-01");
    let mut draft = EventDraft::all_day(leap, "Ravi's studio visit");
    draft.end = march;
    draft.minutes = Some((1435, 15));
    draft.note = "रात की चाय\nBring sketches".into();
    let id = Store::open_in(&path)
        .unwrap()
        .save_event(None, &draft)
        .unwrap();
    {
        let mut store = Store::open_in(&path).unwrap();
        let agenda = store.load(march, march).unwrap();
        assert_eq!(
            agenda.events,
            [Event {
                id,
                draft: draft.clone()
            }]
        );
        draft.title = "Visit rescheduled".into();
        draft.start = march;
        draft.minutes = None;
        assert_eq!(store.save_event(Some(id), &draft).unwrap(), id);
    }
    {
        let mut store = Store::open_in(&path).unwrap();
        assert!(store.load(leap, leap).unwrap().events.is_empty());
        assert_eq!(store.load(march, march).unwrap().events[0].draft, draft);
        store.delete_event(id).unwrap();
    }
    let mut store = Store::open_in(&path).unwrap();
    assert!(store.load(leap, march).unwrap().events.is_empty());
    let next = store.save_event(None, &draft).unwrap();
    assert_ne!(next, id);
    assert!(matches!(
        store.save_event(Some(id), &draft),
        Err(Error::MissingEvent(_))
    ));
    assert!(matches!(
        store.delete_event(id),
        Err(Error::MissingEvent(_))
    ));
    assert_eq!(store.load(march, march).unwrap().events[0].id, next);
}

#[test]
fn all_day_ends_are_inclusive_and_timed_midnight_ends_are_exclusive() {
    let dir = tempdir().unwrap();
    let mut store = Store::open_in(dir.path()).unwrap();
    let eve = date("2027-12-31");
    let jan = date("2028-01-01");
    let mut event = EventDraft::all_day(jan, "Overlaps");
    event.minutes = Some((60, 120));
    let later = store.save_event(None, &event).unwrap();
    event.minutes = Some((0, 75));
    let earlier = store.save_event(None, &event).unwrap();
    event.start = eve;
    event.minutes = Some((1439, 0));
    let midnight = store.save_event(None, &event).unwrap();
    event.minutes = Some((1439, 5));
    let overnight = store.save_event(None, &event).unwrap();
    event.minutes = None;
    let all_day = store.save_event(None, &event).unwrap();
    let agenda = store.load(eve, jan).unwrap();
    let ids = |day| agenda.events_on(day).map(|e| e.id).collect::<Vec<_>>();
    assert_eq!(ids(eve), [all_day, midnight, overnight]);
    assert_eq!(ids(jan), [all_day, overnight, earlier, later]);
    assert_eq!(store.load(jan, jan).unwrap().events.len(), 4);
    assert!(store.load(jan, eve).is_err());
}

#[test]
fn sticker_replacement_and_removal_do_not_depend_on_selected_theme() {
    let dir = tempdir().unwrap();
    let day = date("2028-02-29");
    let next = date("2028-03-01");
    let mut store = Store::open_in(dir.path()).unwrap();
    let initial = store.load(day, day).unwrap();
    assert_eq!(initial.theme, "doodle");
    assert_eq!(initial.week_start, Weekday::Mon);
    let mut sticker = Sticker {
        image: "doodle/stickers/nori.webp".into(),
        tilt: -3.25,
    };
    store.set_sticker(day, Some(&sticker)).unwrap();
    store.set_sticker(next, Some(&sticker)).unwrap();
    sticker.image = "meadow/stickers/chai.webp".into();
    sticker.tilt = 5.5;
    store.set_sticker(day, Some(&sticker)).unwrap();
    store.set_week_start(Weekday::Sat).unwrap();
    for theme in ["meadow", "doodle", "peekaboo", "riso", "pantry"] {
        store.set_theme(theme).unwrap();
        drop(store);
        store = Store::open_in(dir.path()).unwrap();
        let agenda = store.load(day, day).unwrap();
        assert_eq!(agenda.theme, theme);
        assert_eq!(agenda.week_start, Weekday::Sat);
        assert_eq!(agenda.stickers.len(), 1);
        assert_eq!(agenda.stickers[&day], sticker);
    }
    store.set_sticker(day, None).unwrap();
    drop(store);
    let agenda = Store::open_in(dir.path()).unwrap().load(day, next).unwrap();
    assert_eq!(agenda.stickers.len(), 1);
    assert_eq!(agenda.stickers[&next].image, "doodle/stickers/nori.webp");
}

#[test]
fn invalid_edits_never_replace_saved_data() {
    let dir = tempdir().unwrap();
    let mut store = Store::open_in(dir.path()).unwrap();
    let day = date("2028-02-29");
    let mut draft = EventDraft::all_day(day, "Keep me");
    let id = store.save_event(None, &draft).unwrap();
    let before = store.load(day, day).unwrap();
    for minutes in [(1440, 0), (1, 1440), (42, 42), (1439, 1)] {
        draft.minutes = Some(minutes);
        assert!(store.save_event(Some(id), &draft).is_err());
    }
    draft.minutes = None;
    draft.end = date("2028-02-28");
    assert!(store.save_event(Some(id), &draft).is_err());
    draft.end = day;
    draft.title = "  \u{2003}".into();
    assert!(store.save_event(Some(id), &draft).is_err());
    assert!(store.set_theme("unknown").is_err());
    let invalid = Sticker {
        image: "doodle/stickers/pip.webp".into(),
        tilt: f32::NAN,
    };
    assert!(store.set_sticker(day, Some(&invalid)).is_err());
    assert_eq!(store.load(day, day).unwrap(), before);
}

#[test]
fn a_locked_write_is_reported_and_does_not_poison_the_next_edit() {
    let dir = tempdir().unwrap();
    let mut store = Store::open_in(dir.path()).unwrap();
    let day = date("2028-02-29");
    let mut other = Connection::open(dir.path().join("desk.sqlite3")).unwrap();
    let tx = other.transaction().unwrap();
    tx.execute("UPDATE preferences SET theme = 'meadow'", [])
        .unwrap();
    assert!(matches!(store.set_theme("riso"), Err(Error::Database(_))));
    assert_eq!(store.load(day, day).unwrap().theme, "doodle");
    tx.rollback().unwrap();
    store.set_theme("pantry").unwrap();
    assert_eq!(store.load(day, day).unwrap().theme, "pantry");
}

#[test]
fn newer_unrelated_and_invalid_databases_are_never_overwritten() {
    let dir = tempdir().unwrap();
    let path = dir.path().join("desk.sqlite3");
    let reject = || {
        let before = std::fs::read(&path).unwrap();
        assert!(Store::open_in(dir.path()).is_err());
        assert_eq!(std::fs::read(&path).unwrap(), before);
    };
    drop(Store::open_in(dir.path()).unwrap());
    Connection::open(&path)
        .unwrap()
        .pragma_update(None, "user_version", 99)
        .unwrap();
    reject();
    std::fs::remove_file(&path).unwrap();
    Connection::open(&path)
        .unwrap()
        .execute("CREATE TABLE unrelated(n)", [])
        .unwrap();
    reject();
    std::fs::write(&path, b"not a calendar").unwrap();
    reject();
}
