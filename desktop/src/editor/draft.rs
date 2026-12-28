use super::input::Line;
use chrono::NaiveDate;

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct EventDraft {
    pub id: Option<i64>,
    pub title: String,
    pub date: NaiveDate,
    pub minutes: Option<(u16, u16)>,
}

impl EventDraft {
    pub fn new(date: NaiveDate) -> Self {
        Self {
            id: None,
            title: String::new(),
            date,
            minutes: Some((540, 600)),
        }
    }

    pub fn at(date: NaiveDate, minute: Option<u16>) -> Self {
        let mut draft = Self::new(date);
        if let Some(start) = minute {
            let start = start.min(1438);
            draft.minutes = Some((start, suggested_end(start)));
        }
        draft
    }
}

fn suggested_end(start: u16) -> u16 {
    start.saturating_add(60).min(1439)
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub(super) enum Field {
    Title,
    Date,
    Start,
    End,
}

use Field::*;

pub(super) struct Form {
    pub original: EventDraft,
    pub all_day: bool,
    lines: [Line; 4],
    suggest_end: bool,
}

impl Form {
    pub fn new(draft: EventDraft) -> Self {
        let (start, end) = draft.minutes.unwrap_or((540, 600));
        Self {
            all_day: draft.minutes.is_none(),
            lines: [
                Line::new(draft.title.clone()),
                Line::new(draft.date.to_string()),
                Line::new(clock(start)),
                Line::new(clock(end)),
            ],
            suggest_end: draft.id.is_none() && end == suggested_end(start),
            original: draft,
        }
    }

    pub fn line(&self, field: Field) -> &Line {
        &self.lines[field as usize]
    }

    pub fn line_mut(&mut self, field: Field) -> &mut Line {
        &mut self.lines[field as usize]
    }

    pub fn date(&self) -> Option<NaiveDate> {
        self.line(Date).text.trim().parse().ok()
    }

    fn time(&self, field: Field) -> Option<u16> {
        minutes(&self.line(field).text)
    }

    pub fn edited(&mut self, field: Field) {
        if field == End {
            self.suggest_end = false;
        } else if field == Start
            && self.suggest_end
            && let Some(start) = self.time(Start)
        {
            *self.line_mut(End) = Line::new(clock(suggested_end(start)));
        }
    }

    pub fn step(&mut self, field: Field, up: bool) {
        let next = match field {
            Title => None,
            Date => self
                .date()
                .and_then(|day| if up { day.succ_opt() } else { day.pred_opt() })
                .map(|day| day.to_string()),
            Start | End => self.time(field).map(|minute| {
                clock(if up {
                    (minute + 15).min(1439)
                } else {
                    minute.saturating_sub(15)
                })
            }),
        };
        if let Some(value) = next {
            *self.line_mut(field) = Line::new(value);
            self.edited(field);
        }
    }

    pub fn finish(&mut self, field: Field) {
        let formatted = match field {
            Title => None,
            Date => self.date().map(|d| d.to_string()),
            Start | End => self.time(field).map(clock),
        };
        if let Some(value) = formatted
            && value != self.line(field).text
        {
            *self.line_mut(field) = Line::new(value);
        }
        self.line_mut(field).marked = None;
    }

    pub fn validate(&self) -> Result<EventDraft, (Field, &'static str)> {
        let title = self.line(Title).text.trim();
        if title.is_empty() {
            return Err((Title, "Give your event a title."));
        }
        let date = self
            .date()
            .ok_or((Date, "Enter a valid date as YYYY-MM-DD."))?;
        let minutes = if self.all_day {
            None
        } else {
            let start = self
                .time(Start)
                .ok_or((Start, "Try a start time like 9:30 or 2pm."))?;
            let end = self
                .time(End)
                .ok_or((End, "Try an end time like 10:30 or 3pm."))?;
            if end <= start {
                return Err((End, "End time must be later on the same day."));
            }
            Some((start, end))
        };
        Ok(EventDraft {
            id: self.original.id,
            title: title.to_owned(),
            date,
            minutes,
        })
    }
}

fn clock(minutes: u16) -> String {
    format!("{:02}:{:02}", minutes / 60, minutes % 60)
}

fn minutes(input: &str) -> Option<u16> {
    let input = input.trim().to_ascii_lowercase();
    let (digits, pm) = if let Some(digits) = input.strip_suffix("pm") {
        (digits.trim_end(), Some(true))
    } else if let Some(digits) = input.strip_suffix("am") {
        (digits.trim_end(), Some(false))
    } else {
        (input.as_str(), None)
    };
    if !digits.is_ascii() {
        return None;
    }
    let (h, m) = match digits.split_once(':') {
        Some((h, m)) if m.len() == 2 => (h, m),
        None if digits.len() <= 2 => (digits, "00"),
        None if digits.len() <= 4 => digits.split_at(digits.len() - 2),
        _ => return None,
    };
    if h.len() > 2 || !h.bytes().chain(m.bytes()).all(|b| b.is_ascii_digit()) {
        return None;
    }
    let hour = h.parse::<u16>().ok()?;
    let minute = m.parse::<u16>().ok()?;
    let hour = match pm {
        Some(pm) if (1..=12).contains(&hour) => hour % 12 + if pm { 12 } else { 0 },
        None if hour < 24 => hour,
        _ => return None,
    };
    (minute < 60).then_some(hour * 60 + minute)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn draft() -> EventDraft {
        EventDraft::new(NaiveDate::from_ymd_opt(2028, 2, 28).unwrap())
    }

    #[test]
    fn times_accept_shorthand_and_meridiem_but_not_invalid_minutes() {
        for (raw, expected) in [
            ("0", 0),
            ("9", 540),
            ("930", 570),
            ("0930", 570),
            ("9:30", 570),
            ("12am", 0),
            ("12:45 PM", 765),
            ("2pm", 840),
            ("2359", 1439),
        ] {
            assert_eq!(minutes(raw), Some(expected), "{raw}");
        }
        for raw in [
            "", "9:5", "24:00", "9:60", "13pm", "0am", "09:01:03", "+7", "五", "2 3",
        ] {
            assert_eq!(minutes(raw), None, "{raw}");
        }
        for m in 0..1440 {
            assert_eq!(minutes(&clock(m)), Some(m));
        }
    }

    #[test]
    fn invalid_data_stays_local_and_hidden_times_do_not_block_all_day() {
        let mut form = Form::new(draft());
        form.line_mut(Title).text = "  ".into();
        assert_eq!(form.validate().unwrap_err().0, Title);
        form.line_mut(Title).text = "  午茶  with María ".into();
        form.line_mut(Date).text = "2027-02-29".into();
        assert_eq!(form.validate().unwrap_err().0, Date);
        form.line_mut(Date).text = "2028-02-29".into();
        for end in ["oops", "9", "8:59"] {
            form.line_mut(End).text = end.into();
            assert_eq!(form.validate().unwrap_err().0, End);
        }
        form.all_day = true;
        let saved = form.validate().unwrap();
        assert_eq!(saved.title, "午茶  with María");
        assert_eq!(saved.minutes, None);
        assert_eq!(saved.date, draft().date.succ_opt().unwrap());
    }

    #[test]
    fn last_hour_still_suggests_an_end_until_the_user_overrides_it() {
        let mut form = Form::new(EventDraft::at(draft().date, Some(1380)));
        assert_eq!(form.time(End), Some(1439));
        form.step(Start, false);
        assert_eq!(form.time(End), Some(1425));
        form.step(End, false);
        form.step(Start, true);
        assert_eq!(form.time(End), Some(1410));
    }

    #[test]
    fn step_and_suggest_until_the_user_sets_an_end() {
        let mut form = Form::new(draft());
        form.step(Date, true);
        assert_eq!(form.date(), draft().date.succ_opt());
        form.step(Start, true);
        assert_eq!(form.time(End), Some(615));
        form.step(End, false);
        form.step(Start, true);
        assert_eq!(form.time(End), Some(600));
    }

    #[test]
    fn editing_preserves_identity_and_does_not_move_existing_end() {
        let mut event = draft();
        event.title = "Sketching".into();
        event.id = Some(17);
        let mut form = Form::new(event.clone());
        assert_eq!(form.validate(), Ok(event.clone()));
        form.step(Start, false);
        event.minutes = Some((525, 600));
        assert_eq!(form.validate(), Ok(event));
    }

    #[test]
    fn invalid_edits_never_change_the_delete_target() {
        let mut event = draft();
        event.id = Some(27);
        event.title = "Trip".into();
        let mut form = Form::new(event.clone());
        form.line_mut(Title).select_all();
        form.line_mut(Title).erase(false, false);
        form.step(Date, true);
        assert!(form.validate().is_err());
        assert_eq!(form.original, event);
    }
}
