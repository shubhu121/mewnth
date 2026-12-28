mod calendar;
mod store;

use std::collections::BTreeMap;

pub use calendar::{DateCursor, MonthGrid, Period, today};
pub use chrono::{NaiveDate, Weekday};
pub use store::Store;

#[derive(Debug, thiserror::Error)]
pub enum Error {
    #[error("Could not find a local user data directory")]
    NoDataDirectory,
    #[error("Could not create the calendar directory: {0}")]
    Directory(#[from] std::io::Error),
    #[error("Calendar database error: {0}")]
    Database(#[from] rusqlite::Error),
    #[error("Unrecognized calendar database or unsupported schema version {0}")]
    UnsupportedDatabase(i32),
    #[error("Event {0} no longer exists")]
    MissingEvent(i64),
    #[error("This event changed in another window. Copy your changes, then cancel and reopen it.")]
    ChangedEvent,
    #[error("{0}")]
    Invalid(&'static str),
}

pub type Result<T> = std::result::Result<T, Error>;

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct EventDraft {
    pub title: String,
    pub note: String,
    pub start: NaiveDate,
    pub end: NaiveDate,
    pub minutes: Option<(u16, u16)>,
}

impl EventDraft {
    pub fn all_day(date: NaiveDate, title: impl Into<String>) -> Self {
        Self {
            title: title.into(),
            note: String::new(),
            start: date,
            end: date,
            minutes: None,
        }
    }

    pub fn validate(&self) -> Result<()> {
        if self.title.trim().is_empty() {
            return Err(Error::Invalid("Please enter an event title"));
        }
        if self.end < self.start {
            return Err(Error::Invalid("End date precedes start date"));
        }
        if let Some((start, end)) = self.minutes {
            if start >= 1440 || end >= 1440 {
                return Err(Error::Invalid("Time must be between 00:00 and 23:59"));
            }
            if self.start == self.end && end <= start {
                return Err(Error::Invalid("End time must be after start time"));
            }
        }
        Ok(())
    }

    fn overlaps(&self, first: NaiveDate, last: NaiveDate) -> bool {
        self.start <= last
            && (self.end > first || self.end == first && !matches!(self.minutes, Some((_, 0))))
    }
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Event {
    pub id: i64,
    pub draft: EventDraft,
}

#[derive(Clone, Debug, PartialEq)]
pub struct Sticker {
    pub image: String,
    pub tilt: f32,
}

#[derive(Clone, Debug, PartialEq)]
pub struct Agenda {
    pub events: Vec<Event>,
    pub stickers: BTreeMap<NaiveDate, Sticker>,
    pub theme: String,
    pub week_start: Weekday,
}

impl Agenda {
    pub fn events_on(&self, day: NaiveDate) -> impl Iterator<Item = &Event> {
        self.events
            .iter()
            .filter(move |event| event.draft.overlaps(day, day))
    }
}
