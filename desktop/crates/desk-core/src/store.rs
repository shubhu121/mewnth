use std::{fs::DirBuilder, path::Path, time::Duration};

use rusqlite::{Connection, Row, Transaction, TransactionBehavior, params};

use crate::{Agenda, Error, Event, EventDraft, NaiveDate, Result, Sticker, Weekday};

const APP_ID: i32 = i32::from_be_bytes(*b"MEWD");
const VERSION: i32 = 1;

pub struct Store {
    db: Connection,
}

impl Store {
    pub fn open() -> Result<Self> {
        let base = dirs::data_local_dir()
            .filter(|dir| dir.is_absolute())
            .ok_or(Error::NoDataDirectory)?;
        let folder = if cfg!(windows) {
            "Mewnth Desk"
        } else {
            "mewnth-desk"
        };
        Self::open_in(base.join(folder))
    }

    pub fn open_in(directory: impl AsRef<Path>) -> Result<Self> {
        let mut builder = DirBuilder::new();
        #[cfg(unix)]
        std::os::unix::fs::DirBuilderExt::mode(&mut builder, 0o700);
        builder.recursive(true).create(&directory)?;
        let mut db = Connection::open(directory.as_ref().join("desk.sqlite3"))?;
        db.busy_timeout(Duration::from_millis(500))?;
        db.pragma_update(None, "synchronous", "FULL")?;
        let tx = db.transaction_with_behavior(TransactionBehavior::Immediate)?;
        let app = tx.pragma_query_value(None, "application_id", |row| row.get(0))?;
        let version = tx.pragma_query_value(None, "user_version", |row| row.get(0))?;
        match (app, version) {
            (APP_ID, VERSION) => {}
            (0, 0) if !tx.prepare("SELECT 1 FROM sqlite_schema")?.exists([])? => {
                tx.execute_batch(include_str!("schema.sql"))?;
                tx.pragma_update(None, "application_id", APP_ID)?;
                tx.pragma_update(None, "user_version", VERSION)?;
            }
            _ => return Err(Error::UnsupportedDatabase(version)),
        }
        tx.commit()?;
        Ok(Self { db })
    }

    pub fn load(&mut self, first: NaiveDate, last: NaiveDate) -> Result<Agenda> {
        if first > last {
            return Err(Error::Invalid("Calendar range is reversed"));
        }
        let tx = self.db.transaction()?;
        let (theme, start): (String, u8) = tx.query_row(
            "SELECT theme, week_start FROM preferences WHERE id = 1",
            [],
            |row| Ok((row.get(0)?, row.get(1)?)),
        )?;
        check_theme(&theme)?;
        let week_start =
            Weekday::try_from(start).map_err(|_| Error::Invalid("Invalid week start"))?;
        let bounds = [first.to_epoch_days(), last.to_epoch_days()];
        let mut events = Vec::new();
        for row in tx
            .prepare(
                "SELECT id, title, note, start_day, end_day, start_minute, end_minute
                 FROM events WHERE end_day >= ?1 AND start_day <= ?2
                 ORDER BY start_minute IS NOT NULL, start_day, start_minute, id",
            )?
            .query_and_then(bounds, read_event)?
        {
            let event = row?;
            if event.draft.overlaps(first, last) {
                events.push(event);
            }
        }
        let stickers = tx
            .prepare("SELECT day, image, tilt FROM stickers WHERE day BETWEEN ?1 AND ?2")?
            .query_and_then(bounds, read_sticker)?
            .collect::<Result<_>>()?;
        tx.commit()?;
        Ok(Agenda {
            events,
            stickers,
            theme,
            week_start,
        })
    }

    pub fn save_event(&self, id: Option<i64>, draft: &EventDraft) -> Result<i64> {
        draft.validate()?;
        let start = draft.start.to_epoch_days();
        let end = draft.end.to_epoch_days();
        let (from, to) = draft.minutes.unzip();
        if let Some(id) = id {
            let changed = self.db.execute(
                "UPDATE events SET title = ?1, note = ?2, start_day = ?3, end_day = ?4,
                 start_minute = ?5, end_minute = ?6 WHERE id = ?7",
                params![draft.title, draft.note, start, end, from, to, id],
            )?;
            if changed == 0 {
                return Err(Error::MissingEvent(id));
            }
            Ok(id)
        } else {
            let mut insert = self.db.prepare(
                "INSERT INTO events(title, note, start_day, end_day, start_minute, end_minute)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
            )?;
            Ok(insert.insert(params![draft.title, draft.note, start, end, from, to])?)
        }
    }

    pub fn edit_event(&self, original: &Event, replacement: Option<&EventDraft>) -> Result<()> {
        let tx = Transaction::new_unchecked(&self.db, TransactionBehavior::Immediate)?;
        let current = tx
            .prepare(
                "SELECT id, title, note, start_day, end_day, start_minute, end_minute
                 FROM events WHERE id = ?1",
            )?
            .query_and_then([original.id], read_event)?
            .next()
            .ok_or(Error::MissingEvent(original.id))??;
        if current != *original {
            return Err(Error::ChangedEvent);
        }
        if let Some(draft) = replacement {
            self.save_event(Some(original.id), draft)?;
        } else {
            self.delete_event(original.id)?;
        }
        tx.commit()?;
        Ok(())
    }

    pub fn delete_event(&self, id: i64) -> Result<()> {
        if self.db.execute("DELETE FROM events WHERE id = ?1", [id])? == 0 {
            return Err(Error::MissingEvent(id));
        }
        Ok(())
    }

    pub fn set_sticker(&self, day: NaiveDate, sticker: Option<&Sticker>) -> Result<()> {
        let day = day.to_epoch_days();
        if let Some(sticker) = sticker {
            check_sticker(sticker)?;
            self.db.execute(
                "INSERT INTO stickers(day, image, tilt) VALUES (?1, ?2, ?3)
                 ON CONFLICT(day) DO UPDATE SET image = excluded.image, tilt = excluded.tilt",
                params![day, sticker.image, sticker.tilt],
            )?;
        } else {
            self.db
                .execute("DELETE FROM stickers WHERE day = ?1", [day])?;
        }
        Ok(())
    }

    pub fn set_theme(&self, theme: &str) -> Result<()> {
        check_theme(theme)?;
        self.set_preference("UPDATE preferences SET theme = ?1 WHERE id = 1", theme)
    }

    pub fn set_week_start(&self, day: Weekday) -> Result<()> {
        self.set_preference(
            "UPDATE preferences SET week_start = ?1 WHERE id = 1",
            day.num_days_from_monday(),
        )
    }

    fn set_preference(&self, sql: &str, value: impl rusqlite::ToSql) -> Result<()> {
        if self.db.execute(sql, [value])? == 0 {
            return Err(Error::Invalid("Missing calendar preferences"));
        }
        Ok(())
    }
}

fn check_theme(theme: &str) -> Result<()> {
    match theme {
        "doodle" | "meadow" | "peekaboo" | "riso" | "pantry" => Ok(()),
        _ => Err(Error::Invalid("Unknown calendar theme")),
    }
}

fn check_sticker(sticker: &Sticker) -> Result<()> {
    if sticker.image.trim().is_empty() || !sticker.tilt.is_finite() {
        return Err(Error::Invalid("Invalid date sticker"));
    }
    Ok(())
}

fn date(days: i32) -> Result<NaiveDate> {
    NaiveDate::from_epoch_days(days).ok_or(Error::Invalid("Calendar date out of range"))
}

fn read_event(row: &Row<'_>) -> Result<Event> {
    let minutes = match (row.get(5)?, row.get(6)?) {
        (None, None) => None,
        (Some(from), Some(to)) => Some((from, to)),
        _ => return Err(Error::Invalid("Incomplete event times")),
    };
    let draft = EventDraft {
        title: row.get(1)?,
        note: row.get(2)?,
        start: date(row.get(3)?)?,
        end: date(row.get(4)?)?,
        minutes,
    };
    draft.validate()?;
    Ok(Event {
        id: row.get(0)?,
        draft,
    })
}

fn read_sticker(row: &Row<'_>) -> Result<(NaiveDate, Sticker)> {
    let sticker = Sticker {
        image: row.get(1)?,
        tilt: row.get(2)?,
    };
    check_sticker(&sticker)?;
    Ok((date(row.get(0)?)?, sticker))
}
