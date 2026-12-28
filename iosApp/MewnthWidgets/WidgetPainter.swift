import SwiftUI

/// Draws the widgets the way the shared WidgetPainter draws them on Android.
struct WidgetPainter {
    let content: WidgetContent
    let art: CGImage?
    let rightToLeft: Bool

    private var style: MonthStyle { content.style }
    private var theme: ThemePack { content.theme }
    private static let language = Locale(identifier: Locale.preferredLanguages.first ?? Locale.current.identifier)

    struct Grid {
        let left: CGFloat
        let top: CGFloat
        let cell: CGSize
        let weekdayCenter: CGFloat
        let digit: CGFloat
        let weekday: CGFloat
    }

    func paint(_ kind: WidgetKind, in context: GraphicsContext, size: CGSize) {
        switch kind {
        case .today: today(context, size)
        case .upcoming: upcoming(context, size)
        case .month: month(context, size)
        }
    }

    // MARK: Today

    private func today(_ context: GraphicsContext, _ size: CGSize) {
        let u = min(size.width, size.height) / 100
        let (right, bottom) = (size.width, size.height)
        let number = digits(content.day)
        let weekday = text(content.today, .dateTime.weekday(.abbreviated))
        let monthName = text(content.today, .dateTime.month(.abbreviated))
        fill(context, CGRect(origin: .zero, size: size), theme.layout == "stand" ? style.backdrop.color : style.paper.color)

        switch theme.layout {
        case "postcard":
            crop(context, CGRect(origin: .zero, size: size))
            let day = resolve(context, number, theme.titleFont(30 * u), style.ink)
            let name = resolve(context, weekday, theme.gridFont(11 * u), style.accent)
            let month = resolve(context, monthName, theme.gridFont(11 * u), style.ink)
            let words = max(width(name), width(month))
            let tag = CGRect(x: 6 * u, y: bottom - 40 * u, width: width(day) + words + 16 * u, height: 34 * u)
            context.fill(Path(roundedRect: tag, cornerRadius: 8 * u), with: .color(style.paper.color))
            letter(context, day, tag.minX + 5 * u, tag.minY + 27.5 * u)
            letter(context, name, tag.minX + width(day) + 9 * u, tag.minY + 16 * u)
            letter(context, month, tag.minX + width(day) + 9 * u, tag.minY + 27.5 * u)
        case "stand":
            let wide = min(size.width * 0.9, (bottom - 40 * u) * 16 / 9)
            let picture = CGRect(x: (right - wide) / 2, y: 4 * u, width: wide, height: wide * 9 / 16)
            let top = picture.minY + picture.height * 0.85
            let card = CGRect(x: 7 * u, y: top, width: right - 14 * u, height: bottom - top + 8 * u)
            context.fill(Path(roundedRect: card, cornerRadius: 4 * u), with: .color(style.paper.color))
            fit(context, picture)
            let middle = top + (bottom - top) * 0.56
            let day = resolve(context, number, theme.titleFont(31 * u), style.accent)
            let name = fitted(context, weekday, theme.titleFont, 13 * u, 36 * u, style.ink)
            let total = width(day) + 5 * u + width(name)
            letter(context, day, (right - total) / 2, middle + 12 * u)
            letter(context, name, (right + total) / 2, middle, .trailing)
            letter(context, fitted(context, monthName, theme.gridFont, 11 * u, 36 * u, style.ink), (right + total) / 2, middle + 12 * u, .trailing)
        case "split":
            crop(context, CGRect(x: 0, y: 0, width: right, height: bottom - 42 * u))
            letter(context, resolve(context, number, theme.titleFont(42 * u), style.ink), 6 * u, bottom - 7 * u)
            letter(context, fitted(context, weekday.uppercased(), theme.titleFont, 16 * u, 40 * u, style.accent), right - 7 * u, bottom - 23 * u, .trailing)
            letter(context, fitted(context, monthName.uppercased(), theme.gridFont, 13 * u, 40 * u, style.ink), right - 7 * u, bottom - 8 * u, .trailing)
        case "strip":
            fit(context, CGRect(x: right - 72 * u, y: bottom - 72 * u, width: 76 * u, height: 76 * u))
            letter(context, fitted(context, fullMonth, monthFont, 20 * u, right - 14 * u, style.accent), 7 * u, 23 * u)
            letter(context, resolve(context, number, theme.gridFont(36 * u), style.ink), 7 * u, bottom - 22 * u)
            letter(context, fitted(context, weekday, theme.gridFont, 11 * u, 34 * u, style.ink), 7 * u, bottom - 8 * u)
        default:
            fit(context, CGRect(x: 4 * u, y: 5 * u, width: right - 8 * u, height: bottom - 46 * u))
            let day = resolve(context, number, theme.titleFont(36 * u), style.accent)
            let center = CGPoint(x: 12 * u + max(width(day), 26 * u) / 2, y: bottom - 23 * u)
            letter(context, day, center.x, center.y + 12.5 * u, .center)
            penRing(context, center, 19 * u, style.todayFill.color, 2.2 * u)
            letter(context, fitted(context, weekday, theme.titleFont, 17 * u, 40 * u, style.ink), right - 9 * u, bottom - 21 * u, .trailing)
            letter(context, fitted(context, monthName, theme.gridFont, 11 * u, 40 * u, style.ink), right - 9 * u, bottom - 9 * u, .trailing)
        }
        if let sticker = content.stickers[content.day] {
            stick(context, sticker, CGPoint(x: right - 15 * u, y: 15 * u), 25 * u)
        }
    }

    // MARK: Upcoming

    private func stamp(_ size: CGSize) -> CGSize { CGSize(width: min(size.height, size.width * 0.46), height: size.height) }

    private func listArea(_ size: CGSize) -> CGRect {
        let stamp = stamp(size)
        return CGRect(
            x: rightToLeft ? 14 : stamp.width + 12, y: 34,
            width: size.width - stamp.width - 26, height: size.height - 42
        )
    }

    func rows(_ size: CGSize) -> [CGRect] {
        let list = listArea(size)
        let count = min(max(1, Int(list.height / 38)), content.upcoming.count)
        return (0..<count).map { CGRect(x: list.minX, y: list.minY + CGFloat($0) * 38, width: list.width, height: 38) }
    }

    private func upcoming(_ context: GraphicsContext, _ size: CGSize) {
        let stamp = stamp(size)
        let ground = theme.layout == "stand" ? style.backdrop : style.paper
        fill(context, CGRect(origin: .zero, size: size), ground.color)
        var corner = context
        corner.translateBy(x: rightToLeft ? size.width - stamp.width : 0, y: 0)
        corner.clip(to: Path(CGRect(origin: .zero, size: stamp)))
        today(corner, stamp)

        let list = listArea(size)
        let ink = readable(on: ground, [style.ink, style.accent])
        let accent = readable(on: ground, [style.accent, style.weekend, style.ink])
        let x = rightToLeft ? list.maxX : list.minX
        let side: HorizontalAlignment = rightToLeft ? .trailing : .leading
        let heading = text(content.today, .dateTime.weekday(.wide).day().month(.wide))
        letter(context, fitted(context, heading, theme.gridFont, 13, list.width, accent), x, 24, side)
        if content.upcoming.isEmpty {
            letter(context, fitted(context, "Nothing written here yet.", theme.gridFont, 14, list.width, ink), x, list.minY + 24, side)
        }
        for (event, row) in zip(content.upcoming, rows(size)) {
            letter(context, trimmed(context, event.title, theme.gridFont(15), list.width, ink), x, row.minY + 17, side)
            var quiet = context
            quiet.opacity = 0.78
            letter(quiet, trimmed(context, when(event), theme.gridFont(11.5), list.width, ink), x, row.minY + 31, side)
        }
    }

    private func when(_ event: WidgetContent.Event) -> String {
        let time = event.allDay ? "All day" : event.start.formatted(date: .omitted, time: .shortened)
        let day = content.calendar.startOfDay(for: event.start)
        if day <= content.today { return time }
        if day == content.calendar.date(byAdding: .day, value: 1, to: content.today) { return "Tomorrow, \(time)" }
        return text(day, .dateTime.weekday(.abbreviated).day().month(.abbreviated)) + ", " + time
    }

    // MARK: Month

    private func titleBaseline(_ size: CGSize) -> CGFloat { size.height * 0.425 }

    private func datesArea(_ size: CGSize) -> CGRect {
        let side = size.width * 0.04
        let top = titleBaseline(size) + size.height * 0.02
        return CGRect(x: side, y: top, width: size.width - side * 2, height: size.height * 0.975 - top)
    }

    func monthGrid(_ size: CGSize) -> Grid {
        let area = datesArea(size)
        let header = area.height * 0.115
        let cell = CGSize(width: area.width / 7, height: (area.height - header) / CGFloat(max(5, content.rows)))
        let unit = min(cell.width, cell.height)
        return Grid(
            left: area.minX, top: area.minY + header, cell: cell, weekdayCenter: area.minY + header * 0.45,
            digit: unit * 0.56, weekday: min(unit * 0.42, header * 0.8)
        )
    }

    func cell(_ day: Int, in grid: Grid) -> CGRect {
        let index = content.leadingBlanks + day - 1
        let column = rightToLeft ? 6 - index % 7 : index % 7
        return CGRect(
            origin: CGPoint(x: grid.left + CGFloat(column) * grid.cell.width, y: grid.top + CGFloat(index / 7) * grid.cell.height),
            size: grid.cell
        )
    }

    private func month(_ context: GraphicsContext, _ size: CGSize) {
        let picture = CGRect(x: 0, y: 0, width: size.width, height: size.height * 0.34)
        let dates = datesArea(size)
        fill(context, CGRect(origin: .zero, size: size), theme.layout == "stand" ? style.backdrop.color : style.paper.color)
        switch theme.layout {
        case "stand":
            let wide = min(size.width * 0.94, picture.height * 16 / 9)
            let cats = CGRect(x: (size.width - wide) / 2, y: picture.maxY - wide * 9 / 16 + 6, width: wide, height: wide * 9 / 16)
            let card = CGRect(x: 8, y: cats.minY + cats.height * 0.85, width: size.width - 16, height: size.height)
            context.fill(Path(roundedRect: card, cornerRadius: 8), with: .color(style.paper.color))
            fit(context, cats)
        case "postcard":
            var window = context
            window.clip(to: Path(roundedRect: picture.insetBy(dx: 7, dy: 7), cornerRadius: 14))
            crop(window, picture.insetBy(dx: 7, dy: 7), bias: 0.3)
        case "split":
            crop(context, picture, bias: 0.3)
        case "strip":
            fit(context, picture.insetBy(dx: 0, dy: -picture.height * 0.08))
        default:
            fit(context, picture.insetBy(dx: 4, dy: 4))
        }

        let titleSize = size.height * 0.075
        let inset = dates.width * 0.025
        let name = theme.layout == "split" ? fullMonth.uppercased() : fullMonth
        let year = resolve(context, digits(content.year), theme.gridFont(titleSize * 0.62), style.ink)
        let title = fitted(
            context, name, monthFont, titleSize, dates.width - width(year) - inset * 4,
            theme.layout == "split" ? style.ink : style.accent
        )
        let (start, end) = rightToLeft ? (dates.maxX - inset, dates.minX + inset) : (dates.minX + inset, dates.maxX - inset)
        letter(context, title, start, titleBaseline(size), rightToLeft ? .trailing : .leading)
        letter(context, year, end, titleBaseline(size), rightToLeft ? .leading : .trailing)
        grid(context, monthGrid(size))
    }

    private func grid(_ context: GraphicsContext, _ grid: Grid) {
        var calendar = content.calendar
        calendar.locale = Self.language
        for column in 0..<7 {
            let weekday = (content.weekStart - 1 + column) % 7 + 1
            let symbol = (theme.layout == "split" ? calendar.shortStandaloneWeekdaySymbols : calendar.veryShortStandaloneWeekdaySymbols)[weekday % 7]
            let slot = CGFloat(rightToLeft ? 6 - column : column)
            let ink = content.weekend.contains(weekday) ? style.weekend : style.ink
            letter(
                context, fitted(context, symbol, theme.gridFont, grid.weekday, grid.cell.width * 0.92, ink),
                grid.left + (slot + 0.5) * grid.cell.width, grid.weekdayCenter + grid.weekday * 0.35, .center
            )
        }
        for day in 1...content.dayCount {
            let cell = cell(day, in: grid)
            let center = CGPoint(x: cell.midX, y: cell.midY)
            let unit = min(cell.width, cell.height)
            let isToday = day == content.day
            let isWeekend = content.isWeekend(day: day)
            if isWeekend, !isToday, theme.layout == "postcard" {
                tile(context, center, unit * 0.84, style.weekend.color.opacity(0.16))
            }
            if isToday { todayMark(context, center, unit) }
            let onMark = isToday && theme.layout != "card"
            let ink = onMark ? style.todayInk : isToday ? style.todayFill : isWeekend ? style.weekend : style.ink
            letter(context, resolve(context, digits(day), theme.gridFont(grid.digit), ink), center.x, center.y + grid.digit * 0.35, .center)
            if let count = content.counts[day] {
                let color = onMark && theme.layout == "postcard" ? style.todayInk.color : style.accent.color
                let shown = min(count, 3)
                for index in 0..<shown {
                    let x = center.x + (CGFloat(index) - CGFloat(shown - 1) / 2) * unit * 0.15
                    let dot = CGRect(x: x - unit * 0.05, y: center.y + unit * 0.35, width: unit * 0.1, height: unit * 0.1)
                    context.fill(theme.layout == "split" ? Path(dot) : Path(ellipseIn: dot), with: .color(color))
                }
            }
        }
        for (day, sticker) in content.stickers {
            let cell = cell(day, in: grid)
            let unit = min(cell.width, cell.height)
            if day == content.day {
                stick(context, sticker, CGPoint(x: cell.midX + unit * 0.42, y: cell.midY - unit * 0.36), unit * 0.72)
            } else {
                stick(context, sticker, CGPoint(x: cell.midX + unit * 0.08, y: cell.midY - unit * 0.06), unit * 1.2)
            }
        }
    }

    private func todayMark(_ context: GraphicsContext, _ center: CGPoint, _ unit: CGFloat) {
        let color = style.todayFill.color
        switch theme.layout {
        case "card":
            penRing(context, center, unit * 0.46, color, unit * 0.065)
        case "postcard":
            tile(context, center, unit * 0.88, color)
        case "stand":
            let r = unit * 0.44
            var cat = Path(ellipseIn: CGRect(x: center.x - r * 1.04, y: center.y - r * 0.86, width: r * 2.08, height: r * 1.84))
            for side in [-1.0, 1.0] {
                cat.move(to: CGPoint(x: center.x + side * r * 0.98, y: center.y - r * 0.10))
                cat.addLine(to: CGPoint(x: center.x + side * r * 0.90, y: center.y - r * 1.24))
                cat.addLine(to: CGPoint(x: center.x + side * r * 0.16, y: center.y - r * 0.76))
                cat.closeSubpath()
            }
            context.fill(cat, with: .color(color))
        default:
            let r = unit * 0.46
            context.fill(Path(ellipseIn: CGRect(x: center.x - r, y: center.y - r, width: r * 2, height: r * 2)), with: .color(color))
        }
    }

    // MARK: Drawing

    private var fullMonth: String {
        var calendar = content.calendar
        calendar.locale = Self.language
        return calendar.standaloneMonthSymbols[content.month - 1]
    }

    private func monthFont(_ size: CGFloat) -> Font { theme.titleFont(size, for: fullMonth, style: style) }

    private func digits(_ value: Int) -> String { value.formatted(.number.grouping(.never).locale(Self.language)) }

    private func text(_ date: Date, _ format: Date.FormatStyle) -> String { date.formatted(format.locale(Self.language)) }

    private func readable(on ground: HexColor, _ inks: [HexColor]) -> HexColor {
        inks.first { $0.contrast(with: ground) >= 4.5 } ?? inks.max { $0.contrast(with: ground) < $1.contrast(with: ground) }!
    }

    private func resolve(_ context: GraphicsContext, _ text: String, _ font: Font, _ color: HexColor) -> GraphicsContext.ResolvedText {
        context.resolve(Text(verbatim: text).font(font).foregroundStyle(color.color))
    }

    /// Shrinks the text until it fits.
    private func fitted(
        _ context: GraphicsContext, _ text: String, _ font: (CGFloat) -> Font, _ size: CGFloat, _ limit: CGFloat, _ color: HexColor
    ) -> GraphicsContext.ResolvedText {
        let full = resolve(context, text, font(size), color)
        let natural = width(full)
        return natural <= limit ? full : resolve(context, text, font(size * limit / natural * 0.99), color)
    }

    /// Cuts the text with an ellipsis until it fits.
    private func trimmed(_ context: GraphicsContext, _ text: String, _ font: Font, _ limit: CGFloat, _ color: HexColor) -> GraphicsContext.ResolvedText {
        var shown = resolve(context, text, font, color)
        var rest = Substring(text)
        while width(shown) > limit, !rest.isEmpty {
            rest = rest.dropLast()
            shown = resolve(context, rest.trimmingCharacters(in: .whitespaces) + "…", font, color)
        }
        return shown
    }

    private func width(_ text: GraphicsContext.ResolvedText) -> CGFloat { text.measure(in: Self.unbounded).width }

    private static let unbounded = CGSize(width: 10_000, height: 10_000)

    private func letter(
        _ context: GraphicsContext, _ text: GraphicsContext.ResolvedText, _ x: CGFloat, _ baseline: CGFloat,
        _ side: HorizontalAlignment = .leading
    ) {
        let size = text.measure(in: Self.unbounded)
        let left = side == .leading ? x : side == .trailing ? x - size.width : x - size.width / 2
        context.draw(text, in: CGRect(origin: CGPoint(x: left, y: baseline - text.firstBaseline(in: size)), size: size))
    }

    private func fill(_ context: GraphicsContext, _ rect: CGRect, _ color: Color) { context.fill(Path(rect), with: .color(color)) }

    private func tile(_ context: GraphicsContext, _ center: CGPoint, _ side: CGFloat, _ color: Color) {
        let rect = CGRect(x: center.x - side / 2, y: center.y - side / 2, width: side, height: side)
        context.fill(Path(roundedRect: rect, cornerRadius: side * 0.24), with: .color(color))
    }

    private func penRing(_ context: GraphicsContext, _ center: CGPoint, _ radius: CGFloat, _ color: Color, _ line: CGFloat) {
        var path = Path()
        for step in 0...40 {
            let turn = CGFloat(step) / 40
            let angle = -1.1 + turn * 2.18 * .pi
            let r = radius * (1 + 0.05 * sin(angle * 2 + 0.6) + 0.10 * (turn - 0.5))
            let point = CGPoint(x: center.x + r * 1.06 * cos(angle), y: center.y + r * 0.98 * sin(angle))
            if step == 0 { path.move(to: point) } else { path.addLine(to: point) }
        }
        context.stroke(path, with: .color(color), style: StrokeStyle(lineWidth: line, lineCap: .round, lineJoin: .round))
    }

    private func fit(_ context: GraphicsContext, _ bounds: CGRect) {
        guard let art else { return }
        place(context, art, bounds, scale: min(bounds.width / CGFloat(art.width), bounds.height / CGFloat(art.height)))
    }

    private func crop(_ context: GraphicsContext, _ bounds: CGRect, bias: CGFloat = 0.5) {
        guard let art else { return }
        var window = context
        window.clip(to: Path(bounds))
        place(window, art, bounds, scale: max(bounds.width / CGFloat(art.width), bounds.height / CGFloat(art.height)), bias: bias)
    }

    private func place(_ context: GraphicsContext, _ image: CGImage, _ bounds: CGRect, scale: CGFloat, bias: CGFloat = 0.5) {
        let size = CGSize(width: CGFloat(image.width) * scale, height: CGFloat(image.height) * scale)
        let origin = CGPoint(x: bounds.midX - size.width / 2, y: bounds.minY + (bounds.height - size.height) * bias)
        context.draw(Image(decorative: image, scale: 1), in: CGRect(origin: origin, size: size))
    }

    private func stick(_ context: GraphicsContext, _ sticker: WidgetSnapshot.Sticker, _ center: CGPoint, _ side: CGFloat) {
        guard let image = ThemePack.image(sticker.image, width: 160) else { return }
        var turned = context
        turned.translateBy(x: center.x, y: center.y)
        turned.rotate(by: .degrees(sticker.tilt))
        place(turned, image, CGRect(x: -side / 2, y: -side / 2, width: side, height: side), scale: side / CGFloat(max(image.width, image.height)))
    }
}
