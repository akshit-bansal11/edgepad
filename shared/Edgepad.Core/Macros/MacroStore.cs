using System.Diagnostics;
using System.Text;
using Edgepad.Controls;
using Edgepad.Protocol;
using Edgepad.Trust;

namespace Edgepad.Macros;

/// <summary>
/// The launcher's action table, and the only thing that knows what a macro button means.
///
/// The founding rule of this project is that gestures are recognised on the phone and the laptop only
/// executes: the phone sends semantic frames, never an arbitrary key or command line, and the laptop owns
/// the action table. A launcher is where that rule is easiest to break and worst to break. So a press
/// carries an index and nothing else — <see cref="Run"/> takes an <see cref="int"/>, and there is deliberately
/// no overload taking a path, a URL or a command line. No string that arrives over the link ever reaches
/// <c>Process</c>.
///
/// A target gets into this list in two ways, and the phone supplies it in neither. The owner types or browses
/// to it in the editor dialog, on the laptop, in front of the machine it will run on. Or the phone picks a row of
/// a list this laptop generated for this session: <see cref="AppPicker.Add"/> takes a token and nothing else,
/// looks the row up in what its own <see cref="IAppCatalog"/> scanned, and hands that row to
/// <see cref="TryAdd"/>. That is the only way a macro appears without the owner typing it, and the only path from
/// any text the phone sends to this store.
///
/// What that buys, stated honestly, because an overstated invariant is worse than none. It means a macro
/// button cannot be repointed from the phone: a slot runs what this laptop put in it or nothing, a pick can only
/// append what this laptop offered, and the protocol stays semantic, exactly as the refresh-rate dial sends a
/// position in a list rather than a rate in hertz. Do not "simplify" it by letting the phone name what it wants
/// to launch.
///
/// What it does NOT buy is containment of a compromised phone. A paired phone already has the keyboard
/// screen: KEY carries a raw virtual-key code and TEXT kind 3 carries arbitrary characters, both straight
/// to SendInput with no table in between, so anything reachable from a keyboard is reachable from the phone
/// whatever this class does. A paired phone is a trusted input device — a keyboard plugged into this
/// laptop, not a sandboxed client — and the trust boundary is the Bluetooth pairing, not this list.
///
/// The same applies to <see cref="Close"/>: a slot, never a name. The phone cannot choose which window a press
/// minimizes, raises or closes; the laptop decides that from the macro in the slot.
///
/// The file is plain tab-separated text, like every other data file this project writes: one macro per line,
/// name, target, arguments. Not JSON — a format a human can fix in Notepad is worth more here than one a
/// parser likes.
///
/// The file's lines, in full (version 2, 5.4.0; a version 1 file is the same with no folder lines and no kind field):
/// <code>
/// name TAB target TAB arguments [TAB icon [TAB kind TAB folder]]     one macro
/// name TAB TAB TAB TAB folder|scene [TAB close]                      one folder (written first, in order)
/// </code>
/// kind is <c>shortcut</c>, <c>text</c> or <c>command</c>, written only with a folder or for a kind other than Open (then the icon field is
/// written, empty when there is none); folder is a folder's name or empty. A Shortcut's target is the canonical combo
/// (<see cref="ShortcutKeys"/>), a Text's target is the text itself, a Command's is its command line. A folder line has an empty target, which no macro
/// can have, and an unknown kind word drops the line rather than opening its target as a path. A macro with neither
/// kind nor folder is written exactly as version 1 wrote it, so an upgrade does not rewrite a file it has nothing to add to.
/// </summary>
internal sealed class MacroStore : IMacroRunner
{
    /// <summary>
    /// The most macros kept. Defined with the dispatcher's seam, beside <see cref="IMacroRunner.LegacySlots"/>, the
    /// old grid TEXT 5 names, which is tied to <see cref="MaxNameBytes"/>.
    /// </summary>
    public const int MaxMacros = IMacroRunner.MaxMacros;

    /// <summary>
    /// A name's budget, counted in UTF-8 bytes rather than characters. Bytes are what the frame's single
    /// length byte counts, and sixteen accented or emoji characters weigh far more than sixteen letters, so
    /// a cap in characters would let a legal-looking name overflow the list and silently lose a label. The
    /// editor's name box reads this too, so the owner meets the limit while typing rather than afterwards.
    /// </summary>
    public const int MaxNameBytes = 16;

    /// <summary>A TEXT payload's length is a single byte, so 255 UTF-8 bytes is the hard ceiling.</summary>
    public const int MaxNamesBytes = 255;

    /// <summary>The most characters a Text macro types; a longer text is cut on a whole character.</summary>
    public const int MaxTextChars = 1000;

    /// <summary>The pause between two macros of a scene, so each app is up before the next asks for the screen.</summary>
    public const int SceneGapMs = 1500;

    private const string KindShortcut = "shortcut";
    private const string KindText = "text";
    private const string KindCommand = "command";
    private const string KindOpen = "open";
    private const string FolderLine = "folder";
    private const string SceneLine = "scene";
    private const string CloseFlag = "close";

    private readonly Lock gate = new();
    private readonly List<Watcher> watchers = [];
    private readonly string path;
    private readonly IMacroLauncher launcher;
    private readonly Action<Action> schedule;
    private readonly IMacroWindows? windows;
    private readonly Func<TimeSpan, Task> delay;
    private int surveyFailed;

    // 1 while a scene launches: one scene at a time.
    private int sceneRunning;

    // Numbers each list handed to the watchers, under the lock.
    private long version;

    // Under the gate. The file is there and could not be read: it is not written over until it has been.
    private bool unread;

    /// <summary>
    /// Replaced whole, never mutated in place, so a Bluetooth thread reading it while the UI thread saves
    /// sees either the old list or the new one and never a half-written one.
    /// </summary>
    private volatile IReadOnlyList<Macro> macros = [];

    /// <summary>Replaced whole like <see cref="macros"/>, and always together with it under the lock.</summary>
    private volatile IReadOnlyList<MacroFolder> folders = [];

    /// <summary>
    /// <paramref name="schedule"/> runs a launch somewhere other than the caller. The default is the thread pool;
    /// tests pass <c>work => work()</c> so an assertion can follow <see cref="Run"/> directly. Without
    /// <paramref name="windows"/>, a press launches and nothing more. <paramref name="delay"/> paces the watch on a new
    /// window, so a test need not sleep through it.
    /// </summary>
    public MacroStore(
        string path,
        IMacroLauncher launcher,
        Action<Action>? schedule = null,
        IMacroWindows? windows = null,
        Func<TimeSpan, Task>? delay = null)
    {
        this.path = path;
        this.launcher = launcher;
        this.schedule = schedule ?? (work => ThreadPool.UnsafeQueueUserWorkItem(_ => work(), null));
        this.windows = windows;
        this.delay = delay ?? Task.Delay;
        Favicons = Favicons.Beside(path);
        Reload();
    }

    public static MacroStore ForCurrentUser(IMacroLauncher launcher, IMacroWindows? windows = null) => new(
        UserFolder.PathFor("macros.txt"),
        launcher,
        windows: windows);

    /// <summary>Where the list is kept, for an error message that has to say which file could not be written.</summary>
    public string FilePath => path;

    /// <summary>The site icons of this list's link macros, kept in an <c>icons</c> folder beside the file.</summary>
    public Favicons Favicons { get; }

    /// <summary>This laptop's window control, or null where it has none.</summary>
    public IMacroWindows? Windows => windows;

    /// <summary>The macros in order. Index is what the phone names. Never longer than MaxMacros.</summary>
    public IReadOnlyList<Macro> Macros => macros;

    /// <summary>The folders in order; a folder's number on the wire is its position plus one. Never more than MaxFolders.</summary>
    public IReadOnlyList<MacroFolder> Folders => folders;

    /// <summary>
    /// Presses Shortcut macros and types Text ones: the connected session's keyboard, set by the session once its phone is
    /// admitted. While it is null those two kinds do nothing and <see cref="Run"/> says so.
    /// </summary>
    public IMacroInput? Input { get; set; }

    /// <summary>Re-reads from disk, and tells anyone watching what came back.</summary>
    public void Reload()
    {
        lock (gate)
        {
            if (Read(out _) is var (readMacros, readFolders))
            {
                folders = readFolders;
                macros = readMacros;
                unread = false;
            }
            else
            {
                unread = true;
            }
        }

        Published();
    }

    /// <summary>
    /// Writes the list, and only then takes it as the current one. Returns why the write failed, or null on
    /// success; on failure the list in memory and the one the phone was told are left as they were, so what the
    /// owner sees in the app is what is on disk. The editor shows the reason and keeps its edits open.
    /// </summary>
    public string? Save(IReadOnlyList<Macro> macros) => Save(macros, folders);

    /// <summary>
    /// <see cref="Save(IReadOnlyList{Macro})"/> with the folders as well. A macro whose folder is not in
    /// <paramref name="folders"/> is kept with no folder.
    /// </summary>
    public string? Save(IReadOnlyList<Macro> macros, IReadOnlyList<MacroFolder> folders)
    {
        var cleanFolders = CleanFolders(folders);
        var clean = Clean(macros, cleanFolders);
        lock (gate)
        {
            if (Commit(clean, cleanFolders) is { } failure)
            {
                return failure;
            }
        }

        Published();
        return null;
    }

    /// <summary>
    /// <see cref="Save(IReadOnlyList{Macro}, IReadOnlyList{MacroFolder})"/>, but only while <see cref="Macros"/> is still
    /// <paramref name="seen"/>: false means the list moved, and nothing was written. A macro the phone adds between the
    /// caller's look and its write is therefore never lost.
    /// </summary>
    public bool TrySave(IReadOnlyList<Macro> seen, IReadOnlyList<Macro> macros, IReadOnlyList<MacroFolder> folders, out string? failure)
    {
        var cleanFolders = CleanFolders(folders);
        var clean = Clean(macros, cleanFolders);
        failure = null;
        lock (gate)
        {
            if (!ReferenceEquals(this.macros, seen))
            {
                return false;
            }

            failure = Commit(clean, cleanFolders);
        }

        if (failure is null)
        {
            Published();
        }

        return true;
    }

    /// <summary>
    /// Appends one macro from the phone's pick, as an <see cref="AppAddStatus"/> token. The list is checked and written
    /// under one lock, so an editor saving at the same moment cannot be raced past the cap. Only
    /// <see cref="AppAddStatus.Added"/> changed anything; every other answer leaves the file and the list alone.
    /// <paramref name="cap"/> is how many macros the phone that picked it can show.
    /// </summary>
    public string TryAdd(Macro macro, int cap = MaxMacros)
    {
        lock (gate)
        {
            var current = macros;
            if (current.Count >= cap)
            {
                return AppAddStatus.Full;
            }

            if (Clean([macro], folders) is not [var clean])
            {
                return AppAddStatus.Failed;
            }

            // After Clean, so the comparison is between what would be stored and what is.
            if (current.Any(existing => SameTarget(existing, clean)))
            {
                return AppAddStatus.Duplicate;
            }

            if (Commit([.. current, clean], folders) is not null)
            {
                return AppAddStatus.Failed;
            }
        }

        Published();
        return AppAddStatus.Added;
    }

    private static bool SameTarget(Macro one, Macro other) =>
        one.Kind == MacroKind.Open
        && other.Kind == MacroKind.Open
        && string.Equals(one.Target, other.Target, StringComparison.OrdinalIgnoreCase)
        && string.Equals(one.Arguments, other.Arguments, StringComparison.OrdinalIgnoreCase);

    /// <summary>Writes a clean list and takes it as the current one, or returns why not. The caller holds the gate.</summary>
    private string? Commit(List<Macro> clean, IReadOnlyList<MacroFolder> cleanFolders)
    {
        if (unread)
        {
            if (Read(out var why) is not var (fileMacros, fileFolders))
            {
                // Refused like a failed write: a change held only in memory would be gone at quit without a word.
                Log.Write($"Macros were not saved over {path}, which still cannot be read");
                return why;
            }

            // What the file holds was never on screen, so it stays, and what is new goes after it.
            cleanFolders = CleanFolders([.. fileFolders, .. cleanFolders]);
            clean = Clean([.. fileMacros, .. clean.Except(fileMacros)], cleanFolders);
        }

        try
        {
            PrivateStorage.Replace(
                path, temp => File.WriteAllLines(temp, cleanFolders.Select(FolderText).Concat(clean.Select(Line))));
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // Throwing here would come out of a button click as an unhandled exception and take the tray
            // app with it, so the reason goes back to the caller to show instead.
            Log.Write($"Macros could not be saved to {path}: {e.Message}");
            return e.Message;
        }

        // Only now: after a failed write the file's macros are still not on screen, and the next save must keep them too.
        unread = false;
        folders = cleanFolders;
        macros = clean;
        return null;
    }

    /// <summary>
    /// Reports the label list whenever it changes, starting with what it is now, until the handle is
    /// disposed. A session subscribes instead of asking once at the handshake: the owner adds a macro on
    /// the laptop and expects the button on the phone, not a reason to restart the app. Shaped like
    /// <c>MediaSessions.Watch</c> because it is the same problem.
    /// </summary>
    public IDisposable Watch(Action<string> onChange) => WatchList(list => onChange(list.Names));

    /// <summary>
    /// <see cref="Watch"/> with the whole list each time: the names, how many macros they name, and the macros and folders
    /// they were taken from, all from one moment, so the TEXT 45 and 44 a session sends with them always agree with TEXT 5.
    /// </summary>
    public IDisposable WatchList(Action<MacroList> onChange)
    {
        var watcher = new Watcher(onChange);
        MacroList list;
        long at;
        lock (gate)
        {
            watchers.Add(watcher);
            list = Snapshot();
            at = ++version;
        }

        watcher.Deliver(list, at);
        return new Subscription(() =>
        {
            lock (gate)
            {
                watchers.Remove(watcher);
            }
        });
    }

    /// <summary>
    /// Hands the new list to every watcher, outside the lock and off this thread. A watcher writes to a
    /// Bluetooth socket, and that write blocks; the caller here is the UI thread inside the editor's OK
    /// click, so a phone that has stopped reading would freeze the tray app — menu, editor and all — until
    /// the socket gave up. Releasing the lock alone would not have helped, because it was never the lock
    /// doing the blocking. Each list is numbered, so one pool item running late never lands an older list last.
    /// </summary>
    private void Published()
    {
        Watcher[] targets;
        MacroList list;
        long at;
        lock (gate)
        {
            targets = [.. watchers];
            list = Snapshot();
            at = ++version;
        }

        foreach (var target in targets)
        {
            var watcher = target;
            ThreadPool.QueueUserWorkItem(_ =>
            {
                try
                {
                    watcher.Deliver(list, at);
                }
                catch (Exception e)
                {
                    // An escape from a pool thread ends the process. A watcher failing to tell one phone
                    // about one list is not worth the tray app, the link and the user's session.
                    Log.Write($"A macro watcher failed: {e}");
                }
            });
        }
    }

    /// <summary>
    /// Presses Macros[index] and returns at once. False only when the index is out of range. The work itself runs
    /// off the caller's thread: the caller is the one that reads the phone's frames, and a shell start that takes
    /// a while would hold up every frame behind it.
    ///
    /// Where this laptop can see windows the press is a toggle: an app in front is minimized, one that is open
    /// behind others or minimized comes to the front, and anything else launches. Whatever cannot be told or could
    /// not be done also launches, because a button that did nothing is the worse failure.
    /// </summary>
    public bool Run(int index)
    {
        var current = macros;
        if ((uint)index >= (uint)current.Count)
        {
            // A phone with a longer list than this laptop has — an editor open on the laptop, say — is not an
            // error, just a button that does nothing. The receive loop counts it and carries on.
            return false;
        }

        var macro = current[index];
        if (macro.Kind is MacroKind.Shortcut or MacroKind.Text && Input is null)
        {
            // No keyboard to press it with: a session that has not been admitted yet, or none at all.
            return false;
        }

        schedule(() => Press(index, macro, scene: false));
        return true;
    }

    /// <summary>
    /// Launches every macro of scene <paramref name="folder"/> (1-based) in list order, <see cref="SceneGapMs"/> apart,
    /// off the caller's thread like <see cref="Run"/>. An app that is closed launches, one open or minimized comes to the
    /// front, and one already in front is left there: a scene never minimizes. With the scene's CloseOthers on, the open
    /// apps of every other scene are closed first. False when the folder is not there or not a scene, or another scene is
    /// still launching.
    /// </summary>
    public bool LaunchScene(int folder)
    {
        var currentFolders = folders;
        var current = macros;
        if ((uint)(folder - 1) >= (uint)currentFolders.Count || currentFolders[folder - 1] is not { Scene: true } scene)
        {
            return false;
        }

        if (Interlocked.CompareExchange(ref sceneRunning, 1, 0) != 0)
        {
            return false;
        }

        try
        {
            schedule(() => _ = RunScene(scene, current, currentFolders));
        }
        catch
        {
            Volatile.Write(ref sceneRunning, 0);
            throw;
        }

        return true;
    }

    private async Task RunScene(MacroFolder scene, IReadOnlyList<Macro> current, IReadOnlyList<MacroFolder> currentFolders)
    {
        try
        {
            Log.Write($"Scene {scene.Name}: launching");
            if (scene.CloseOthers && windows is { Available: true })
            {
                var others = currentFolders
                    .Where(other => other.Scene && !Same(other.Name, scene.Name))
                    .Select(other => other.Name)
                    .ToHashSet(StringComparer.OrdinalIgnoreCase);
                // An app this scene opens too stays open: closing it would only race the scene's own raise.
                var wanted = current
                    .Where(macro => macro.Kind == MacroKind.Open && macro.Folder is { } folder && Same(folder, scene.Name))
                    .Select(macro => macro.Target)
                    .ToHashSet(StringComparer.OrdinalIgnoreCase);
                for (var index = 0; index < current.Count; index++)
                {
                    var macro = current[index];
                    if (macro.Kind == MacroKind.Open
                        && macro.Folder is { } name
                        && others.Contains(name)
                        && !wanted.Contains(macro.Target)
                        && StateOf(macro) is OpenState.Open or OpenState.Front)
                    {
                        Act(index, macro, "close", target => target.Close(macro));
                    }
                }
            }

            var first = true;
            for (var index = 0; index < current.Count; index++)
            {
                var macro = current[index];
                if (!Same(macro.Folder, scene.Name))
                {
                    continue;
                }

                if (!first)
                {
                    await delay(TimeSpan.FromMilliseconds(SceneGapMs)).ConfigureAwait(false);
                }

                first = false;
                Press(index, macro, scene: true);
            }
        }
        catch (Exception e)
        {
            // An escape from a pool thread ends the process.
            Log.Write($"Scene {scene.Name} failed: {e.GetType().Name}");
        }
        finally
        {
            Volatile.Write(ref sceneRunning, 0);
        }
    }

    private static bool Same(string? one, string? other) => string.Equals(one, other, StringComparison.OrdinalIgnoreCase);

    /// <summary>
    /// Closes the app in Macros[index] on the same terms as <see cref="Run"/>: at once, off the caller's thread, and
    /// from the slot alone. False when the index is out of range or this laptop cannot see windows.
    /// </summary>
    public bool Close(int index)
    {
        var current = macros;
        if ((uint)index >= (uint)current.Count || windows is not { Available: true } || current[index].Kind != MacroKind.Open)
        {
            return false;
        }

        var macro = current[index];
        schedule(() => Act(index, macro, "close", target => target.Close(macro)));
        return true;
    }

    /// <summary>The running-apps reporter for one session, or null where this laptop cannot see windows.</summary>
    public MacroOpenWatcher? CreateWatcher(Action<Text> send) => windows is { Available: true } seen
        ? new MacroOpenWatcher(() => macros, seen, send, TimeSpan.FromSeconds(1))
        : null;

    private void Press(int index, Macro macro, bool scene)
    {
        if (macro.Kind == MacroKind.Command)
        {
            Command(index, macro);
            return;
        }

        if (macro.Kind != MacroKind.Open)
        {
            Keys(index, macro);
            return;
        }

        var state = StateOf(macro);
        var toggled = state switch
        {
            // A scene brings its apps forward and never sends one away.
            OpenState.Front => scene || Act(index, macro, "minimize", target => target.Minimize(macro)),
            OpenState.Open => Act(index, macro, "raise", target => target.Raise(macro)),
            _ => false,
        };
        if (toggled)
        {
            return;
        }

        var clock = Stopwatch.StartNew();
        var launched = false;
        try
        {
            launcher.Launch(macro.Target, macro.Arguments);
            launched = true;
        }
        catch (Exception e)
        {
            // A target that has been moved, deleted or renamed since it was added is the ordinary case, and
            // an escape from a pool thread ends the process.
            Log.Write($"Macro {index} could not start: {e.GetType().Name}");
        }

        var took = clock.ElapsedMilliseconds;
        if (launched && state == OpenState.Closed)
        {
            // Not waited for: this thread has nothing to do between polls, and the pool should not lose it.
            _ = MacroLaunchFollow.Run(
                () => StateOf(macro),
                () => Act(index, macro, "raise", target => target.Raise(macro)),
                delay,
                text => Log.Write($"Macro {index}: launch call {took} ms, {text}"));
            return;
        }

        Log.Write($"Macro {index} launch call returned in {took} ms");
    }

    /// <summary>
    /// A Shortcut's keys or a Text's text, through <see cref="Input"/>. The log names the macro and never its target, which
    /// for a Text macro can be a password; an exception is logged by its type alone for the same reason.
    /// </summary>
    private void Keys(int index, Macro macro)
    {
        if (Input is not { } input)
        {
            Log.Write($"Macro {index} ({macro.Name}) has no keyboard to press it with");
            return;
        }

        try
        {
            if (macro.Kind == MacroKind.Text)
            {
                input.Type(macro.Target);
            }
            else if (ShortcutKeys.TryParse(macro.Target, out var chord))
            {
                input.Chord(chord);
            }

            Log.Write($"Macro {index} ({macro.Name}) pressed");
        }
        catch (Exception e)
        {
            Log.Write($"Macro {index} ({macro.Name}) could not be pressed: {e.GetType().Name}");
        }
    }

    /// <summary>
    /// A Command's line, through the launcher. The log names the macro and never the line, which can carry a token or a
    /// password as an argument; an exception is logged by its type alone for the same reason.
    /// </summary>
    private void Command(int index, Macro macro)
    {
        try
        {
            launcher.Run(macro.Target);
            Log.Write($"Macro {index} ({macro.Name}) ran its command");
        }
        catch (Exception e)
        {
            Log.Write($"Macro {index} ({macro.Name}) could not run its command: {e.GetType().Name}");
        }
    }

    /// <summary>The app's state, or Untracked when it cannot be told: a survey that fails must not cost the launch.</summary>
    private OpenState StateOf(Macro macro)
    {
        try
        {
            return windows is { Available: true } seen ? seen.Survey([macro])[0] : OpenState.Untracked;
        }
        catch (Exception e)
        {
            if (Interlocked.Exchange(ref surveyFailed, 1) == 0)
            {
                Log.Write($"Macro windows could not be surveyed: {e.Message}");
            }

            return OpenState.Untracked;
        }
    }

    /// <summary>One window action, logged. Whether it acted; an exception counts as not, and goes no further.</summary>
    private bool Act(int index, Macro macro, string what, Func<IMacroWindows, bool> action)
    {
        try
        {
            var acted = windows is { } target && action(target);
            Log.Write($"Macro {index} ({macro.Name}) {what}: {(acted ? "done" : "did not act")}");
            return acted;
        }
        catch (Exception e)
        {
            Log.Write($"Macro {index} ({macro.Name}) could not {what}: {e.Message}");
            return false;
        }
    }

    /// <summary>The names, in order, for sending to the phone.</summary>
    public string Names() => NamesOf(macros, out _);

    /// <summary>The list as it is now, for the watchers. The caller holds the gate, so macros and folders agree.</summary>
    private MacroList Snapshot()
    {
        var current = macros;
        var names = NamesOf(current, out var count);
        return new MacroList(names, count, current, folders);
    }

    private static string NamesOf(IReadOnlyList<Macro> list, out int count)
    {
        count = 0;
        var text = new StringBuilder();
        var bytes = 0;
        foreach (var macro in list)
        {
            // Whole names only, and the count is in UTF-8 bytes rather than characters: the length byte counts
            // encoded bytes, and a frame that stopped mid-character would be a protocol error, not a short list.
            // The old grid only: a phone that pages asks for the rest by TEXT 53.
            var size = Encoding.UTF8.GetByteCount(macro.Name) + (text.Length == 0 ? 0 : 1);
            if (count == IMacroRunner.LegacySlots || bytes + size > MaxNamesBytes)
            {
                break;
            }

            if (text.Length > 0)
            {
                text.Append('/');
            }

            text.Append(macro.Name);
            bytes += size;
            count++;
        }

        return text.ToString();
    }

    /// <summary>
    /// One macro as a line of the file. The icon field is left off entirely when there is none, rather than
    /// written as a trailing tab: a list with no icons on it produces the same bytes it did before there
    /// were icons at all, so an upgrade does not rewrite a file it has nothing to add to. The kind and folder
    /// fields follow the same rule: an Open macro in no folder is written exactly as version 1 wrote it.
    /// </summary>
    private static string Line(Macro macro)
    {
        if (macro.Kind == MacroKind.Open && macro.Folder is null)
        {
            return macro.Icon is null
                ? $"{macro.Name}\t{macro.Target}\t{macro.Arguments}"
                : $"{macro.Name}\t{macro.Target}\t{macro.Arguments}\t{macro.Icon}";
        }

        var kind = macro.Kind switch
        {
            MacroKind.Shortcut => KindShortcut,
            MacroKind.Text => KindText,
            MacroKind.Command => KindCommand,
            _ => KindOpen,
        };
        return $"{macro.Name}\t{macro.Target}\t{macro.Arguments}\t{macro.Icon}\t{kind}\t{macro.Folder}";
    }

    /// <summary>One folder as a line of the file: an empty target, which no macro can have, then its mark.</summary>
    private static string FolderText(MacroFolder folder) =>
        $"{folder.Name}\t\t\t\t{(folder.Scene ? SceneLine : FolderLine)}{(folder.CloseOthers ? "\t" + CloseFlag : string.Empty)}";

    /// <summary>
    /// The index of the first macro with nothing to open, or -1 when every one has a target. <see cref="Save(IReadOnlyList{Macro})"/>
    /// drops such a row, so the editor asks with this before saving and points the owner at it, rather than
    /// letting a macro they filled in disappear on the way to the phone. Per kind: an Open needs a target, a
    /// Shortcut a combo <see cref="ShortcutKeys"/> can read, a Text some text, a Command a line.
    /// </summary>
    public static int WithoutTarget(IReadOnlyList<Macro> macros)
    {
        for (var index = 0; index < macros.Count; index++)
        {
            if (TargetOf(macros[index]) is null)
            {
                return index;
            }
        }

        return -1;
    }

    /// <summary>What <paramref name="macro"/>'s target is stored as, by its kind, or null when it has none it can run.</summary>
    private static string? TargetOf(Macro macro)
    {
        switch (macro.Kind)
        {
            case MacroKind.Shortcut:
                return ShortcutKeys.TryParse(macro.Target, out var chord) ? ShortcutKeys.Format(chord, "Win") : null;
            case MacroKind.Text:
                // Not trimmed: leading and trailing spaces are part of what is typed. Control characters still become
                // spaces, since a tab or line feed would break the line on disk.
                var text = new StringBuilder(macro.Target.Length);
                foreach (var character in macro.Target)
                {
                    text.Append(char.IsControl(character) ? ' ' : character);
                }

                var cut = text.Length > MaxTextChars
                    ? text.ToString(0, char.IsHighSurrogate(text[MaxTextChars - 1]) ? MaxTextChars - 1 : MaxTextChars)
                    : text.ToString();
                return cut.Length > 0 ? cut : null;
            default:
                var target = Plain(macro.Target);
                return target.Length > 0 ? target : null;
        }
    }

    /// <summary>
    /// What will be written and what the phone will be told, from what the editor collected. Everything that
    /// reaches the list goes through here, whether it came from the dialog or from a file edited by hand.
    /// <paramref name="cleanFolders"/> has been through <see cref="CleanFolders"/>; a macro naming any other folder has none.
    /// </summary>
    private static List<Macro> Clean(IReadOnlyList<Macro> macros, IReadOnlyList<MacroFolder> cleanFolders)
    {
        var clean = new List<Macro>(Math.Min(macros.Count, MaxMacros));
        foreach (var macro in macros)
        {
            if (TargetOf(macro) is not { } target)
            {
                // A row with nothing to launch would still take an index, and every macro after it would
                // answer to a different button than the one the owner put it on.
                continue;
            }

            var arguments = macro.Kind == MacroKind.Open ? Plain(macro.Arguments ?? string.Empty) : string.Empty;
            var icon = Plain(macro.Icon ?? string.Empty);
            var folder = macro.Folder is { } named
                ? cleanFolders.FirstOrDefault(candidate => Same(candidate.Name, FolderName(named)))?.Name
                : null;
            clean.Add(new Macro(
                Name(macro.Name),
                target,
                arguments.Length > 0 ? arguments : null,
                icon.Length > 0 ? icon : null,
                macro.Kind,
                folder));
            if (clean.Count == MaxMacros)
            {
                break;
            }
        }

        return clean;
    }

    /// <summary>
    /// The folders as they will be kept: names held to the same rules as a macro's, an empty name dropped, a name already
    /// taken (ignoring case) dropped, at most <see cref="IMacroRunner.MaxFolders"/>. CloseOthers only on a scene.
    /// </summary>
    private static List<MacroFolder> CleanFolders(IReadOnlyList<MacroFolder> folders)
    {
        var clean = new List<MacroFolder>(Math.Min(folders.Count, IMacroRunner.MaxFolders));
        foreach (var folder in folders)
        {
            var name = FolderName(folder.Name);
            if (name.Length == 0 || clean.Any(kept => Same(kept.Name, name)))
            {
                continue;
            }

            clean.Add(new MacroFolder(name, folder.Scene, folder.Scene && folder.CloseOthers));
            if (clean.Count == IMacroRunner.MaxFolders)
            {
                break;
            }
        }

        return clean;
    }

    /// <summary>A folder's name by <see cref="Name"/>'s rules, but empty rather than a made-up one when there is none.</summary>
    private static string FolderName(string name) =>
        FrameCodec.Truncate(Plain(name.Replace('/', '-')), MaxNameBytes).TrimEnd();

    /// <summary>
    /// A name the joined list can survive. '/' separates the names in the TEXT frame and a tab separates the
    /// fields on disk, so neither can appear inside one; the phone would read one name as two.
    /// </summary>
    private static string Name(string name)
    {
        // Cut on a whole character: a surrogate pair split down the middle is not a short name but an invalid one.
        var plain = Plain(name.Replace('/', '-'));
        plain = FrameCodec.Truncate(plain, MaxNameBytes).TrimEnd();

        // The editor asks for a name, but a file edited by hand may not carry one, and a button with no label
        // is worse than a dull one.
        return plain.Length > 0 ? plain : "Macro";
    }

    /// <summary>
    /// Whatever would corrupt a tab-separated line — tabs, newlines and the rest of the control characters —
    /// becomes a space. A space rather than nothing, because dropping the tab out of "foo\tbar" would run the
    /// two sides together into a word that was never in either of them; trailing ones come off in the trim.
    /// </summary>
    public static string Plain(string value)
    {
        var plain = new StringBuilder(value.Length);
        foreach (var character in value)
        {
            plain.Append(char.IsControl(character) ? ' ' : character);
        }

        return plain.ToString().Trim();
    }

    private (List<Macro> Macros, List<MacroFolder> Folders)? Read(out string failure)
    {
        failure = "";
        string[] lines;
        try
        {
            if (!File.Exists(path))
            {
                return ([], []);
            }

            lines = File.ReadAllLines(path);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"Macros could not be read from {path}: {e.Message}");
            failure = e.Message;
            return null;
        }

        var read = new List<Macro>();
        var readFolders = new List<MacroFolder>();
        foreach (var line in lines)
        {
            var fields = line.Split('\t');
            if (fields.Length < 2)
            {
                continue;
            }

            var mark = fields.Length > 4 ? fields[4] : null;
            if (mark is FolderLine or SceneLine)
            {
                readFolders.Add(new MacroFolder(
                    fields[0], mark == SceneLine, fields.Length > 5 && fields[5] == CloseFlag));
                continue;
            }

            MacroKind kind;
            switch (mark)
            {
                case null or KindOpen:
                    kind = MacroKind.Open;
                    break;
                case KindShortcut:
                    kind = MacroKind.Shortcut;
                    break;
                case KindText:
                    kind = MacroKind.Text;
                    break;
                case KindCommand:
                    kind = MacroKind.Command;
                    break;
                default:
                    // A kind from a newer version: opening its target as a path would be the wrong thing done.
                    continue;
            }

            read.Add(new Macro(
                fields[0],
                fields[1],
                fields.Length > 2 ? fields[2] : null,
                fields.Length > 3 ? fields[3] : null,
                kind,
                fields.Length > 5 && fields[5].Length > 0 ? fields[5] : null));
        }

        // Through Clean rather than straight out, so a hand-edited file is held to the same rules as the
        // editor's output — including the cap, so a file with a thousand lines cannot become a thousand macros.
        var cleanFolders = CleanFolders(readFolders);
        return (Clean(read, cleanFolders), cleanFolders);
    }

    /// <summary>One subscriber. Its deliveries run one at a time, and one older than the last delivered is dropped.</summary>
    private sealed class Watcher(Action<MacroList> onChange)
    {
        private readonly Lock gate = new();
        private long delivered = -1;

        public void Deliver(MacroList list, long at)
        {
            lock (gate)
            {
                if (at <= delivered)
                {
                    return;
                }

                delivered = at;
                onChange(list);
            }
        }
    }
}

/// <summary>
/// One moment of the list, for a session to send: the TEXT 5 <paramref name="Names"/>, how many macros they name
/// (<paramref name="Count"/>, which TEXT 44 covers), and the macros and folders they came from.
/// </summary>
internal sealed record MacroList(string Names, int Count, IReadOnlyList<Macro> Macros, IReadOnlyList<MacroFolder> Folders);

/// <summary>
/// One launcher button. Target is anything the shell can open — an executable, a document, a folder, a URL —
/// and Arguments is null when there are none, so a macro with none is not a macro with an empty command line.
/// Icon overrides the picture the phone shows; null means take it from the target, which is what nearly every
/// macro wants and why it defaults rather than having to be passed. Kind says what Target is (see
/// <see cref="MacroKind"/>); Folder is the name of the folder it sits in, or null for none.
/// </summary>
internal sealed record Macro(
    string Name, string Target, string? Arguments, string? Icon = null, MacroKind Kind = MacroKind.Open, string? Folder = null);
