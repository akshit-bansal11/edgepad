import EdgepadCore
import Foundation
import UserNotifications

/// Desktop notifications for the things that must be noticed when no window is in front: a phone asking to be trusted
/// or paired, a new version, and the phone's own notifications while "Show phone notifications" is on. A click is
/// handed back by the notification's identifier. Without the owner's permission a post is quietly dropped; the menu and
/// the alert still carry the same words.
final class Notifier: NSObject, UNUserNotificationCenterDelegate {
    private static let phonePrefix = "phone/"
    private static let replyCategory = "phone-reply"
    private static let replyAction = "reply"

    private let center = UNUserNotificationCenter.current()
    private let onClick: (String) -> Void

    /// Told the phone card's key and the owner's reply text, on the main queue. Never logged.
    var onReply: ((String, String) -> Void)?

    init(onClick: @escaping (String) -> Void) {
        self.onClick = onClick
        super.init()
        center.delegate = self
        let reply = UNTextInputNotificationAction(
            identifier: Self.replyAction, title: tr("Note_Reply", "Reply"), options: [],
            textInputButtonTitle: tr("Common_Send", "Send"), textInputPlaceholder: "")
        center.setNotificationCategories([
            UNNotificationCategory(identifier: Self.replyCategory, actions: [reply], intentIdentifiers: [])
        ])
    }

    func requestPermission() {
        center.requestAuthorization(options: [.alert]) { _, _ in }
    }

    func post(id: String, title: String, body: String) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        center.add(UNNotificationRequest(identifier: id, content: content, trigger: nil))
    }

    /// Shows what the phone sent, as it sent it; a Reply action only when the phone's notification has one.
    /// `card` is the key the host gave it, which a reply comes back by.
    func showPhone(_ notification: PhoneNotification, card: String) {
        let content = UNMutableNotificationContent()
        content.title = notification.title.isEmpty ? notification.app : notification.title
        content.subtitle = notification.title.isEmpty ? "" : notification.app
        content.body = notification.body
        if notification.canReply {
            content.categoryIdentifier = Self.replyCategory
        }
        center.add(
            UNNotificationRequest(identifier: Self.phonePrefix + card, content: content, trigger: nil))
    }

    func withdraw(id: String) {
        center.removeDeliveredNotifications(withIdentifiers: [id])
    }

    func withdrawPhone(cards: [String]) {
        center.removeDeliveredNotifications(withIdentifiers: cards.map { Self.phonePrefix + $0 })
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter, willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .list])
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let id = response.notification.request.identifier
        if id.hasPrefix(Self.phonePrefix) {
            // A phone notification is only ever answered, never opened: the app it belongs to is on the phone.
            if response.actionIdentifier == Self.replyAction, let typed = response as? UNTextInputNotificationResponse {
                let card = String(id.dropFirst(Self.phonePrefix.count))
                let text = typed.userText
                DispatchQueue.main.async { self.onReply?(card, text) }
            }
        } else {
            DispatchQueue.main.async { self.onClick(id) }
        }
        completionHandler()
    }
}
