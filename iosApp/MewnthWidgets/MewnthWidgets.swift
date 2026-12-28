import AppIntents
import SwiftUI
import WidgetKit

@main
struct MewnthWidgets: WidgetBundle {
    var body: some Widget {
        TodayWidget()
        UpcomingWidget()
        MonthWidget()
    }
}

enum WidgetTheme: String, AppEnum {
    case app, doodle, meadow, peekaboo, riso, pantry

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Theme"
    static let caseDisplayRepresentations: [WidgetTheme: DisplayRepresentation] = [
        .app: "Same as the app",
        .doodle: "Doodle",
        .meadow: "Meadow",
        .peekaboo: "Peekaboo",
        .riso: "Riso",
        .pantry: "Pantry",
    ]
}

struct ThemeIntent: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "Widget theme"

    @Parameter(title: "Theme", default: .app)
    var theme: WidgetTheme
}

struct TodayWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "today", intent: ThemeIntent.self, provider: CalendarProvider()) {
            CalendarWidgetView(kind: .today, entry: $0)
        }
        .configurationDisplayName("Today")
        .description("Today’s date with this month’s art.")
        .supportedFamilies([.systemSmall])
        .contentMarginsDisabled()
    }
}

struct UpcomingWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "upcoming", intent: ThemeIntent.self, provider: CalendarProvider()) {
            CalendarWidgetView(kind: .upcoming, entry: $0)
        }
        .configurationDisplayName("Coming up")
        .description("Today and your next events.")
        .supportedFamilies([.systemMedium])
        .contentMarginsDisabled()
    }
}

struct MonthWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "month", intent: ThemeIntent.self, provider: CalendarProvider()) {
            CalendarWidgetView(kind: .month, entry: $0)
        }
        .configurationDisplayName("Month")
        .description("The whole month. Tap a day to open it.")
        .supportedFamilies([.systemLarge])
        .contentMarginsDisabled()
    }
}

struct CalendarEntry: TimelineEntry {
    let date: Date
    let content: WidgetContent
}

struct CalendarProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> CalendarEntry { entry(on: .now, WidgetSnapshot.read(), theme: .app) }

    func snapshot(for intent: ThemeIntent, in context: Context) async -> CalendarEntry {
        entry(on: .now, WidgetSnapshot.read(), theme: intent.theme)
    }

    /// One entry now and one for each coming midnight, so the date turns without the app running.
    func timeline(for intent: ThemeIntent, in context: Context) async -> Timeline<CalendarEntry> {
        let snapshot = WidgetSnapshot.read()
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: .now)
        let midnights = (1...6).compactMap { calendar.date(byAdding: .day, value: $0, to: today) }
        let entries = ([Date.now] + midnights).map { entry(on: $0, snapshot, theme: intent.theme) }
        return Timeline(entries: entries, policy: .atEnd)
    }

    private func entry(on date: Date, _ snapshot: WidgetSnapshot, theme: WidgetTheme) -> CalendarEntry {
        let id = theme == .app ? snapshot.theme : theme.rawValue
        return CalendarEntry(date: date, content: WidgetContent(on: date, snapshot: snapshot, themeId: id))
    }
}
