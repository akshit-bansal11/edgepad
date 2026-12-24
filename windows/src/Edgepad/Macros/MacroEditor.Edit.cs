using Edgepad.Ui;

namespace Edgepad.Macros;

internal sealed partial class MacroWindow
{
    /// <summary>Rebuilds the list and selects <paramref name="select"/>, clamped to what is left of it.</summary>
    private void Rebuild(int select)
    {
        filling = true;

        // Refilling would jump to the top: a drag or a move keeps the rows where they are.
        var top = list.TopIndex;
        list.BeginUpdate();
        list.Items.Clear();
        foreach (var macro in working)
        {
            // The text is what a screen reader reads out for the row; the painting does not use it.
            list.Items.Add(Label(macro));
        }

        if (list.Items.Count > 0)
        {
            list.TopIndex = Math.Clamp(top, 0, list.Items.Count - 1);
        }

        list.EndUpdate();
        filling = false;

        // Assigning the selection outside the guard so the fields follow it; -1 is a valid answer and clears them.
        list.SelectedIndex = working.Count == 0 ? -1 : Math.Clamp(select, 0, working.Count - 1);
        Fill();
    }

    /// <summary>
    /// The search box selects the first macro whose name holds what is typed, ignoring case, so the list keeps its
    /// order and every row its slot number while the owner jumps through a long list.
    /// </summary>
    private void Find()
    {
        var found = search.Text.Length == 0 ? -1 : working.FindIndex(macro => Label(macro).Contains(search.Text, StringComparison.CurrentCultureIgnoreCase));
        if (found >= 0)
        {
            list.SelectedIndex = found;
        }
    }

    /// <summary>Writes the selected macro into the fields, and settles what shows and what can be clicked.</summary>
    private void Fill()
    {
        if (filling)
        {
            return;
        }

        var index = list.SelectedIndex;
        var macro = index >= 0 ? working[index] : null;

        filling = true;
        name.Text = macro?.Name ?? string.Empty;
        kind.SelectedIndex = macro is null ? 0 : (int)macro.Kind;
        target.Text = macro is null || macro.Kind == MacroKind.Shortcut ? string.Empty : macro.Target;
        recorder.Chord = macro is { Kind: MacroKind.Shortcut } picked && ShortcutKeys.TryParse(picked.Target, out var chord) ? chord : [];
        arguments.Text = macro?.Arguments ?? string.Empty;
        folder.Items.Clear();
        folder.Items.Add(Strings.Macro_NoFolder);
        folder.Items.AddRange(folders.Select(item => item.Name));
        folder.SelectedIndex = macro?.Folder is { } inside ? Math.Max(0, folders.FindIndex(item => item.Name == inside) + 1) : 0;
        filling = false;

        var none = working.Count == 0;
        foreach (var control in full)
        {
            control.Visible = !none;
        }

        empty.Visible = none;
        ApplyKind();
        add.Enabled = working.Count < MacroStore.MaxMacros;

        // A button gone grey says why, in its own words, since a disabled control shows no tooltip.
        add.Text = add.Enabled ? Strings.Macro_AddButton : Strings.Macro_Full.Fill(MacroStore.MaxMacros);
        ownIcon.Enabled = macro?.Icon is not null;
        preview.Picture = macro is null ? null : pictures.GetValueOrDefault(Key(macro));

        // The captions are painted by the form and come and go with the columns.
        Invalidate();
    }

    private void Edited()
    {
        var index = list.SelectedIndex;
        if (filling || index < 0)
        {
            return;
        }

        var current = SelectedKind;
        working[index] = working[index] with
        {
            Name = name.Text,
            Target = current == MacroKind.Shortcut ? recorder.Text : target.Text,
            Arguments = current == MacroKind.Open && arguments.Text.Length > 0 ? arguments.Text : null,
            Kind = current,
            Folder = folder.SelectedIndex > 0 && folder.SelectedIndex <= folders.Count ? folders[folder.SelectedIndex - 1].Name : null,
        };

        // Owner-drawn, so the row's name follows the typing at the cost of one repaint.
        list.Invalidate();
    }

    /// <summary>
    /// The kind was changed: what the old kind held means nothing to the new one, so the fields start empty. Then the fields
    /// that belong to the new kind are shown.
    /// </summary>
    private void KindChanged()
    {
        if (filling || list.SelectedIndex < 0)
        {
            return;
        }

        filling = true;
        target.Text = string.Empty;
        recorder.Chord = [];
        arguments.Text = string.Empty;
        filling = false;
        Edited();
        ApplyKind();
        Relabel();
    }

    /// <summary>Shows the fields of the selected macro's kind, and lays the form out again when the kind is not the one it was laid out for.</summary>
    private void ApplyKind()
    {
        var current = SelectedKind;
        var shown = working.Count > 0;
        var open = shown && current == MacroKind.Open;
        targetFrame.Visible = shown && current != MacroKind.Shortcut;
        recorderFrame.Visible = shown && current == MacroKind.Shortcut;
        browse.Visible = open;
        argumentsFrame.Visible = open;
        chooseIcon.Visible = open;
        ownIcon.Visible = open;
        preview.Visible = open;
        target.AccessibleName = current switch
        {
            MacroKind.Text => Strings.Macro_KindText,
            MacroKind.Command => Strings.Macro_KindCommand,
            _ => Strings.Macro_Opens,
        };
        target.PlaceholderText = current switch
        {
            MacroKind.Text => Strings.Macro_TextHint,
            MacroKind.Command => "pwsh",
            _ => string.Empty,
        };
        // The store cuts a longer text, so the box says so by taking no more.
        target.MaxLength = current == MacroKind.Text ? MacroStore.MaxTextChars : short.MaxValue;
        if (laidKind != current)
        {
            laidKind = current;
            Relayout();
        }
    }

    /// <summary>The Folders window; what it changes reaches the macros here, so a renamed folder keeps its macros and a deleted one frees them.</summary>
    private void ManageFolders()
    {
        using var window = new FoldersWindow(folders);
        if (window.ShowDialog(this) != DialogResult.OK)
        {
            return;
        }

        folders.Clear();
        folders.AddRange(window.Result);
        for (var i = 0; i < working.Count; i++)
        {
            if (working[i].Folder is { } inside && window.Renames.TryGetValue(inside, out var now))
            {
                working[i] = working[i] with { Folder = now };
            }
        }

        Rebuild(list.SelectedIndex);
    }

    /// <summary>Settles the selected row once its typing stops: its text for a screen reader, and its picture.</summary>
    private void Relabel()
    {
        var index = list.SelectedIndex;
        if (index < 0)
        {
            return;
        }

        var macro = working[index];
        ReadPicture(macro);
        filling = true;
        list.Items[index] = Label(macro);
        list.SelectedIndex = index;
        filling = false;
        preview.Picture = pictures.GetValueOrDefault(Key(macro));
        ownIcon.Enabled = macro.Icon is not null;
        list.Invalidate();
    }

    /// <summary>
    /// Saves, unless a macro has nothing to open. The store would drop that row without a word, and every
    /// macro after it would move up a slot on the phone; so the dialog stays open on it and says why.
    /// </summary>
    private bool Save()
    {
        // A macro the phone added while this window was open is not in the working copy, and saving the copy would
        // drop it without a word. It is kept, after the owner's own.
        var arrived = store.Macros.Where(macro => !opened.Contains(macro) && !working.Contains(macro)).ToList();
        if (working.Count + arrived.Count > MacroStore.MaxMacros)
        {
            DialogResult = DialogResult.None;
            Ask.Message(
                this,
                Strings.Macro_NoRoom,
                Strings.Macro_Title,
                MessageBoxIcon.Warning);
            return false;
        }

        var missing = MacroStore.WithoutTarget(working);
        if (missing < 0)
        {
            if (store.Save([.. working, .. arrived], folders) is not { } failure)
            {
                return true;
            }

            // The edits stay in the dialog, so the owner can fix the cause and press OK again, or cancel.
            DialogResult = DialogResult.None;
            Ask.Message(
                this,
                Strings.Macro_SaveFailed.Fill(store.FilePath, failure),
                Strings.Macro_Title,
                MessageBoxIcon.Warning);
            return false;
        }

        // Save is the dialog's OK button, which has already set the result that closes it.
        DialogResult = DialogResult.None;
        list.SelectedIndex = missing;
        var gap = working[missing].Kind switch
        {
            MacroKind.Shortcut => Strings.Macro_NoKeys,
            MacroKind.Text => Strings.Macro_NoText,
            MacroKind.Command => Strings.Macro_NoCommand,
            _ => Strings.Macro_NothingToOpen,
        };
        Ask.Message(
            this,
            gap.Fill(Label(working[missing])),
            Strings.Macro_Title,
            MessageBoxIcon.Warning);
        if (working[missing].Kind == MacroKind.Shortcut)
        {
            recorder.Focus();
        }
        else
        {
            target.Focus();
        }

        return false;
    }

    /// <summary>
    /// Closing any other way than Save (Cancel, Esc, the close box) would throw the edits away, so a window with changes
    /// asks first: Save, Don't save, or Cancel to go back.
    /// </summary>
    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        base.OnFormClosing(e);
        if (e.Cancel || DialogResult == DialogResult.OK || (working.SequenceEqual(opened) && folders.SequenceEqual(openedFolders)))
        {
            return;
        }

        var saveIt = new TaskDialogButton(Strings.Dialog_Save);
        var discard = new TaskDialogButton(Strings.Macro_DontSave);
        var back = new TaskDialogButton(Strings.Common_Cancel);
        var page = new TaskDialogPage
        {
            Caption = Strings.Macro_Title,
            Heading = Strings.Macro_SaveHeading,
            Text = Strings.Macro_SaveText,
            Icon = TaskDialogIcon.Warning,
            RightToLeftLayout = Theme.IsRtl,
            AllowCancel = true,
            Buttons = { saveIt, discard, back },
            DefaultButton = saveIt,
        };

        TaskDialogButton answer;
        try
        {
            answer = TaskDialog.ShowDialog(this, page);
        }
        catch (Exception ex) when (ex is InvalidOperationException or System.ComponentModel.Win32Exception)
        {
            // Not asking would lose the edits; staying open keeps them.
            Log.Write($"Could not ask about unsaved macros: {ex.Message}");
            e.Cancel = true;
            return;
        }

        if (answer == discard)
        {
            return;
        }

        if (answer == saveIt && Save())
        {
            DialogResult = DialogResult.OK;
            return;
        }

        e.Cancel = true;
        DialogResult = DialogResult.None;
    }

    /// <summary>
    /// Starts reading the picture for <paramref name="macro"/> unless it is read or being read. The read can stall on a
    /// shell or network path, so it runs on a worker; the row shows its placeholder tile until the picture lands.
    /// </summary>
    private void ReadPicture(Macro macro)
    {
        // A shortcut or a text has no program to take a picture from; the phone draws its own glyph.
        var key = Key(macro);
        if (macro.Kind == MacroKind.Open && !pictures.ContainsKey(key) && reading.Add(key))
        {
            _ = LoadPicture(macro, key);
        }
    }

    private async Task LoadPicture(Macro macro, string key)
    {
        var png = await Task.Run(() => MacroIcons.Png(macro));

        // A link has no program to take a picture from: its site's icon, the same one the phone is sent.
        if (png is null && !IsDisposed && await store.Favicons.EnsureAsync(macro, closing.Token) is { } site)
        {
            png = await Task.Run(() => MacroIcons.PngForPath(site, MacroIconChunks.DefaultSize));
        }

        // Closed while it was reading: nothing is left to show it, and the images are already disposed.
        if (IsDisposed)
        {
            return;
        }

        Image? image = null;
        if (png is not null)
        {
            // Copied out of the stream: a GDI+ image made from a stream reads it lazily and needs it kept open.
            using var stream = new MemoryStream(png);
            using var decoded = Image.FromStream(stream);
            image = new Bitmap(decoded);
        }

        reading.Remove(key);
        pictures[key] = image;
        list.Invalidate();
        if (list.SelectedIndex >= 0 && Key(working[list.SelectedIndex]) == key)
        {
            preview.Picture = image;
        }
    }
}
