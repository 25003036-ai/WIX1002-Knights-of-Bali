// ==================== NavBar.cs ====================
// Bottom navigation of the phone-style shell: Map, Events, Eco, AI, Me.
// It only reports which item was chosen; the AppShell decides what to show.
//
// The active item sits in a soft tinted pill. A pill (not an underline) is the
// modern convention, and it reads at a glance on a bar with no icons.
using System;
using System.Drawing;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class NavBar : Panel
    {
        public event EventHandler<int> ItemChosen;

        private static readonly string[] Labels = { "Map", "Events", "Eco", "AI", "Me" };
        private readonly Button[] buttons;
        private int activeIndex;

        public NavBar()
        {
            Dock = DockStyle.Bottom;
            Height = 64;
            BackColor = Theme.Surface;
            Padding = new Padding(0, 8, 0, 8);

            buttons = new Button[Labels.Length];
            for (int i = 0; i < Labels.Length; i++)
            {
                Button button = new Button();
                button.Text = Labels[i];
                button.Dock = DockStyle.Left;
                button.FlatStyle = FlatStyle.Flat;
                button.FlatAppearance.BorderSize = 0;
                button.BackColor = Theme.Surface;
                button.ForeColor = Theme.Muted;
                button.Font = Theme.Ui(9.5f, FontStyle.Bold);
                button.Cursor = Cursors.Hand;
                button.UseMnemonic = false;
                button.Tag = "nav";

                int index = i;
                button.Click += delegate
                {
                    SetActive(index);
                    if (ItemChosen != null) { ItemChosen(this, index); }
                };
                button.MouseEnter += delegate
                {
                    if (index != activeIndex) { button.ForeColor = Theme.Sea; }
                };
                button.MouseLeave += delegate
                {
                    if (index != activeIndex) { button.ForeColor = Theme.Muted; }
                };

                buttons[i] = button;
                Controls.Add(button);
            }

            SetActive(0);
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            base.OnPaint(e);
            using (Pen hairline = new Pen(Theme.Rule))
            {
                e.Graphics.DrawLine(hairline, 0, 0, ClientSize.Width, 0);
            }
        }

        protected override void OnResize(EventArgs e)
        {
            base.OnResize(e);
            // WinForms raises Resize while the constructor is still setting
            // Height, before the button array exists.
            if (buttons == null) { return; }
            int width = Math.Max(56, ClientSize.Width / buttons.Length);
            for (int i = 0; i < buttons.Length; i++)
            {
                buttons[i].Width = width;
            }
            RoundActive();
        }

        public void SetActive(int index)
        {
            activeIndex = index;
            for (int i = 0; i < buttons.Length; i++)
            {
                bool active = i == index;
                buttons[i].ForeColor = active ? Theme.Sea : Theme.Muted;
                buttons[i].BackColor = active ? Theme.Selection : Theme.Surface;
                buttons[i].Region = null;
            }
            RoundActive();
            Invalidate();
        }

        private void RoundActive()
        {
            if (buttons == null || activeIndex < 0 || activeIndex >= buttons.Length)
            {
                return;
            }
            Button active = buttons[activeIndex];
            if (active.Width > 24 && active.Height > 16)
            {
                Theme.Round(active, 12);
            }
        }
    }
}
