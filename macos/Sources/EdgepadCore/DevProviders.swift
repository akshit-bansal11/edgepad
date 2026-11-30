import Foundation

/// Which developer page a provider belongs to. Only AI tools are left (git hosts were removed in 5.2.5); the kind stays
/// so the PROVIDER rows of protocol/actions.txt keep their shape.
public enum DevKind: String {
    case ai
}

/// How the laptop gets access to a provider: a hook plugin.
public enum SignIn: String {
    case hook
}

/// One AI tool. `id` is its `AgentToken` raw value and its settings key,
/// `featureToken` the `Feature` raw value named while it is connected, `logoId` the logo's resource id.
public struct DevProvider: Equatable {
    public let id: String
    public let kind: DevKind
    public let name: String
    public let featureToken: String
    public let hasLimits: Bool
    public let flow: SignIn
    public let logoId: String
}

/// The one list of developer providers, in display order. No screen hard-codes a tool list. The twin of the laptop
/// core's DevProviders; both mirror the PROVIDER rows of protocol/actions.txt.
public enum DevProviders {
    public static let all: [DevProvider] = [
        DevProvider(
            id: "claude", kind: .ai, name: "Claude Code", featureToken: Feature.claude.rawValue, hasLimits: true,
            flow: .hook, logoId: "claude"),
        DevProvider(
            id: "codex", kind: .ai, name: "Codex", featureToken: Feature.codex.rawValue, hasLimits: true,
            flow: .hook, logoId: "openai"),
        DevProvider(
            id: "gemini", kind: .ai, name: "Gemini CLI", featureToken: Feature.gemini.rawValue, hasLimits: false,
            flow: .hook, logoId: "gemini"),
        DevProvider(
            id: "opencode", kind: .ai, name: "OpenCode", featureToken: Feature.opencode.rawValue,
            hasLimits: false, flow: .hook, logoId: "opencode"),
    ]

    /// The provider with this id, or nil for one this build does not know.
    public static func find(_ id: String) -> DevProvider? {
        all.first { $0.id == id }
    }

    /// The providers of one kind, in display order.
    public static func of(_ kind: DevKind) -> [DevProvider] {
        all.filter { $0.kind == kind }
    }
}
