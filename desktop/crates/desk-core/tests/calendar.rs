use chrono::Datelike;
use desk_core::{DateCursor, MonthGrid, NaiveDate, Period, Weekday};

fn date(value: &str) -> NaiveDate {
    value.parse().unwrap()
}

#[test]
fn temporary_clamping_keeps_the_day_until_a_date_is_chosen() {
    let mut cursor = DateCursor::new(date("2027-01-31"));
    assert!(cursor.shift(Period::Month, 1));
    assert_eq!(cursor.focus(), date("2027-02-28"));
    assert!(cursor.shift(Period::Month, 1));
    assert_eq!(cursor.focus(), date("2027-03-31"));
    assert!(cursor.select_month(2028, 2));
    assert_eq!(cursor.focus(), date("2028-02-29"));
    cursor.select(cursor.focus());
    assert!(cursor.shift(Period::Month, -1));
    assert_eq!(cursor.focus(), date("2028-01-29"));
    cursor.select(date("2028-12-31"));
    assert!(cursor.shift(Period::Day, 1));
    assert_eq!(cursor.focus(), date("2029-01-01"));
    assert!(cursor.shift(Period::Month, 1));
    assert_eq!(cursor.focus(), date("2029-02-01"));
}

#[test]
fn leap_day_returns_after_a_non_leap_century() {
    let mut cursor = DateCursor::new(date("2096-02-29"));
    assert!(cursor.shift(Period::Year, 4));
    assert_eq!(cursor.focus(), date("2100-02-28"));
    assert!(cursor.shift(Period::Year, 4));
    assert_eq!(cursor.focus(), date("2104-02-29"));
}

#[test]
fn stepping_back_restores_the_exact_date() {
    for day in date("2027-01-01").iter_days().take(731) {
        for period in [Period::Day, Period::Month, Period::Year] {
            for count in [-13, -1, 1, 13] {
                let mut cursor = DateCursor::new(day);
                assert!(cursor.shift(period, count));
                assert!(cursor.shift(period, -count));
                assert_eq!(cursor.focus(), day);
            }
        }
    }
}

#[test]
fn out_of_range_navigation_leaves_the_selection_intact() {
    for (day, count) in [(NaiveDate::MIN, -1), (NaiveDate::MAX, 1)] {
        let mut cursor = DateCursor::new(day);
        for period in [Period::Day, Period::Month, Period::Year] {
            assert!(!cursor.shift(period, count));
            assert!(!cursor.shift(period, i32::MAX));
            assert!(!cursor.shift(period, i32::MIN));
        }
        assert!(!cursor.select_month(2028, 0));
        assert!(!cursor.select_month(2028, 13));
        assert_eq!(cursor, DateCursor::new(day));
    }
}

#[test]
fn month_grid_places_every_date_in_a_gregorian_cycle_for_all_week_starts() {
    for year in 2000..2400 {
        for month in 1..=12 {
            let first = NaiveDate::from_ymd_opt(year, month, 1).unwrap();
            for start in 0..7 {
                let weekday = Weekday::try_from(start).unwrap();
                let grid = MonthGrid::new(first, weekday);
                let mut next = first;
                assert_eq!(grid.first(), first);
                assert!((4..=6).contains(&grid.rows()));
                for row in 0..grid.rows() {
                    for column in 0..7 {
                        if let Some(day) = grid.date_at(row, column) {
                            assert_eq!(day, next);
                            assert_eq!(day.weekday().days_since(weekday), column);
                            next = day.succ_opt().unwrap();
                        }
                    }
                }
                assert_eq!(grid.last(), next.pred_opt().unwrap());
                assert_eq!(next.day(), 1);
                assert_ne!(next.month(), month);
                assert_eq!(grid.date_at(grid.rows(), 0), None);
                assert_eq!(grid.date_at(0, 7), None);
            }
        }
    }
    assert_eq!(MonthGrid::new(date("2027-02-08"), Weekday::Mon).rows(), 4);
    assert_eq!(MonthGrid::new(date("2027-05-08"), Weekday::Mon).rows(), 6);
}
