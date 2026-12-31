import Carbon.HIToolbox
import EdgepadCore

/// The keyboard layout in use, read through `UCKeyTranslate` and read again when the input source changes. Main
/// thread only.
final class CurrentLayout: NSObject {
    static let shared = CurrentLayout()

    private(set) var layout = CurrentLayout.read()

    override private init() {
        super.init()
        DistributedNotificationCenter.default().addObserver(
            self, selector: #selector(changed),
            name: NSNotification.Name(kTISNotifySelectedKeyboardInputSourceChanged as String), object: nil)
    }

    @objc private func changed() {
        layout = Self.read()
    }

    private static func read() -> KeyboardLayout {
        guard let source = TISCopyCurrentKeyboardLayoutInputSource()?.takeRetainedValue(),
            let pointer = TISGetInputSourceProperty(source, kTISPropertyUnicodeKeyLayoutData)
        else { return KeyboardLayout([:]) }
        let data = Unmanaged<CFData>.fromOpaque(pointer).takeUnretainedValue() as Data
        var characters: [UInt16: Character] = [:]
        data.withUnsafeBytes { bytes in
            guard let keys = bytes.bindMemory(to: UCKeyboardLayout.self).baseAddress else { return }
            for code in KeyboardLayout.usCharacters.keys {
                var deadKeys: UInt32 = 0
                var length = 0
                var units = [UniChar](repeating: 0, count: 4)
                let status = UCKeyTranslate(
                    keys, code, UInt16(kUCKeyActionDisplay), 0, UInt32(LMGetKbdType()),
                    OptionBits(kUCKeyTranslateNoDeadKeysMask), &deadKeys, units.count, &length, &units)
                if status == noErr, length == 1, let scalar = Unicode.Scalar(units[0]) {
                    characters[code] = Character(scalar)
                }
            }
        }
        return KeyboardLayout(characters)
    }
}
