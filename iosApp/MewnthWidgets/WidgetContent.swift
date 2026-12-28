import EventKit
import Foundation

/// Everything one widget shows on one day.
struct WidgetContent {
    struct Event {
        let title: String
        let start: Date
        let end: Date
        let allDay: Bool
    }

    let today: Date
    let theme: ThemePack
    let weekStart: Int
    let weekend: Set<Int>
    let upcoming: [Event]
    let counts: [Int: Int]
    let stickers: [Int: WidgetSnapshot.Sticker]
    let calendar: Calendar

    init(on date: Date, snapshot: WidgetSnapshot, themeId: String) {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .current
        self.calendar = calendar
        today = calendar.startOfDay(for: date)
        theme = ThemePack.load(themeId)
        weekStart = snapshot.weekStart
        weekend = Set(snapshot.weekend)

        let month = calendar.dateInterval(of: .month, for: today)!
        let horizon = max(month.end, calendar.date(byAdding: .day, value: 60, to: today)!)
        var events = snapshot.events.compactMap { Self.event($0, calendar) }
        if snapshot.phoneCalendars {
            events += Self.phoneEvents(from: month.start, to: horizon, hidden: Set(snapshot.hiddenCalendars))
        }
        events = events.filter { $0.start < horizon && $0.end >= month.start }
            .sorted { ($0.start, $0.allDay ? 0 : 1) < ($1.start, $1.allDay ? 0 : 1) }
        let now = today
        upcoming = Array(events.filter { calendar.startOfDay(for: $0.end) >= now }.prefix(4))

        var counts: [Int: Int] = [:]
        for event in events {
            var day = max(calendar.startOfDay(for: event.start), month.start)
            while day <= event.end && day < month.end {
                counts[calendar.component(.day, from: day), default: 0] += 1
                day = calendar.date(byAdding: .day, value: 1, to: day)!
            }
        }
        self.counts = counts

        let prefix = Self.key(today, calendar).prefix(8)
        stickers = Dictionary(
            snapshot.stickers.filter { $0.date.hasPrefix(prefix) }.compactMap { sticker in
                Int(sticker.date.suffix(2)).map { ($0, sticker) }
            },
            uniquingKeysWith: { $1 }
        )
    }

    var day: Int { calendar.component(.day, from: today) }
    var month: Int { calendar.component(.month, from: today) }
    var year: Int { calendar.component(.year, from: today) }
    var style: MonthStyle { theme.months[month - 1] }

    var dayCount: Int { calendar.range(of: .day, in: .month, for: today)!.count }

    var leadingBlanks: Int {
        let first = calendar.dateInterval(of: .month, for: today)!.start
        return (isoWeekday(first) - weekStart + 7) % 7
    }

    var rows: Int { (leadingBlanks + dayCount + 6) / 7 }

    func isWeekend(day: Int) -> Bool { weekend.contains(isoWeekday(date(day: day))) }

    func date(day: Int) -> Date {
        calendar.date(from: DateComponents(year: year, month: month, day: day))!
    }

    func link(_ date: Date) -> URL { URL(string: "mewnth://day/" + Self.key(date, calendar))! }

    private func isoWeekday(_ date: Date) -> Int { (calendar.component(.weekday, from: date) + 5) % 7 + 1 }

    private static func key(_ date: Date, _ calendar: Calendar) -> String {
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year!, parts.month!, parts.day!)
    }

    private static func event(_ event: WidgetSnapshot.Event, _ calendar: Calendar) -> Event? {
        func day(_ text: String) -> Date? {
            let parts = text.split(separator: "-").compactMap { Int($0) }
            guard parts.count == 3 else { return nil }
            return calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2]))
        }
        guard let start = day(event.start), let end = day(event.end) else { return nil }
        // The time on the clock, not minutes since midnight, which differ on the day the clocks change.
        let begin = event.minute.flatMap { calendar.date(bySettingHour: $0 / 60, minute: $0 % 60, second: 0, of: start) } ?? start
        return Event(title: event.title, start: begin, end: max(begin, end), allDay: event.minute == nil)
    }

    private static func phoneEvents(from: Date, to: Date, hidden: Set<String>) -> [Event] {
        guard EKEventStore.authorizationStatus(for: .event) == .fullAccess else { return [] }
        let store = EKEventStore()
        return store.events(matching: store.predicateForEvents(withStart: from, end: to, calendars: nil))
            .filter { !hidden.contains($0.calendar.calendarIdentifier) }
            .map { Event(title: $0.title ?? "", start: $0.startDate, end: max($0.startDate, $0.endDate - 1), allDay: $0.isAllDay) }
    }
}
