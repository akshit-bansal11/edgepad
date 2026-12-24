using Edgepad.Ui;

namespace Edgepad.Macros;

internal sealed partial class MacroWindow
{
    private void Add()
    {
        if (working.Count >= MacroStore.MaxMacros)
        {
            return;
        }

        working.Add(new Macro(string.Empty, string.Empty, null));
        Rebuild(working.Count - 1);
        name.Focus();
    }

    private void Remove()
    {
        var index = list.SelectedIndex;
        if (index < 0)
        {
            return;
        }

        working.RemoveAt(index);
        Rebuild(index);
        if (working.Count == 0)
        {
            empty.Add.Focus();
        }
    }

    /// <summary>
    /// Follows a mouse drag down or up the list, moving the dragged macro into each row the pointer reaches.
    /// The list itself moves its selection to the row under the pointer as it goes, which is the same row this
    /// moves the macro into, so the selection and the dragged macro stay together.
    /// </summary>
    private void Drag(MouseEventArgs e)
    {
        if (dragging < 0 || e.Button != MouseButtons.Left)
        {
            return;
        }

        var over = list.IndexFromPoint(e.Location);
        if (over >= 0 && over != dragging)
        {
            Reorder(dragging, over);
            dragging = over;
        }
    }

    /// <summary>
    /// Moves one macro to a new place, and the selection with it: the row is what is being moved. Named Reorder
    /// rather than Move because Control already has a Move event, and a method hiding it is an error under
    /// warnings-as-errors rather than the harmless shadowing it looks like.
    /// </summary>
    private void Reorder(int from, int to)
    {
        if (from < 0 || to < 0 || from >= working.Count || to >= working.Count || from == to)
        {
            return;
        }

        var macro = working[from];
        working.RemoveAt(from);
        working.Insert(to, macro);
        Rebuild(to);
    }

    private void Browse()
    {
        if (Pick(Strings.Macro_ChooseTarget, Strings.Macro_FilterPrograms + "|*.*") is not { } chosen)
        {
            return;
        }

        target.Text = chosen;
        if (name.Text.Length == 0)
        {
            // The file's own name is nearly always the right button label, and is far less work than typing it.
            name.Text = Path.GetFileNameWithoutExtension(chosen);
        }

        Relabel();
    }

    /// <summary>
    /// Overrides the picture the phone shows. Left alone for nearly every macro, because the program the
    /// button opens already carries its own icon; this is for the ones that do not — a folder, a URL, a
    /// script — and for the ones whose own icon is not what the owner wants to see on the grid.
    /// </summary>
    private void BrowseIcon()
    {
        var filter = $"{Strings.Macro_FilterIcons}|*.ico;*.exe;*.dll;*.png;*.bmp;*.jpg;*.jpeg;*.gif|{Strings.Macro_FilterAll}|*.*";
        if (Pick(Strings.Macro_ChoosePicture, filter) is { } chosen)
        {
            SetIcon(chosen);
        }
    }

    /// <summary>Sets or, given null, clears the selected macro's picture override.</summary>
    private void SetIcon(string? path)
    {
        var index = list.SelectedIndex;
        if (index < 0)
        {
            return;
        }

        working[index] = working[index] with { Icon = path };
        Relabel();
    }

    /// <summary>One file from the owner, or null when the dialog was cancelled.</summary>
    private string? Pick(string caption, string filter)
    {
        if (list.SelectedIndex < 0)
        {
            return null;
        }

        using var picker = new OpenFileDialog
        {
            Title = caption,
            Filter = filter,
            CheckFileExists = true,
        };

        return picker.ShowDialog(this) == DialogResult.OK ? picker.FileName : null;
    }
}
