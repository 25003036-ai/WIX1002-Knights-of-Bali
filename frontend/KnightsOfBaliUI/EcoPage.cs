// ==================== EcoPage.cs ====================
// Eco profile: the numbers Java reported, a progress bar toward the next
// level (display only - Java owns level and badge), the leaderboard, and the
// organizer's impact report.
using System;
using System.Drawing;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class EcoPage : UserControl, IAppPage
    {
        private static readonly ApiClient Api = new ApiClient();

        private readonly Label subtitle;
        private readonly Label pointsLabel;
        private readonly Label badgeLabel;
        private readonly ProgressBar progress;
        private readonly Label levelHint;
        private readonly DataGridView grid;
        private readonly RichTextBox reportBox;
        private readonly Button reportButton;

        public EcoPage()
        {
            Dock = DockStyle.Fill;
            BackColor = Theme.Paper;

            Panel header = Ui.PageHeader("Eco profile", "Points, level and the island's leaderboard", out subtitle);

            FlowLayoutPanel column = Ui.Column();

            Panel card = Ui.Card();
            card.AutoSize = false;
            card.Width = 360;
            card.Height = 152;
            pointsLabel = new Label();
            pointsLabel.Font = Theme.Numeric(32f, FontStyle.Bold);
            pointsLabel.ForeColor = Theme.Sea;
            pointsLabel.AutoSize = true;
            pointsLabel.Location = new Point(18, 18);

            badgeLabel = new Label();
            badgeLabel.Font = Theme.Ui(10f, FontStyle.Bold);
            badgeLabel.ForeColor = Theme.Brass;
            badgeLabel.AutoSize = true;
            badgeLabel.Location = new Point(18, 78);

            progress = new ProgressBar();
            progress.Location = new Point(18, 106);
            progress.Size = new Size(320, 10);
            progress.Maximum = 100;
            progress.HandleCreated += delegate { Theme.StyleProgressBar(progress); };

            levelHint = new Label();
            levelHint.Font = Theme.Numeric(9.5f, FontStyle.Regular);
            levelHint.ForeColor = Theme.Muted;
            levelHint.AutoSize = true;
            levelHint.Location = new Point(18, 122);

            card.Controls.Add(pointsLabel);
            card.Controls.Add(badgeLabel);
            card.Controls.Add(progress);
            card.Controls.Add(levelHint);

            Label boardHeading = Ui.Heading("Leaderboard");
            grid = new DataGridView();
            grid.Width = 360;
            grid.Height = 190;
            grid.ReadOnly = true;
            grid.AllowUserToAddRows = false;
            grid.AllowUserToDeleteRows = false;
            grid.RowHeadersVisible = false;
            grid.AutoSizeColumnsMode = DataGridViewAutoSizeColumnsMode.Fill;
            grid.SelectionMode = DataGridViewSelectionMode.FullRowSelect;
            grid.MultiSelect = false;
            grid.Columns.Add("rank", "#");
            grid.Columns.Add("name", "Name");
            grid.Columns.Add("role", "Role");
            grid.Columns.Add("points", "Pts");
            grid.Columns.Add("badge", "Badge");
            grid.Columns["rank"].DefaultCellStyle.Font = Theme.Numeric(9.5f, FontStyle.Regular);
            grid.Columns["points"].DefaultCellStyle.Font = Theme.Numeric(9.5f, FontStyle.Bold);
            grid.Columns["points"].DefaultCellStyle.Alignment =
                DataGridViewContentAlignment.MiddleRight;
            grid.Columns[0].FillWeight = 30;
            grid.Columns[1].FillWeight = 90;
            grid.Columns[2].FillWeight = 80;
            grid.Columns[3].FillWeight = 40;
            grid.Columns[4].FillWeight = 90;

            Label reportHeading = Ui.Heading("Impact report");
            reportButton = Ui.Quiet("Generate report (organizers)");
            reportButton.Click += Report_Click;

            reportBox = new RichTextBox();
            reportBox.Width = 360;
            reportBox.Height = 90;
            reportBox.ReadOnly = true;
            reportBox.BorderStyle = BorderStyle.FixedSingle;
            reportBox.BackColor = Theme.Surface;
            reportBox.Font = Theme.Ui(9.5f, FontStyle.Regular);

            column.Controls.Add(card);
            column.Controls.Add(boardHeading);
            column.Controls.Add(grid);
            column.Controls.Add(reportHeading);
            column.Controls.Add(reportButton);
            column.Controls.Add(reportBox);

            Controls.Add(column);
            Controls.Add(header);
        }

        public void OnPageShown()
        {
            Session.Refresh();
            subtitle.Text = Session.Name + "  -  " + Session.Role;

            pointsLabel.Text = Session.Points + " pts";
            badgeLabel.Text = Session.Badge + "   -   Level " + Session.Level;
            progress.Value = Math.Min(100, Math.Max(0, Session.ProgressPercent));
            levelHint.Text = Session.ProgressPercent + " / 100 points to level "

                + (Session.Level + 1);
            reportButton.Enabled = Session.IsOrganizer;

            LoadLeaderboard();
        }

        private void LoadLeaderboard()
        {
            grid.Rows.Clear();
            ApiResult result = new ApiResult(Api.GetLeaderboard());
            if (result.IsError || result.IsEmpty)
            {
                return;
            }
            for (int i = 0; i < result.Lines.Length; i++)
            {
                string[] f = result.Lines[i].Split('|');
                if (f.Length < 6) { continue; }
                grid.Rows.Add(f[0], f[1], f[2], f[3], f[5]);
            }
            // Fit the table to its rows instead of leaving a tall empty box.
            grid.Height = 42 + grid.Rows.Count * 38 + 2;
        }

        private void Report_Click(object sender, EventArgs e)
        {
            ApiResult result = new ApiResult(Api.GenerateReport(Session.Token));
            if (result.IsOk)
            {
                string text = "";
                for (int i = 1; i < result.Fields.Length; i++)
                {
                    text += result.Fields[i].Replace(" Total trash", "\nTotal trash") + "\n";
                }
                reportBox.Text = text.Trim();
                return;
            }
            if (!Session.NotifyIfSessionExpired(result))
            {
                MessageBox.Show(result.ErrorMessage, "Knights of Bali",
                    MessageBoxButtons.OK, MessageBoxIcon.Warning);
            }
        }
    }
}
