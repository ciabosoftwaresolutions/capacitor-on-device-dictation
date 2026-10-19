import Foundation

@objc public class OnDeviceDictation: NSObject {
    @objc public func echo(_ value: String) -> String {
        print(value)
        return value
    }
}
