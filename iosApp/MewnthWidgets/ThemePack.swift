import CoreText
import ImageIO
import SwiftUI

/// The same theme packs the app uses, read from the app's bundle so they ship only once.
struct ThemePack: Decodable {
    struct Fonts: Decodable {
        let title: String
        let grid: String
    }

    let id: String
    let layout: String
    let fonts: Fonts
    let months: [MonthStyle]

    private static let root: URL = Bundle.main.bundleURL
        .deletingLastPathComponent().deletingLastPathComponent()
        .appending(path: "compose-resources/composeResources/app.mewnth.resources/files/themes")

    static func load(_ id: String) -> ThemePack {
        let decoder = JSONDecoder()
        for candidate in [id, "doodle"] {
            if let data = try? Data(contentsOf: root.appending(path: "\(candidate)/theme.json")),
                let pack = try? decoder.decode(ThemePack.self, from: data) {
                return pack
            }
        }
        fatalError("No theme packs in the app bundle")
    }

    /// Decodes at the size it is drawn at. Widget extensions are stopped at about 30 MB.
    static func image(_ path: String, width: CGFloat) -> CGImage? {
        guard let source = CGImageSourceCreateWithURL(root.appending(path: path) as CFURL, nil) else { return nil }
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceThumbnailMaxPixelSize: width,
        ]
        return CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
    }

    func gridFont(_ size: CGFloat) -> Font { Font(font(fonts.grid, size)) }

    func titleFont(_ size: CGFloat) -> Font { Font(font(fonts.title, size)) }

    /// The month's own lettering, unless it lacks a character of the title.
    func titleFont(_ size: CGFloat, for title: String, style: MonthStyle) -> Font {
        guard let file = style.titleFont else { return titleFont(size) }
        let own = font(file, size)
        let characters = Array(title.utf16)
        var glyphs = [CGGlyph](repeating: 0, count: characters.count)
        return CTFontGetGlyphsForCharacters(own, characters, &glyphs, characters.count) ? Font(own) : titleFont(size)
    }

    private func font(_ file: String, _ size: CGFloat) -> CTFont {
        let url = Self.root.appending(path: "\(id)/\(file)") as CFURL
        let found = CTFontManagerCreateFontDescriptorsFromURL(url) as? [CTFontDescriptor]
        guard let descriptor = found?.first else { return CTFontCreateWithName("Helvetica" as CFString, size, nil) }
        return CTFontCreateWithFontDescriptor(descriptor, size, nil)
    }
}

struct MonthStyle: Decodable {
    let art: String
    let titleFont: String?
    let paper: HexColor
    let ink: HexColor
    let accent: HexColor
    let weekend: HexColor
    let todayFill: HexColor
    let todayInk: HexColor
    let backdrop: HexColor
}

struct HexColor: Decodable {
    let color: Color
    let luminance: Double

    init(from decoder: Decoder) throws {
        let text = try decoder.singleValueContainer().decode(String.self)
        let value = UInt32(text.dropFirst(), radix: 16) ?? 0
        let channels = [16, 8, 0].map { Double((value >> UInt32($0)) & 0xFF) / 255 }
        color = Color(red: channels[0], green: channels[1], blue: channels[2])
        let linear = channels.map { $0 <= 0.04045 ? $0 / 12.92 : pow(($0 + 0.055) / 1.055, 2.4) }
        luminance = 0.2126 * linear[0] + 0.7152 * linear[1] + 0.0722 * linear[2]
    }

    func contrast(with other: HexColor) -> Double {
        (max(luminance, other.luminance) + 0.05) / (min(luminance, other.luminance) + 0.05)
    }
}
