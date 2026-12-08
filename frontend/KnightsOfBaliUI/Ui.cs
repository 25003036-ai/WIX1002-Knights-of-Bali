// ==================== Ui.cs ====================
// Factories for the phone-style pages. Visual only - no data or rules.
//
// Structure carries meaning here:
//   * a page header is a sea band with a brass hairline, one per screen;
//   * content sits in "field blocks" - white paper with a 3 px status rule on
//     the left (brass = neutral, rust = needs action, jade = done) and a
//     hairline underneath. No floating shadow cards, no identical rounding;
//   * the only rounded things in the app are the map FAB and the status pill.
using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public static class Ui
    {
        public static Label Title(string text)
        {
            Label label = new Label();
            label.Text = text;
            label.Font = Theme.Ui(21f, FontStyle.Bold);
            label.ForeColor = Theme.Sea;
            label.AutoSize = true;
            label.Margin = new Padding(0, 0, 0, 6);
            return label;
        }

        // Sentence case, quiet: a field name, not a shouted eyebrow.
        public static Label Heading(string text)
        {
            Label label = new Label();
            label.Text = text;
            label.Font = Theme.Ui(10f, FontStyle.Bold);
            label.ForeColor = Theme.Muted;
            label.AutoSize = true;
            label.Margin = new Padding(0, 18, 0, 8);
            return label;
        }

        public static Label Body(string text)
        {
            Label label = new Label();
            label.Text = text;
            label.Font = Theme.Ui(10.5f, FontStyle.Regular);
            label.ForeColor = Theme.Ink;
            label.AutoSize = true;
            label.MaximumSize = new Size(330, 0);
            label.Margin = new Padding(0, 0, 0, 10);
            return label;
        }

        public static Label Muted(string text)
        {
            Label label = Body(text);
            label.ForeColor = Theme.Muted;
            label.Font = Theme.Ui(10f, FontStyle.Regular);
            return label;
        }

        public static TextBox Input(string placeholder)
        {
            TextBox box = new TextBox();
            box.PlaceholderText = placeholder;
            box.Font = Theme.Ui(10.5f, FontStyle.Regular);
            box.BorderStyle = BorderStyle.FixedSingle;
            box.Width = 340;
            box.Margin = new Padding(0, 0, 0, 12);
            return box;
        }

        public static Button Primary(string text)
        {
            Button button = new Button();
            button.Text = text;
            button.Width = 340;
            button.Height = 46;
            button.Margin = new Padding(0, 4, 0, 6);
            return button;
        }

        public static Button Quiet(string text)
        {
            Button button = Primary(text);
            button.Tag = "quiet";
            return button;
        }

        public static LinkLabel Link(string text)
        {
            LinkLabel link = new LinkLabel();
            link.Text = text;
            link.Font = Theme.Ui(10f, FontStyle.Regular);
            link.LinkColor = Theme.Sea;
            link.ActiveLinkColor = Theme.Brass;
            link.VisitedLinkColor = Theme.Sea;
            link.AutoSize = true;
            link.Margin = new Padding(0, 6, 0, 0);
            return link;
        }

        // A white rounded card with a 4 px status accent along the top edge:
        // brass = neutral, rust = needs action, jade = done. The accent is the
        // only colour on the card, so it can carry meaning without decoration.
        public static Panel FieldBlock(Color accent)
        {
            Panel panel = new Panel();
            panel.BackColor = Theme.Surface;
            panel.Padding = new Padding(20, 20, 18, 16);
            panel.Margin = new Padding(0, 0, 0, 12);
            panel.AutoSize = true;
            panel.AutoSizeMode = AutoSizeMode.GrowAndShrink;
            panel.Paint += delegate(object sender, PaintEventArgs e)
            {
                Panel self = (Panel)sender;
                e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
                Rectangle bounds = new Rectangle(0, 0,
                    self.ClientSize.Width - 1, self.ClientSize.Height - 1);
                using (GraphicsPath path = RoundedPath(bounds, Theme.Radius))
                using (SolidBrush fill = new SolidBrush(Theme.Surface))
                using (Pen edge = new Pen(Theme.Rule))
                {
                    e.Graphics.FillPath(fill, path);
                    e.Graphics.DrawPath(edge, path);
                }
            };

            // The accent is a child strip pinned to the front, not painted by
            // the card: a transparent child repaints the card's background
            // and used to erase the bar except for its right-hand end.
            // The accent parameter is kept for callers that encode status, but
            // the card itself carries no coloured rule: a stray stub read as
            // an artefact, and a full edge was repainted over by children.
            panel.Tag = accent;
            // Repaint on resize: the accent bar is painted from ClientSize, so
            // a card that grows after its first paint kept a truncated bar.
            panel.Resize += delegate { Theme.Round(panel, Theme.Radius); };
            Theme.Round(panel, Theme.Radius);
            return panel;
        }

        private static GraphicsPath RoundedPath(Rectangle bounds, int radius)
        {
            GraphicsPath path = new GraphicsPath();
            int d = radius * 2;
            path.AddArc(bounds.Left, bounds.Top, d, d, 180, 90);
            path.AddArc(bounds.Right - d, bounds.Top, d, d, 270, 90);
            path.AddArc(bounds.Right - d, bounds.Bottom - d, d, d, 0, 90);
            path.AddArc(bounds.Left, bounds.Bottom - d, d, d, 90, 90);
            path.CloseFigure();
            return path;
        }

        public static Panel Card()
        {
            return FieldBlock(Theme.Brass);
        }

        // Page header: sea band, wordmark-scale title, one brass hairline.
        public static Panel PageHeader(string title, string subtitle, out Label subtitleLabel)
        {
            Panel header = new Panel();
            header.Dock = DockStyle.Top;
            header.Height = 96;
            header.BackColor = Theme.Sea;
            header.Padding = new Padding(20, 14, 20, 12);
            header.Paint += delegate(object sender, PaintEventArgs e)
            {
                using (SolidBrush brass = new SolidBrush(Theme.BrassLight))
                {
                    e.Graphics.FillRectangle(brass, 0, header.ClientSize.Height - 2,
                        header.ClientSize.Width, 2);
                }
            };

            Label heading = new Label();
            heading.Text = title;
            heading.Font = Theme.Ui(21f, FontStyle.Bold);
            heading.ForeColor = Theme.Surface;
            heading.AutoSize = true;
            heading.Location = new Point(20, 12);

            Label sub = new Label();
            sub.Text = subtitle;
            sub.Font = Theme.Ui(10f, FontStyle.Regular);
            sub.ForeColor = Theme.SeaMist;
            sub.AutoSize = true;
            sub.Location = new Point(22, 56);

            header.Controls.Add(heading);
            header.Controls.Add(sub);
            subtitleLabel = sub;
            return header;
        }

        // A vertical scrolling column; pages are taller than a phone window.
        public static FlowLayoutPanel Column()
        {
            FlowLayoutPanel column = new FlowLayoutPanel();
            column.Dock = DockStyle.Fill;
            column.FlowDirection = FlowDirection.TopDown;
            column.WrapContents = false;
            column.AutoScroll = true;
            column.Padding = new Padding(20, 18, 20, 28);
            column.BackColor = Theme.Paper;
            return column;
        }

        // The single bold element on the map: a round camera key.
        // A plain Control (not a Button) so Theme.Apply leaves it alone and
        // the circle is the only thing painted - no button chrome, no square
        // background behind the round edge.
        public class CameraFab : Control
        {
            private bool hover;

            public CameraFab()
            {
                SetStyle(ControlStyles.AllPaintingInWmPaint
                       | ControlStyles.OptimizedDoubleBuffer
                       | ControlStyles.UserPaint
                       | ControlStyles.SupportsTransparentBackColor, true);
                BackColor = Color.Transparent;
                Cursor = Cursors.Hand;
                Size = new Size(68, 68);
                TabStop = true;
                AccessibleName = "Report a dirty spot with the camera";

                MouseEnter += delegate { hover = true; Invalidate(); };
                MouseLeave += delegate { hover = false; Invalidate(); };
            }

            // The parent map shows through the corners; nothing to fill.
            protected override void OnPaintBackground(PaintEventArgs e)
            {
            }

            protected override void OnKeyDown(KeyEventArgs e)
            {
                if (e.KeyCode == Keys.Space || e.KeyCode == Keys.Enter)
                {
                    OnClick(EventArgs.Empty);
                    e.Handled = true;
                    return;
                }
                base.OnKeyDown(e);
            }

            protected override void OnResize(EventArgs e)
            {
                base.OnResize(e);
                // radius = half the width would need a diameter equal to the
                // control's width; one pixel less keeps the arc drawable.
                Theme.Round(this, Math.Max(4, Width / 2 - 1));
            }

            protected override void OnPaint(PaintEventArgs e)
            {
                Graphics g = e.Graphics;
                g.SmoothingMode = SmoothingMode.AntiAlias;

                using (SolidBrush body = new SolidBrush(hover ? Theme.RustDeep : Theme.Rust))
                {
                    g.FillEllipse(body, 0, 0, Width - 1, Height - 1);
                }
                if (Focused)
                {
                    using (Pen focus = new Pen(Theme.BrassLight, 2f))
                    {
                        g.DrawEllipse(focus, 3, 3, Width - 7, Height - 7);
                    }
                }
                if (!Enabled)
                {
                    using (SolidBrush dim = new SolidBrush(Color.FromArgb(120, Theme.Paper)))
                    {
                        g.FillEllipse(dim, 0, 0, Width - 1, Height - 1);
                    }
                }

                // Camera glyph: body, lens, viewfinder bump, flash dot.
                using (Pen pen = new Pen(Theme.Surface, 2.1f))
                {
                    int w = Width;
                    int h = Height;
                    g.DrawRectangle(pen, w * 0.28f / 1f, h * 0.36f,
                        w * 0.44f, h * 0.28f);
                    g.DrawEllipse(pen, w * 0.42f, h * 0.42f, w * 0.16f, h * 0.16f);
                    g.DrawLine(pen, w * 0.38f, h * 0.36f, w * 0.42f, h * 0.30f);
                    g.DrawLine(pen, w * 0.42f, h * 0.30f, w * 0.52f, h * 0.30f);
                    g.DrawLine(pen, w * 0.52f, h * 0.30f, w * 0.56f, h * 0.36f);
                    using (SolidBrush dot = new SolidBrush(Theme.Surface))
                    {
                        g.FillEllipse(dot, w * 0.62f, h * 0.40f, 3f, 3f);
                    }
                }
            }
        }
    }
}
