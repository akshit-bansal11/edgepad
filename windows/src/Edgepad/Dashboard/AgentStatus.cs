namespace Edgepad.Dashboard;

/// <summary>Where an AI tool stands with Edgepad, as Edgepad shows it.</summary>
internal enum AgentState
{
    NotConnected,
    Connected,

    /// <summary>The agent's command-line tool is not on this computer.</summary>
    NotFound,

    /// <summary>Codex older than 0.159.</summary>
    UpdateCodex,

    /// <summary>Codex has the plugin but the owner has not trusted its hooks yet.</summary>
    AwaitingTrust,

    /// <summary>Edgepad could not run the commands; <see cref="AgentStatus.Commands"/> holds them for the owner.</summary>
    ManualSteps,

    /// <summary>The last Connect failed.</summary>
    ConnectFailed,

    /// <summary>The app's file has to be renamed first; <see cref="AgentStatus.Commands"/> says so.</summary>
    RenameApp,
}

/// <summary>One agent's row: its state, the exact commands for the Copy box (ManualSteps only), and whether open sessions must restart.</summary>
internal sealed record AgentStatus(AgentState State, string Commands = "", bool Restart = false);
