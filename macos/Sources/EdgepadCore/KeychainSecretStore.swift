import Foundation
import Security

/// The Mac's `SecretStore`: one generic-password item per name in the user's Keychain, service
/// `me.akshitbansal.edgepad`, account = the name, readable once the Mac has been unlocked since it started (so a phone
/// can resume under a locked screen) and never synced to another device. Nothing here throws or logs the value: a
/// failure reads as "no secret" (`get` is nil) or "not saved" (`set` is false), and only the OSStatus is logged.
public final class KeychainSecretStore: SecretStore {
    public static let defaultService = "me.akshitbansal.edgepad"

    private static let maxName = 100

    // After the first unlock since the Mac started, not only while unlocked: a phone resuming under a locked screen
    // must not read as a lost key and be told to pair again. Still this Mac only, never synced. Computed, as a
    // CFString constant is not Sendable.
    private static var accessible: CFString { kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly }

    private let service: String

    /// - Parameter service: The Keychain service the items live under; tests pass their own so they never touch the
    ///   app's.
    public init(service: String = KeychainSecretStore.defaultService) {
        self.service = service
    }

    public func get(_ name: String) -> String? {
        (try? lookup(name).get()) ?? nil
    }

    public func lookup(_ name: String) -> Result<String?, SecretReadError> {
        guard Self.valid(name) else { return .success(nil) }
        var query = base(name)
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var found: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &found)
        if status == errSecItemNotFound { return .success(nil) }
        guard status == errSecSuccess, let data = found as? Data, let text = String(data: data, encoding: .utf8) else {
            Log.write("The Keychain could not be read: \(status)")
            return .failure(SecretReadError())
        }
        return .success(text)
    }

    public func set(_ name: String, _ value: String) -> Bool {
        guard Self.valid(name) else { return false }
        let data = Data(value.utf8)
        // The accessibility class goes with every update, so an item saved by an older build moves to it too.
        let changes: [String: Any] = [kSecValueData as String: data, kSecAttrAccessible as String: Self.accessible]
        let update = SecItemUpdate(base(name) as CFDictionary, changes as CFDictionary)
        if update == errSecSuccess { return true }
        guard update == errSecItemNotFound else {
            Log.write("The Keychain item could not be replaced: \(update)")
            return false
        }
        var item = base(name)
        item[kSecValueData as String] = data
        item[kSecAttrAccessible as String] = Self.accessible
        let status = SecItemAdd(item as CFDictionary, nil)
        guard status == errSecSuccess else {
            Log.write("The Keychain item could not be saved: \(status)")
            return false
        }
        return true
    }

    public func delete(_ name: String) {
        guard Self.valid(name) else { return }
        let status = SecItemDelete(base(name) as CFDictionary)
        if status != errSecSuccess && status != errSecItemNotFound {
            Log.write("The Keychain item could not be removed: \(status)")
        }
    }

    private func base(_ name: String) -> [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: name,
        ]
    }

    private static func valid(_ name: String) -> Bool {
        (1...maxName).contains(name.utf8.count)
            && name.unicodeScalars.allSatisfy { $0.value > 0x20 && $0.value < 0x7F }
    }
}
