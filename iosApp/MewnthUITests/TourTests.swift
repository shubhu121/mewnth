import XCTest

/// Walks through the app and its widgets, keeping a screenshot of every stop.
final class TourTests: XCTestCase {
    private let app = XCUIApplication()
    private let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")

    override func setUp() { continueAfterFailure = true }

    func test1_events() {
        app.launch()
        shoot("app-first-launch")
        for title in ["Dentist", "Lunch with Mia"] {
            tap("New event")
            let field = app.textFields.firstMatch
            if field.waitForExistence(timeout: 5) { field.tap() }
            app.typeText(title)
            shoot("app-editor")
            tap("Save")
            sleep(2)
        }
        shoot("app-with-events")
    }

    func test2_themes() {
        for theme in ["doodle", "meadow", "peekaboo", "riso", "pantry"] {
            app.launchArguments = ["-theme", theme]
            app.launch()
            sleep(3)
            shoot("app-\(theme)")
            app.swipeLeft(velocity: .fast)
            sleep(2)
            shoot("app-\(theme)-next")
            app.swipeRight(velocity: .fast)
            sleep(1)
        }
    }

    func test3_sheets() {
        app.launchArguments = []
        app.launch()
        for name in ["Themes", "Settings", "Stickers"] {
            tap(name)
            sleep(2)
            shoot("app-\(name.lowercased())")
            if name == "Stickers" { tap("Close") } else { app.swipeDown(velocity: .fast) }
            sleep(1)
        }
    }

    func test4_widgets() {
        app.launch()
        sleep(3)
        XCUIDevice.shared.press(.home)
        sleep(2)
        for name in ["Today", "Coming up", "Month"] { addWidget(name) }
        XCUIDevice.shared.press(.home)
        sleep(6)
        shoot("home-widgets")
        springboard.swipeLeft()
        sleep(2)
        shoot("home-widgets-page-2")
    }

    private func addWidget(_ name: String) {
        let empty = springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.72))
        empty.press(forDuration: 2)
        if springboard.buttons["Edit Home Screen"].waitForExistence(timeout: 2) { springboard.buttons["Edit Home Screen"].tap() }
        guard press("Edit"), press("Add Widget") else { return miss("widget menu for \(name)") }
        let search = springboard.searchFields.firstMatch
        guard search.waitForExistence(timeout: 8) else { return miss("widget search for \(name)") }
        search.tap()
        search.typeText("Mewnth")
        sleep(2)
        let result = springboard.cells.matching(NSPredicate(format: "label CONTAINS 'Mewnth'")).firstMatch
        guard result.waitForExistence(timeout: 5) else { return miss("Mewnth in the widget list") }
        result.tap()
        sleep(2)
        for _ in 0..<3 where !springboard.staticTexts[name].isHittable {
            springboard.swipeLeft()
            sleep(1)
        }
        shoot("widget-gallery-\(name)")
        let add = springboard.buttons.matching(NSPredicate(format: "label CONTAINS 'Add Widget'")).firstMatch
        guard add.waitForExistence(timeout: 4) else { return miss("add button for \(name)") }
        add.tap()
        sleep(2)
        XCUIDevice.shared.press(.home)
        sleep(1)
    }

    private func press(_ label: String) -> Bool {
        let button = springboard.buttons[label].firstMatch
        guard button.waitForExistence(timeout: 5) else { return false }
        button.tap()
        return true
    }

    private func tap(_ label: String) {
        let element = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label)).firstMatch
        guard element.waitForExistence(timeout: 8) else { return miss(label) }
        element.tap()
    }

    private func miss(_ what: String) {
        shoot("missing-\(what)")
        let tree = XCTAttachment(string: springboard.debugDescription + app.debugDescription)
        tree.name = "tree-\(what)"
        tree.lifetime = .keepAlways
        add(tree)
        XCTFail("Could not find \(what)")
        XCUIDevice.shared.press(.home)
    }

    private func shoot(_ name: String) {
        let picture = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        picture.name = name
        picture.lifetime = .keepAlways
        add(picture)
    }
}
