import XCTest
@testable import OnDeviceDictationPlugin

class OnDeviceDictationTests: XCTestCase {
    func testPluginExposesMethods() {
        let names = OnDeviceDictationPlugin().pluginMethods.map(\.name)
        XCTAssertEqual(Set(names), ["isAvailable", "checkPermissions", "requestPermissions", "start", "stop"])
    }
}
