using System.Drawing.Drawing2D;
using Edgepad.Ui;

namespace Edgepad.Macros;

/// <summary>The editor window's two painted children: the backdrop behind its controls and the empty list's message.</summary>
internal sealed partial class MacroWindow
{
    /// <summary>
    /// A child that fills the form behind its controls and paints the form's own words. The form is mirrored by
    /// Windows in Arabic, and a mirrored client area is drawn by GDI mirrored and by GDI+ not; a child is left to
    /// right whatever its form is, so everything painted here follows the one rule in <see cref="Theme.Flip(Rectangle, Rectangle)"/>.
    /// </summary>
    private sealed class Backdrop : System.Windows.Forms.Control
    {
        private readonly Action<Graphics, Rectangle> paint;
        private readonly Palette palette;

        public Backdrop(Action<Graphics, Rectangle> paint, Palette palette)
        {
            this.paint = paint;
            this.palette = palette;
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
            SetStyle(ControlStyles.Selectable, false);
            TabStop = false;
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            e.Graphics.Clear(palette.Card);
            paint(e.Graphics, ClientRectangle);
        }
    }

    /// <summary>
    /// What the dialog shows before there is a first macro: a dashed box with a word on what a macro can be, and
    /// the one thing to do next. Painted rather than built from labels, apart from its button.
    /// </summary>
    private sealed class EmptyState : System.Windows.Forms.Control
    {
        private static readonly string Headline = Strings.Macro_EmptyHeadline;
        private static readonly string Detail = Strings.Macro_EmptyDetail;

        private readonly Palette palette;

        public EmptyState(Palette palette)
        {
            this.palette = palette;
            Add = new FlatButton(Strings.Macro_Add, ButtonKind.Primary, palette, Icons.Plus);
            AccessibleName = Headline;
            AccessibleDescription = Detail;
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
            Controls.Add(Add);
        }

        public FlatButton Add { get; }

        private int S(int value) => Theme.Scale(value, DeviceDpi);

        /// <summary>The stack's parts, top to bottom, centred as one block in the box.</summary>
        private (Rectangle Tile, Rectangle Headline, Rectangle Detail, int Button) Arrange()
        {
            var headline = Theme.Font(Theme.Scale(16f, DeviceDpi), Weight.Bold);
            var detailFont = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
            var detail = TextRenderer.MeasureText(
                Detail, detailFont, new Size(S(340), 0), TextFormatFlags.WordBreak | TextFormatFlags.NoPadding | TextFormatFlags.HorizontalCenter);
            var height = S(48 + 14) + headline.Height + S(10) + detail.Height + S(16 + 36);
            var top = (Height - height) / 2;

            var tile = new Rectangle((Width - S(48)) / 2, top, S(48), S(48));
            var words = new Rectangle(0, tile.Bottom + S(14), Width, headline.Height);
            var below = new Rectangle((Width - S(340)) / 2, words.Bottom + S(10), S(340), detail.Height);
            return (tile, words, below, below.Bottom + S(16));
        }

        /// <summary>Laid out again once it has a window, which is when it learns the dpi of the monitor it is on.</summary>
        protected override void OnHandleCreated(EventArgs e)
        {
            base.OnHandleCreated(e);
            PerformLayout();
        }

        protected override void OnLayout(LayoutEventArgs levent)
        {
            base.OnLayout(levent);
            var width = Add.FitWidth(DeviceDpi);
            Add.SetBounds((Width - width) / 2, Arrange().Button, width, S(36));
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            var graphics = e.Graphics;
            graphics.Clear(palette.Card);
            graphics.SmoothingMode = SmoothingMode.AntiAlias;

            using (var dashed = new Pen(palette.Hairline) { DashStyle = DashStyle.Dash })
            using (var box = Theme.Rounded(new RectangleF(0.5f, 0.5f, Width - 1, Height - 1), Theme.Scale(10f, DeviceDpi)))
            {
                graphics.DrawPath(dashed, box);
            }

            var (tile, headline, detail, _) = Arrange();
            using (var faint = new SolidBrush(palette.Faint))
            using (var shape = Theme.Rounded(tile, Theme.Scale(10f, DeviceDpi)))
            {
                graphics.FillPath(faint, shape);
            }

            var icon = S(22);
            Icons.Draw(graphics, Icons.Macro, new RectangleF(tile.X + ((tile.Width - icon) / 2f), tile.Y + ((tile.Height - icon) / 2f), icon, icon), palette.Ink);

            var centred = TextFormatFlags.NoPadding | TextFormatFlags.NoPrefix | TextFormatFlags.HorizontalCenter | Theme.Reading;
            TextRenderer.DrawText(graphics, Headline, Theme.Font(Theme.Scale(16f, DeviceDpi), Weight.Bold), headline, palette.Ink, centred);
            TextRenderer.DrawText(
                graphics, Detail, Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular), detail, palette.Dim, centred | TextFormatFlags.WordBreak);
        }
    }
}
