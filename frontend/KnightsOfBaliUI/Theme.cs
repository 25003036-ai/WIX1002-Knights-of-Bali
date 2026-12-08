// ==================== Theme.cs ====================
// Written by Member 4 (C# GUI). One visual system for the whole app.
//
// The palette is taken from Balinese materials rather than generic "eco green":
//   Paper    - limestone wall (cool off-white, not cream)
//   Sea      - the strait at dusk (header, primary actions)
//   Brass    - temple gold leaf (identity: points, active tab)
//   Rust     - warning red earth, for PENDING spots
//   Jade     - rice terrace green, for CLEANED spots
//
// Type: Palatino Linotype carries identity (wordmark, profile name, points),
// Segoe UI does the work. Nothing is shouting in capitals.
//
// Style rules live here so every screen stays consistent: Apply() walks a form
// and replaces only the DEFAULT system colours, so any colour a designer picked
// on purpose (white text on the indigo rail, brass points) is left alone.
using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public static class Theme
    {
        // ---------------- palette ----------------

        public static readonly Color Paper = Color.FromArgb(246, 248, 244);
        public static readonly Color Surface = Color.FromArgb(255, 255, 255);
        public static readonly Color Ink = Color.FromArgb(22, 32, 29);
        public static readonly Color Muted = Color.FromArgb(100, 113, 107);

        public static readonly Color Sea = Color.FromArgb(14, 59, 54);
        public static readonly Color SeaHover = Color.FromArgb(23, 84, 78);
        public static readonly Color SeaMist = Color.FromArgb(191, 216, 209);

        public static readonly Color Brass = Color.FromArgb(176, 126, 58);
        public static readonly Color BrassLight = Color.FromArgb(200, 148, 74);

        public static readonly Color Rust = Color.FromArgb(166, 67, 47);
        public static readonly Color RustDeep = Color.FromArgb(138, 52, 37);
        public static readonly Color SeaDeep = Color.FromArgb(12, 44, 55);
        public static readonly Color Tide = Color.FromArgb(120, 201, 214, 210);
        public static readonly Color RustTint = Color.FromArgb(251, 234, 230);
        public static readonly Color Jade = Color.FromArgb(44, 110, 82);
        public static readonly Color JadeTint = Color.FromArgb(232, 243, 237);

        public static readonly Color Rule = Color.FromArgb(228, 232, 226);
        public static readonly Color Stone = Color.FromArgb(230, 234, 227);
        public static readonly Color Selection = Color.FromArgb(223, 236, 229);
        public static readonly Color Zebra = Color.FromArgb(250, 251, 249);
        public static readonly Color HeaderTint = Color.FromArgb(241, 245, 239);

        // One radius for cards and buttons; anything sharper reads as a table.
        public const int Radius = 12;

        // ---------------- type ----------------

        // Constantia: humanist serif with wide apertures and a bookish rhythm -
        // chosen over the default Palatino so the wordmark reads as printed
        // island signage rather than a hotel brochure.
        public static Font Display(float size, FontStyle style)
        {
            return new Font("Constantia", size, style);
        }

        // Segoe UI: the Windows system face. At 9-11 px it is far more legible
        // than a light humanist face, and it is what every modern app on this
        // machine reads as. Constantia is kept only for the wordmark.
        public static Font Ui(float size, FontStyle style)
        {
            return new Font("Segoe UI", size, style);
        }

        // Constantia, Candara and Corbel all default to old-style (text)
        // figures: a zero reads as an "o" and 3/4/5/7/9 drop below the
        // baseline. That is lovely in a sentence and wrong for points, seats
        // and counts, so numbers are set in Segoe UI, the one Windows face
        // here with lining figures.
        public static Font Numeric(float size, FontStyle style)
        {
            return new Font("Segoe UI", size, style);
        }

        // Rounds a control's corners. The FAB and the map status pill are the
        // only rounded shapes in the app; everything else stays square, so the
        // roundness itself means "this is an action or a live status".
        public static void Round(Control control, int radius)
        {
            if (control == null || control.Width <= 0 || control.Height <= 0) { return; }
            int d = radius * 2;
            if (d > control.Width || d > control.Height) { return; }
            using (GraphicsPath path = new GraphicsPath())
            {
                path.AddArc(0, 0, d, d, 180, 90);
                path.AddArc(control.Width - d - 1, 0, d, d, 270, 90);
                path.AddArc(control.Width - d - 1, control.Height - d - 1, d, d, 0, 90);
                path.AddArc(0, control.Height - d - 1, d, d, 90, 90);
                path.CloseFigure();
                control.Region = new Region(path);
            }
        }

        // Three sea lines, drawn by hand. Used once per screen family as the
        // app's quiet structural motif (the strait the island lives on).
        public static void DrawTide(Graphics graphics, int left, int top, int width, Color colour)
        {
            if (graphics == null || width < 8) { return; }
            graphics.SmoothingMode = SmoothingMode.AntiAlias;
            using (Pen pen = new Pen(colour, 1.3f))
            {
                for (int line = 0; line < 3; line++)
                {
                    int baseY = top + line * 7;
                    Point[] points = new Point[width];
                    for (int x = 0; x < width; x++)
                    {
                        double phase = (x + line * 34) / 24.0;
                        points[x] = new Point(left + x, baseY + (int)(Math.Sin(phase) * 2.4));
                    }
                    graphics.DrawLines(pen, points);
                }
            }
        }

        // ---------------- the one bold element ----------------
        // saput poleng: the black-and-white checked cloth wrapped around Bali's
        // temple guardians. Drawn as a thin band, used once per screen family.
        public static void AddPolengBand(Control host, int cell)
        {
            PaintEventHandler painter = delegate(object sender, PaintEventArgs e)
            {
                int y = host.ClientSize.Height - cell;
                for (int x = 0; x < host.ClientSize.Width; x += cell)
                {
                    bool dark = ((x / cell) % 2) == 0;
                    using (SolidBrush brush = new SolidBrush(dark
                        ? Color.FromArgb(16, 20, 22)
                        : Color.FromArgb(247, 248, 245)))
                    {
                        e.Graphics.FillRectangle(brush, x, y, cell, cell);
                    }
                }
            };
            host.Paint += painter;
        }

        // ---------------- apply ----------------

        public static void Apply(Control root)
        {
            if (root == null)
            {
                return;
            }

            ApplyTo(root);

            // The progress bar only accepts custom colours once its handle exists
            // and the window has painted, so the colours are re-applied on Shown.
            Form form = root as Form;
            if (form != null)
            {
                form.Shown += delegate
                {
                    StyleProgressDeep(form);
                    // Post again: colours sent before the first paint are dropped.
                    form.BeginInvoke((MethodInvoker)delegate { StyleProgressDeep(form); });
                };
            }
        }

        private static void StyleProgressDeep(Control root)
        {
            ProgressBar bar = root as ProgressBar;
            if (bar != null)
            {
                StyleProgress(bar);
            }
            for (int i = 0; i < root.Controls.Count; i++)
            {
                StyleProgressDeep(root.Controls[i]);
            }
        }

        private static void ApplyTo(Control control)
        {
            Form form = control as Form;
            UserControl userControl = control as UserControl;
            TabPage page = control as TabPage;
            Panel panel = control as Panel;
            GroupBox group = control as GroupBox;
            Button button = control as Button;
            DataGridView grid = control as DataGridView;
            Label label = control as Label;
            TextBox text = control as TextBox;
            RichTextBox rich = control as RichTextBox;
            ComboBox combo = control as ComboBox;
            NumericUpDown numeric = control as NumericUpDown;
            DateTimePicker picker = control as DateTimePicker;
            ProgressBar progress = control as ProgressBar;
            TabControl tabs = control as TabControl;

            if (form != null || userControl != null || page != null)
            {
                control.BackColor = Paper;
                control.ForeColor = Ink;
            }
            else if (panel != null)
            {
                if (panel.BackColor == SystemColors.Control)
                {
                    panel.BackColor = Paper;
                }
            }
            else if (group != null)
            {
                group.ForeColor = Sea;
                group.Font = Ui(9.5f, FontStyle.Bold);
                if (group.BackColor == SystemColors.Control)
                {
                    group.BackColor = Paper;
                }
            }
            else if (button != null) { StyleButton(button); }
            else if (grid != null) { StyleGrid(grid); }
            else if (label != null) { StyleLabel(label); }
            else if (text != null) { StyleTextBox(text); }
            else if (rich != null) { StyleRichText(rich); }
            else if (combo != null) { StyleCombo(combo); }
            else if (numeric != null) { StyleNumeric(numeric); }
            else if (picker != null) { picker.Font = Ui(10f, FontStyle.Regular); }
            else if (progress != null) { StyleProgress(progress); }
            else if (tabs != null) { StyleTabs(tabs); }

            for (int i = 0; i < control.Controls.Count; i++)
            {
                ApplyTo(control.Controls[i]);
            }
        }

        // Primary = the one action that matters in its panel.
        // Quiet = outline on paper.  Ghost = outline on the indigo header.
        private static void StyleButton(Button button)
        {
            string kind = button.Tag as string;

            button.FlatStyle = FlatStyle.Flat;
            button.UseVisualStyleBackColor = false;
            button.UseMnemonic = false;
            button.Cursor = Cursors.Hand;
            button.Font = Ui(10f, FontStyle.Bold);
            button.Padding = new Padding(8, 0, 8, 0);
            button.FlatAppearance.BorderSize = kind == "quiet" ? 1 : 0;

            if (kind == "ghost")
            {
                button.Height = Math.Max(button.Height, 40);
                button.BackColor = Sea;
                button.ForeColor = Surface;
                button.FlatAppearance.BorderColor = SeaMist;
                button.FlatAppearance.MouseOverBackColor = SeaHover;
                button.FlatAppearance.MouseDownBackColor = SeaHover;
            }
            else if (kind == "quiet")
            {
                button.Height = Math.Max(button.Height, 40);
                button.BackColor = Surface;
                button.ForeColor = Sea;
                button.FlatAppearance.BorderColor = Rule;
                button.FlatAppearance.MouseOverBackColor = Paper;
                button.FlatAppearance.MouseDownBackColor = Selection;
            }
            else
            {
                button.Height = Math.Max(button.Height, 46);
                button.BackColor = Sea;
                button.ForeColor = Surface;
                button.FlatAppearance.MouseOverBackColor = SeaHover;
                button.FlatAppearance.MouseDownBackColor = Sea;
            }

            // Rounded buttons on a flat colour: the shape carries the style,
            // no borders or shadows. Re-rounded on resize so a layout pass
            // never leaves a square corner behind.
            Round(button, 10);
            button.Resize -= RoundButton;
            button.Resize += RoundButton;
        }

        private static void RoundButton(object sender, EventArgs e)
        {
            Button button = sender as Button;
            if (button != null) { Round(button, 10); }
        }

        private static void StyleGrid(DataGridView grid)
        {
            grid.EnableHeadersVisualStyles = false;
            grid.BackgroundColor = Surface;
            grid.BorderStyle = BorderStyle.None;
            grid.CellBorderStyle = DataGridViewCellBorderStyle.SingleHorizontal;
            grid.GridColor = Rule;
            grid.RowHeadersVisible = false;
            grid.AllowUserToResizeRows = false;
            grid.MultiSelect = false;
            grid.ScrollBars = ScrollBars.Vertical;

            // A light tinted header instead of a heavy colour band: the rows,
            // not the chrome, should carry the content.
            grid.ColumnHeadersBorderStyle = DataGridViewHeaderBorderStyle.None;
            grid.ColumnHeadersHeightSizeMode = DataGridViewColumnHeadersHeightSizeMode.DisableResizing;
            grid.ColumnHeadersHeight = 40;
            grid.ColumnHeadersDefaultCellStyle.BackColor = HeaderTint;
            grid.ColumnHeadersDefaultCellStyle.ForeColor = Muted;
            grid.ColumnHeadersDefaultCellStyle.Font = Ui(9.5f, FontStyle.Bold);
            grid.ColumnHeadersDefaultCellStyle.Padding = new Padding(10, 6, 10, 6);
            grid.ColumnHeadersDefaultCellStyle.SelectionBackColor = HeaderTint;
            grid.ColumnHeadersDefaultCellStyle.SelectionForeColor = Muted;

            grid.DefaultCellStyle.BackColor = Surface;
            grid.DefaultCellStyle.ForeColor = Ink;
            grid.DefaultCellStyle.Font = Ui(10f, FontStyle.Regular);
            grid.DefaultCellStyle.SelectionBackColor = Selection;
            grid.DefaultCellStyle.SelectionForeColor = Ink;
            grid.DefaultCellStyle.Padding = new Padding(10, 4, 10, 4);

            grid.AlternatingRowsDefaultCellStyle.BackColor = Surface;
            grid.RowTemplate.Height = 38;
        }

        private static void StyleLabel(Label label)
        {
            // Only touch labels that are still using a system default colour,
            // so deliberate choices (white on indigo, brass points) survive.
            if (label.ForeColor == SystemColors.ControlText || label.ForeColor == Color.Black)
            {
                label.ForeColor = Ink;
            }
            else if (label.ForeColor == SystemColors.GrayText)
            {
                label.ForeColor = Muted;
            }

            if (label.BackColor == SystemColors.Control || label.BackColor == SystemColors.Window)
            {
                label.BackColor = Color.Transparent;
            }
        }

        private static void StyleTextBox(TextBox text)
        {
            text.BorderStyle = BorderStyle.FixedSingle;
            text.BackColor = Surface;
            text.ForeColor = Ink;
            text.Font = Ui(10f, FontStyle.Regular);
        }

        private static void StyleRichText(RichTextBox rich)
        {
            rich.BorderStyle = BorderStyle.None;
            rich.BackColor = Surface;
            rich.ForeColor = Ink;
            rich.Padding = new Padding(8);
        }

        private static void StyleCombo(ComboBox combo)
        {
            combo.BackColor = Surface;
            combo.ForeColor = Ink;
            combo.Font = Ui(10f, FontStyle.Regular);
        }

        private static void StyleNumeric(NumericUpDown numeric)
        {
            numeric.BackColor = Surface;
            numeric.ForeColor = Ink;
            numeric.Font = Ui(10f, FontStyle.Regular);
        }

        // ---------------- progress bar ----------------
        // A standard WinForms ProgressBar, restyled instead of replaced: with the
        // OS visual style suppressed on its handle, the classic control accepts
        // PBM_SETBARCOLOR / PBM_SETBKCOLOR, so the fill becomes brass on a stone
        // track instead of the default Windows green.
        [DllImport("uxtheme.dll", CharSet = CharSet.Unicode)]
        private static extern int SetWindowTheme(IntPtr hWnd, string subAppName, string subIdList);

        [DllImport("user32.dll", CharSet = CharSet.Auto)]
        private static extern IntPtr SendMessage(IntPtr hWnd, int msg, IntPtr wParam, IntPtr lParam);

        private const int PBM_SETBARCOLOR = 0x0409;
        private const int PBM_SETBKCOLOR = 0x2001;

        // Public wrapper so pages (not only Forms) can style their own bar.
        public static void StyleProgressBar(ProgressBar bar)
        {
            StyleProgress(bar);
        }

        private static void StyleProgress(ProgressBar bar)
        {
            if (!bar.IsHandleCreated)
            {
                // The handle appears when the control is first shown; style it then.
                bar.HandleCreated += delegate { StyleProgress(bar); };
                return;
            }

            // A single space (not an empty string) is the documented way to
            // strip the theme from one control; only then does the classic
            // progress bar accept the colour messages below.
            SetWindowTheme(bar.Handle, " ", " ");
            SendMessage(bar.Handle, PBM_SETBKCOLOR, IntPtr.Zero, ToColorRef(Stone));
            SendMessage(bar.Handle, PBM_SETBARCOLOR, IntPtr.Zero, ToColorRef(BrassLight));
            bar.Invalidate();
        }

        private static IntPtr ToColorRef(Color color)
        {
            return (IntPtr)(color.R | (color.G << 8) | (color.B << 16));
        }

        // Flat text tabs with a brass underline on the active one: the brass is
        // the only saturated accent in the content area, so it marks "you are here".
        private static void StyleTabs(TabControl tabs)
        {
            tabs.DrawMode = TabDrawMode.OwnerDrawFixed;
            tabs.SizeMode = TabSizeMode.Fixed;
            tabs.ItemSize = new Size(196, 38);
            tabs.Appearance = TabAppearance.Normal;
            tabs.Font = Ui(9.5f, FontStyle.Regular);
            tabs.BackColor = Paper;

            tabs.DrawItem -= DrawTab;
            tabs.DrawItem += DrawTab;
        }

        private static void DrawTab(object sender, DrawItemEventArgs e)
        {
            TabControl tabs = sender as TabControl;
            if (tabs == null || e.Index < 0 || e.Index >= tabs.TabPages.Count)
            {
                return;
            }

            bool selected = e.Index == tabs.SelectedIndex;
            Rectangle bounds = e.Bounds;

            using (SolidBrush back = new SolidBrush(selected ? Surface : Paper))
            {
                e.Graphics.FillRectangle(back, bounds);
            }

            Font font = Ui(9.5f, selected ? FontStyle.Bold : FontStyle.Regular);
            TextFormatFlags flags = TextFormatFlags.HorizontalCenter
                | TextFormatFlags.VerticalCenter
                | TextFormatFlags.EndEllipsis;
            try
            {
                TextRenderer.DrawText(e.Graphics, tabs.TabPages[e.Index].Text, font, bounds,
                    selected ? Sea : Muted, flags);
            }
            finally
            {
                font.Dispose();
            }

            if (selected)
            {
                using (SolidBrush accent = new SolidBrush(BrassLight))
                {
                    e.Graphics.FillRectangle(accent, bounds.Left, bounds.Bottom - 3, bounds.Width, 3);
                }
            }

            using (Pen hairline = new Pen(Rule))
            {
                e.Graphics.DrawLine(hairline, bounds.Right - 1, bounds.Top + 8, bounds.Right - 1, bounds.Bottom - 8);
            }
        }
    }
}
