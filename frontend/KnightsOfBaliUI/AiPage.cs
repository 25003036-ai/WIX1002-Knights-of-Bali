// ==================== AiPage.cs ====================
// AI Waste Sorter. The answer (or the offline FALLBACK line) always comes from
// Java; this page only sends the item and shows the reply. The call runs off
// the UI thread so a slow AI request cannot freeze the window.
using System;
using System.Drawing;
using System.Threading.Tasks;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class AiPage : UserControl, IAppPage
    {
        private static readonly ApiClient Api = new ApiClient();

        private readonly TextBox itemBox;
        private readonly Button askButton;
        private readonly RichTextBox answerBox;
        private readonly Label subtitle;

        public AiPage()
        {
            Dock = DockStyle.Fill;
            BackColor = Theme.Paper;

            Panel header = Ui.PageHeader("AI sorter", "Ask how to sort any waste item", out subtitle);

            FlowLayoutPanel column = Ui.Column();

            Label heading = Ui.Heading("Waste item");
            itemBox = Ui.Input("e.g. oily banana leaf");
            itemBox.MaxLength = 120;

            askButton = Ui.Primary("Ask the sorter");
            askButton.Click += Ask_Click;

            Label answerHeading = Ui.Heading("Answer");
            answerBox = new RichTextBox();
            answerBox.Width = 360;
            answerBox.Height = 280;
            answerBox.ReadOnly = true;
            answerBox.BorderStyle = BorderStyle.FixedSingle;
            answerBox.BackColor = Theme.Surface;
            answerBox.Font = Theme.Ui(10f, FontStyle.Regular);

            Label note = Ui.Muted("If the AI service is offline, the app shows Bali's standard sorting guidance instead of an error.");
            note.MaximumSize = new Size(340, 0);

            column.Controls.Add(heading);
            column.Controls.Add(itemBox);
            column.Controls.Add(askButton);
            column.Controls.Add(answerHeading);
            column.Controls.Add(answerBox);
            column.Controls.Add(note);

            Controls.Add(column);
            Controls.Add(header);

            itemBox.KeyDown += delegate(object sender, KeyEventArgs e)
            {
                if (e.KeyCode == Keys.Enter)
                {
                    e.SuppressKeyPress = true;
                    Ask_Click(sender, EventArgs.Empty);
                }
            };
        }

        public void OnPageShown()
        {
            subtitle.Text = "Sorting help for " + Session.Name;
        }

        private async void Ask_Click(object sender, EventArgs e)
        {
            string item = itemBox.Text.Trim();
            if (item.Length == 0)
            {
                answerBox.Text = "Type a waste item first, e.g. plastic straw.";
                itemBox.Focus();
                return;
            }

            askButton.Enabled = false;
            answerBox.Text = "Asking...";
            try
            {
                string raw = await Task.Run(delegate { return Api.AskAI(item); });
                ApiResult result = new ApiResult(raw);
                if (result.IsFallback)
                {
                    answerBox.Text = "AI offline - Bali guidance:\n\n" + result.Field(1);
                }
                else if (result.IsOk)
                {
                    answerBox.Text = result.Field(1);
                }
                else
                {
                    answerBox.Text = result.ErrorMessage;
                }
            }
            finally
            {
                askButton.Enabled = true;
            }
        }
    }
}
