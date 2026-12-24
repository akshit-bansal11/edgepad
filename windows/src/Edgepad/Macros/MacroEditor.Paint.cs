using System.Drawing.Drawing2D;
using System.Drawing.Text;
using Edgepad.Ui;

namespace Edgepad.Macros;

internal sealed partial class MacroWindow
{
    /// <summary>Places everything for the current dpi, from the design's 96 dpi measurements.</summary>
    private void Relayout()
    {
        var width = S(DialogWidth - (Pad * 2));
        var left = S(Pad);

        var titleFont = Theme.Font(Theme.Scale(18f, DeviceDpi), Weight.Black);
        title = new Rectangle(left, S(Pad), width, titleFont.Height);
        var body14 = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        var wrapped = TextRenderer.MeasureText(Description, body14, new Size(width, 0), TextFormatFlags.WordBreak | TextFormatFlags.NoPadding);
        description = new Rectangle(left, title.Bottom + S(6), width, wrapped.Height);

        var top = description.Bottom + S(18);
        search.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        searchFrame.Place(new Rectangle(left, top, S(ListWidth), S(Box)), DeviceDpi);
        listFrame.Place(new Rectangle(left, top + S(Box + 8), S(ListWidth), S(BodyHeight - (Box * 2) - 16)), DeviceDpi);
        add.SetBounds(left, top + S(BodyHeight - Box), S(ListWidth), S(Box));
        list.ItemHeight = Math.Min(255, S(RowHeight));

        // The right column: three labelled boxes, then the icon row.
        var x = left + S(ListWidth + ColumnGap);
        var column = S(Pad) + width - x;
        var caption = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Bold).Height;
        var step = caption + S(6 + Box + 14);
        captions.Clear();

        // The kind and the folder share the first row, with no caption: what they hold is on their faces.
        var pair = (column - S(8)) / 2;
        kind.Font = folder.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        kindFrame.Place(new Rectangle(x, top, pair, S(Box)), DeviceDpi);
        folderFrame.Place(new Rectangle(x + pair + S(8), top, column - pair - S(8), S(Box)), DeviceDpi);
        var fields = top + S(Box + 14);

        captions.Add((new Rectangle(x, fields, column, caption), Strings.Macro_Name, nameNote));
        nameFrame.Place(new Rectangle(x, fields + caption + S(6), column, S(Box)), DeviceDpi);

        var current = SelectedKind;
        string opensText = current switch
        {
            MacroKind.Shortcut => Strings.Macro_KindShortcut,
            MacroKind.Text => Strings.Macro_KindText,
            MacroKind.Command => Strings.Macro_KindCommand,
            _ => Strings.Macro_Opens,
        };
        captions.Add((new Rectangle(x, fields + step, column, caption), opensText, null));
        browse.Width = browse.FitWidth(DeviceDpi);
        var opens = fields + step + caption + S(6);
        var open = current == MacroKind.Open;
        var targetWidth = open ? column - browse.Width - S(8) : column;
        targetFrame.Place(new Rectangle(x, opens, targetWidth, S(Box)), DeviceDpi);
        recorderFrame.Place(new Rectangle(x, opens, column, S(Box)), DeviceDpi);
        browse.SetBounds(x + column - browse.Width, opens, browse.Width, S(Box));

        if (open)
        {
            captions.Add((new Rectangle(x, fields + (step * 2), column, caption), Strings.Macro_Arguments, Strings.Macro_ArgumentsOptional));
            captions.Add((new Rectangle(x, fields + (step * 3), column, caption), Strings.Macro_Icon, null));
        }

        argumentsFrame.Place(new Rectangle(x, fields + (step * 2) + caption + S(6), column, S(Box)), DeviceDpi);
        var icons = fields + (step * 3) + caption + S(6);
        preview.SetBounds(x, icons, S(Box), S(Box));
        chooseIcon.SetBounds(preview.Right + S(10), icons, chooseIcon.FitWidth(DeviceDpi), S(Box));
        ownIcon.SetBounds(chooseIcon.Right + S(4), icons, ownIcon.FitWidth(DeviceDpi), S(Box));

        empty.SetBounds(left, top, width, S(BodyHeight));

        // The footer: Folders, then Remove on the left; Cancel and Save on the right.
        var footer = top + S(BodyHeight + 18);
        manageFolders.SetBounds(left, footer, manageFolders.FitWidth(DeviceDpi), S(Box));
        remove.SetBounds(manageFolders.Right + S(8), footer, remove.FitWidth(DeviceDpi), S(Box));
        cancel.SetBounds(left + width - cancel.FitWidth(DeviceDpi), footer, cancel.FitWidth(DeviceDpi), S(Box));
        save.SetBounds(cancel.Left - S(8) - save.FitWidth(DeviceDpi), footer, save.FitWidth(DeviceDpi), S(Box));

        ClientSize = new Size(S(DialogWidth), footer + S(Box + Pad));
        backdrop.SetBounds(0, 0, ClientSize.Width, ClientSize.Height);
        Invalidate();
    }

    /// <summary>The page repaints whenever the form is invalidated, which is how the captions follow the columns.</summary>
    protected override void OnInvalidated(InvalidateEventArgs e)
    {
        base.OnInvalidated(e);
        backdrop.Invalidate();
    }

    /// <summary>Title, description and captions, drawn into <see cref="Backdrop"/>.</summary>
    private void PaintPage(Graphics graphics, Rectangle page)
    {
        const TextFormatFlags flags = TextFormatFlags.NoPadding | TextFormatFlags.NoPrefix;

        // GDI+ rather than TextRenderer for the one Black line; Theme says why. GDI+ ignores mirroring, so in
        // Arabic the box is flipped here and the line drawn right to left, from the box's right edge.
        graphics.TextRenderingHint = TextRenderingHint.ClearTypeGridFit;
        using (var ink = new SolidBrush(palette.Ink))
        using (var typographic = StringFormat.GenericTypographic)
        {
            if (Theme.IsRtl)
            {
                typographic.FormatFlags |= StringFormatFlags.DirectionRightToLeft;
            }

            graphics.DrawString(Text, Theme.Font(Theme.Scale(18f, DeviceDpi), Weight.Black), ink, Theme.Flip(title with { Height = title.Height * 2 }, page), typographic);
        }

        TextRenderer.DrawText(
            graphics, Description, Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular), Theme.Flip(description, page), palette.Dim, flags | TextFormatFlags.WordBreak | Theme.Start);

        if (working.Count == 0)
        {
            return;
        }

        var bold = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Bold);
        var regular = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);

        // How many there are against the ceiling, at the end of the title line.
        var count = Strings.Macro_Count.Fill(working.Count, MacroStore.MaxMacros);
        TextRenderer.DrawText(graphics, count, regular, Theme.Flip(title, page), palette.Dim, flags | TextFormatFlags.SingleLine | TextFormatFlags.VerticalCenter | Theme.End);
        foreach (var (slot, text, note) in captions)
        {
            var box = Theme.Flip(slot, page);
            TextRenderer.DrawText(graphics, text, bold, box, palette.Ink, flags | TextFormatFlags.SingleLine | Theme.Start);
            if (note is not null)
            {
                // The note follows its caption: to its right, or in Arabic to its left.
                var after = TextRenderer.MeasureText(graphics, text + " ", bold, Size.Empty, flags).Width;
                var beside = Theme.IsRtl ? box with { Width = box.Width - after } : box with { X = box.X + after, Width = box.Width - after };
                TextRenderer.DrawText(graphics, note, regular, beside, palette.Dim, flags | TextFormatFlags.SingleLine | Theme.Start);
            }
        }
    }

    /// <summary>One list row: grip, picture, name, and the slot number the phone shows it under.</summary>
    private void DrawRow(object? sender, DrawItemEventArgs e)
    {
        var graphics = e.Graphics;
        using (var card = new SolidBrush(palette.Card))
        {
            graphics.FillRectangle(card, e.Bounds);
        }

        if (e.Index < 0 || e.Index >= working.Count)
        {
            return;
        }

        var dpi = DeviceDpi;
        var macro = working[e.Index];
        var selected = (e.State & DrawItemState.Selected) != 0;
        var row = Rectangle.Inflate(e.Bounds, 0, -Theme.Scale(1, dpi));

        // Laid out left to right below; Theme.Flip mirrors each box across the row for Arabic.
        var span = row;
        graphics.SmoothingMode = SmoothingMode.AntiAlias;
        graphics.InterpolationMode = InterpolationMode.HighQualityBicubic;
        if (selected)
        {
            using var faint = new SolidBrush(palette.Faint);
            using var shape = Theme.Rounded(row, Theme.Scale(6f, dpi));
            graphics.FillPath(faint, shape);
        }

        var x = row.X + Theme.Scale(8, dpi);
        var grip = Theme.Scale(14, dpi);
        Icons.Draw(graphics, Icons.Grip, Theme.Flip(new RectangleF(x, row.Y + ((row.Height - grip) / 2f), grip, grip), span), palette.Dim, 3.2f);
        x += grip + Theme.Scale(10, dpi);

        var size = Theme.Scale(22, dpi);
        var picture = Theme.Flip(new Rectangle(x, row.Y + ((row.Height - size) / 2), size, size), span);
        if (pictures.GetValueOrDefault(Key(macro)) is { } image)
        {
            graphics.DrawImage(image, picture);
        }
        else
        {
            using var faint = new SolidBrush(selected ? palette.Line : palette.Faint);
            using var shape = Theme.Rounded(picture, Theme.Scale(5f, dpi));
            graphics.FillPath(faint, shape);
        }

        x += size + Theme.Scale(10, dpi);

        // The slot badge: the number the button has on the phone, counted from one as a person counts.
        const TextFormatFlags flags = TextFormatFlags.NoPadding | TextFormatFlags.NoPrefix | TextFormatFlags.SingleLine;
        var slot = (e.Index + 1).ToString(System.Globalization.CultureInfo.InvariantCulture);
        var badgeFont = Theme.Font(Theme.Scale(12f, dpi), Weight.Bold);
        var badgeWidth = Math.Max(Theme.Scale(20, dpi), TextRenderer.MeasureText(graphics, slot, badgeFont, Size.Empty, flags).Width + Theme.Scale(8, dpi));
        var ahead = new Rectangle(row.Right - Theme.Scale(8, dpi) - badgeWidth, row.Y + ((row.Height - Theme.Scale(20, dpi)) / 2), badgeWidth, Theme.Scale(20, dpi));
        var badge = Theme.Flip(ahead, span);
        using (var faint = new SolidBrush(selected ? palette.Card : palette.Faint))
        using (var shape = Theme.Rounded(badge, Theme.Scale(5f, dpi)))
        {
            graphics.FillPath(faint, shape);
        }

        TextRenderer.DrawText(graphics, slot, badgeFont, badge, palette.Dim, flags | TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter);

        var font = Theme.Font(Theme.Scale(14f, dpi), selected ? Weight.Bold : Weight.Regular);
        TextRenderer.DrawText(
            graphics,
            Label(macro),
            font,
            Theme.Flip(new Rectangle(x, row.Y, ahead.Left - Theme.Scale(8, dpi) - x, row.Height), span),
            palette.Ink,
            flags | TextFormatFlags.VerticalCenter | TextFormatFlags.EndEllipsis | Theme.Start);
    }
}
