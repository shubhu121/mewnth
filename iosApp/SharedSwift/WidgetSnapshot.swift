import Foundation

/// What the app leaves in the shared container for its widgets.
struct WidgetSnapshot: Codable {
    struct Event: Codable {
        let title: String
        let start: String
        var minute: Int?
        let end: String
    }

    struct Sticker: Codable {
        let date: String
        let image: String
        let tilt: Double
    }

    var theme = "doodle"
    var weekStart = 1
    var weekend = [6, 7]
    var phoneCalendars = false
    var hiddenCalendars: [String] = []
    var events: [Event] = []
    var stickers: [Sticker] = []

    private static let group = "group.app.mewnth"

    private static var file: URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)?.appending(path: "widget.json")
    }

    static func write(_ json: String) {
        guard let file else { return }
        try? Data(json.utf8).write(to: file, options: .atomic)
    }

    static func read() -> WidgetSnapshot {
        guard let file, let data = try? Data(contentsOf: file) else { return WidgetSnapshot() }
        return (try? JSONDecoder().decode(WidgetSnapshot.self, from: data)) ?? WidgetSnapshot()
    }
}
