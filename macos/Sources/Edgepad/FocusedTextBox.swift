import ApplicationServices
import EdgepadCore

/// Whether the element with the keyboard's focus is an editable text box, asked of the Accessibility API once. Only the
/// answer leaves here: never its text, name, window or whether it holds a password.
enum FocusedTextBox {
    private static let limit: Float = 0.5

    /// Nil when the app in front gave no answer in time.
    static func editable() -> Bool? {
        let system = AXUIElementCreateSystemWide()
        // On the system-wide element this is the limit for every element this app asks.
        AXUIElementSetMessagingTimeout(system, limit)
        var focused: CFTypeRef?
        let found = AXUIElementCopyAttributeValue(system, kAXFocusedUIElementAttribute as CFString, &focused)
        if found == .noValue { return false }
        guard found == .success, let focused, CFGetTypeID(focused) == AXUIElementGetTypeID() else { return nil }
        let element = unsafeDowncast(focused, to: AXUIElement.self)
        var role: CFTypeRef?
        guard AXUIElementCopyAttributeValue(element, kAXRoleAttribute as CFString, &role) == .success else {
            return nil
        }
        var settable = DarwinBoolean(false)
        AXUIElementIsAttributeSettable(element, kAXValueAttribute as CFString, &settable)
        return TextBoxRules.editable(role: role as? String, settable: settable.boolValue)
    }
}
