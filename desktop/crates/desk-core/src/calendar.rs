use chrono::{Datelike, Local, Months, NaiveDate, TimeDelta, Weekday};

pub fn today() -> NaiveDate {
    Local::now().date_naive()
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Period {
    Day,
    Month,
    Year,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct DateCursor {
    focus: NaiveDate,
    preferred_day: u32,
}

impl DateCursor {
    pub fn new(focus: NaiveDate) -> Self {
        Self {
            focus,
            preferred_day: focus.day(),
        }
    }

    pub fn focus(self) -> NaiveDate {
        self.focus
    }

    pub fn select(&mut self, date: NaiveDate) {
        *self = Self::new(date);
    }

    pub fn select_month(&mut self, year: i32, month: u32) -> bool {
        let Some(first) = NaiveDate::from_ymd_opt(year, month, 1) else {
            return false;
        };
        let day = self.preferred_day.min(u32::from(first.num_days_in_month()));
        self.focus = first.with_day(day).unwrap();
        true
    }

    pub fn shift(&mut self, period: Period, count: i32) -> bool {
        match period {
            Period::Day => {
                let days = TimeDelta::days(i64::from(count));
                let Some(date) = self.focus.checked_add_signed(days) else {
                    return false;
                };
                if count != 0 {
                    self.select(date);
                }
                true
            }
            Period::Month => {
                let months = Months::new(count.unsigned_abs());
                let target = if count < 0 {
                    self.focus.checked_sub_months(months)
                } else {
                    self.focus.checked_add_months(months)
                };
                target.is_some_and(|d| self.select_month(d.year(), d.month()))
            }
            Period::Year => self
                .focus
                .year()
                .checked_add(count)
                .is_some_and(|year| self.select_month(year, self.focus.month())),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct MonthGrid {
    first: NaiveDate,
    offset: u32,
    days: u32,
}

impl MonthGrid {
    pub fn new(date: NaiveDate, week_start: Weekday) -> Self {
        let first = date.with_day(1).unwrap();
        Self {
            first,
            offset: first.weekday().days_since(week_start),
            days: u32::from(date.num_days_in_month()),
        }
    }

    pub fn first(self) -> NaiveDate {
        self.first
    }

    pub fn last(self) -> NaiveDate {
        self.first.with_day(self.days).unwrap()
    }

    pub fn rows(self) -> u32 {
        (self.offset + self.days).div_ceil(7)
    }

    pub fn date_at(self, row: u32, column: u32) -> Option<NaiveDate> {
        if row >= self.rows() || column >= 7 {
            return None;
        }
        let day = (row * 7 + column + 1).checked_sub(self.offset)?;
        self.first.with_day(day)
    }
}
