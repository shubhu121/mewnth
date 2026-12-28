import SwiftUI
import WidgetKit

enum WidgetKind {
    case today, upcoming, month
}

struct CalendarWidgetView: View {
    let kind: WidgetKind
    let entry: CalendarEntry
    @Environment(\.displayScale) private var scale
    @Environment(\.layoutDirection) private var direction

    var body: some View {
        let content = entry.content
        GeometryReader { proxy in
            let painter = WidgetPainter(
                content: content,
                art: ThemePack.image("\(content.theme.id)/\(content.style.art)", width: min(proxy.size.width * scale, 1000)),
                rightToLeft: direction == .rightToLeft
            )
            Canvas { context, size in painter.paint(kind, in: context, size: size) }
                .environment(\.layoutDirection, .leftToRight)
                .accessibilityLabel(content.today.formatted(.dateTime.weekday(.wide).day().month(.wide)))
            buttons(painter, proxy.size).environment(\.layoutDirection, .leftToRight)
        }
        .containerBackground(for: .widget) { content.style.paper.color }
        .widgetURL(content.link(content.today))
    }

    @ViewBuilder
    private func buttons(_ painter: WidgetPainter, _ size: CGSize) -> some View {
        let content = entry.content
        switch kind {
        case .today:
            EmptyView()
        case .upcoming:
            ForEach(Array(painter.rows(size).enumerated()), id: \.offset) { index, row in
                button(max(content.upcoming[index].start, content.today), row)
                    .accessibilityLabel(content.upcoming[index].title)
            }
        case .month:
            let grid = painter.monthGrid(size)
            ForEach(1...content.dayCount, id: \.self) { day in
                button(content.date(day: day), painter.cell(day, in: grid))
                    .accessibilityLabel(content.date(day: day).formatted(.dateTime.day().month(.wide)))
            }
        }
    }

    private func button(_ date: Date, _ frame: CGRect) -> some View {
        Link(destination: entry.content.link(date)) { Color.clear.contentShape(Rectangle()) }
            .frame(width: frame.width, height: frame.height)
            .position(x: frame.midX, y: frame.midY)
    }
}
