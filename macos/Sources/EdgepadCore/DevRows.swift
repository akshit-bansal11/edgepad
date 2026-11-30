import Foundation

/// What a developer row's one button does.
public enum DevAction: Equatable {
    case connect
    case disconnect
}

/// What a row's status line says. The window turns each into its own translated words.
public enum DevLine: Equatable {
    /// A Connect or Disconnect is running.
    case working
    /// An AI tool's state, from the installer or the config writer.
    case agent(PluginState)
}

/// What one row knows right now. The window fills it from the settings and the installers.
public struct DevRowInput {
    public var developerOn = false
    /// The provider's settings switch.
    public var connected = false
    public var busy = false
    public var agent = PluginState.notConnected

    public init() {}
}

/// One row as the window draws it: one status line with an optional green dot, at most one button, and whether "How to
/// connect" is offered. With developer mode off the button is disabled; the window disables the link too.
public struct DevRowView: Equatable {
    public let line: DevLine
    public let dot: Bool
    public let calm: Bool
    public let button: DevAction?
    public let buttonEnabled: Bool
    public let canHowTo: Bool
}

/// The rules of the "For developers" window that need no window: which line and button a row shows. The twin of the
/// Windows window's `View`.
public enum DevRowModel {
    public static func view(_ provider: DevProvider, _ input: DevRowInput) -> DevRowView {
        let view = make(provider, input)
        return DevRowView(
            line: view.line, dot: view.dot, calm: view.calm, button: view.button,
            buttonEnabled: view.buttonEnabled && input.developerOn, canHowTo: view.canHowTo)
    }

    private static func make(_ provider: DevProvider, _ input: DevRowInput) -> DevRowView {
        switch provider.kind {
        case .ai:
            let connected = input.connected
            return DevRowView(
                line: input.busy ? .working : .agent(input.agent),
                dot: !input.busy && input.agent == .connected,
                calm: input.busy || input.agent == .connected || input.agent == .notConnected,
                button: connected ? .disconnect : .connect, buttonEnabled: !input.busy,
                canHowTo: !connected && !input.busy)
        }
    }
}
