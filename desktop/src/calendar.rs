use crate::ui::{CalendarData, Event, Print, Theme};
use chrono::{Days, Local, Month, Timelike};
use desk_core::{Agenda, MonthGrid, NaiveDate, Weekday};
use gpui::{Font, FontWeight, SharedString, font, rgb};
use std::collections::BTreeMap;

fn face(font_data: &desk_art::Font) -> Font {
    Font {
        weight: FontWeight(f32::from(font_data.weight)),
        ..font(font_data.family)
    }
}

pub fn themes() -> Vec<Theme> {
    desk_art::THEMES
        .iter()
        .map(|theme| Theme {
            id: theme.id.into(),
            name: theme.name.into(),
            layout: theme.layout,
            grid_font: face(theme.grid_font),
            months: std::array::from_fn(|i| {
                let month = &theme.months[i];
                let title = Month::try_from(i as u8 + 1).unwrap().name();
                Print {
                    art: month.art.into(),
                    back: month.back.map(Into::into),
                    title_font: face(theme.title_for(month, title)),
                    paper: rgb(month.paper).into(),
                    backdrop: rgb(month.backdrop).into(),
                    ink: rgb(month.ink).into(),
                    accent: rgb(month.accent).into(),
                    weekend: rgb(month.weekend).into(),
                    today_fill: rgb(month.today_fill).into(),
                    today_ink: rgb(month.today_ink).into(),
                }
            }),
            stickers: theme.stickers.iter().copied().map(Into::into).collect(),
        })
        .collect()
}

pub fn visible_bounds(date: NaiveDate) -> (NaiveDate, NaiveDate) {
    let grid = MonthGrid::new(date, Weekday::Mon);
    (
        grid.first()
            .checked_sub_days(Days::new(6))
            .unwrap_or(NaiveDate::MIN),
        grid.last()
            .checked_add_days(Days::new(6))
            .unwrap_or(NaiveDate::MAX),
    )
}

pub fn snapshot(date: NaiveDate, agenda: Option<&Agenda>) -> CalendarData {
    let now = Local::now();
    let mut data = CalendarData {
        date,
        today: now.date_naive(),
        now_minute: (now.hour() * 60 + now.minute()) as u16,
        week_start: Weekday::Mon,
        theme: desk_art::THEMES[0].id.into(),
        events: BTreeMap::new(),
        stickers: BTreeMap::new(),
    };
    let Some(agenda) = agenda else {
        return data;
    };
    data.week_start = agenda.week_start;
    data.theme = agenda.theme.clone().into();
    data.stickers = agenda
        .stickers
        .iter()
        .filter_map(|(&day, sticker)| Some((day, desk_art::sticker(&sticker.image)?.into())))
        .collect();
    let (first, last) = visible_bounds(date);
    for event in &agenda.events {
        let draft = &event.draft;
        let title = SharedString::from(draft.title.clone());
        let end = last.min(draft.end);
        let mut day = first.max(draft.start);
        while day <= end {
            let minutes = draft.minutes.map(|(start, finish)| {
                let from = if day == draft.start { start } else { 0 };
                let to = if day == draft.end { finish } else { 1440 };
                from..to
            });
            if minutes.as_ref().is_some_and(|time| time.is_empty()) {
                break;
            }
            data.events.entry(day).or_default().push(Event {
                id: event.id,
                title: title.clone(),
                minutes,
            });
            if day == end {
                break;
            }
            day = day.succ_opt().unwrap();
        }
    }
    data
}

#[cfg(test)]
mod tests {
    use super::*;
    use desk_core::{EventDraft, Sticker, Store};

    #[test]
    fn snapshot_includes_boundary_weeks_and_validates_sticker_keys() {
        let dir = tempfile::tempdir().unwrap();
        let mut store = Store::open_in(dir.path()).unwrap();
        let jan = NaiveDate::from_ymd_opt(2028, 1, 1).unwrap();
        let (first, last) = visible_bounds(jan);
        let dec = jan.pred_opt().unwrap();
        let mut event = EventDraft::all_day(jan.pred_opt().unwrap(), "Midnight");
        event.end = jan;
        event.minutes = Some((1439, 5));
        store.save_event(None, &event).unwrap();
        event.start = jan;
        event.end = jan.succ_opt().unwrap();
        event.minutes = Some((1439, 0));
        store.save_event(None, &event).unwrap();
        for (day, key) in [
            (jan, desk_art::THEMES[1].stickers[0]),
            (dec, "https://invalid.example"),
        ] {
            store
                .set_sticker(
                    day,
                    Some(&Sticker {
                        image: key.into(),
                        tilt: 0.0,
                    }),
                )
                .unwrap();
        }
        let data = snapshot(jan, Some(&store.load(first, last).unwrap()));
        assert_eq!(data.events.len(), 2);
        assert_eq!(data.events[&dec][0].minutes, Some(1439..1440));
        assert_eq!(data.events[&jan][0].minutes, Some(0..5));
        assert_eq!(data.events[&jan][1].minutes, Some(1439..1440));
        assert_eq!(data.stickers.len(), 1);
        assert_eq!(data.stickers[&jan], desk_art::THEMES[1].stickers[0]);
    }
}
