// ==================== BinSheet.cs ====================
// Government employees add an official recycling bin at a tapped map point.
// Permission is still checked in Java; this dialog only collects the words.
using System;
using System.Drawing;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class BinSheet : Form
    {
        private static readonly ApiClient Api = new ApiClient();

        private readonly GeoPoint location;
        private readonly TextBox areaBox;
        private readonly TextBox descBox;
        private readonly TextBox binsBox;
        private readonly Label errorLabel;
        private readonly Button submitButton;

        public BinSheet(GeoPoint location)
        {
            this.location = location;

            Text = "Add a recycling bin";
            FormBorderStyle = FormBorderStyle.FixedDialog;
            StartPosition = FormStartPosition.CenterParent;
            MaximizeBox = false;
            MinimizeBox = false;
            ClientSize = new Size(400, 470);
            BackColor = Theme.Paper;
            Padding = new Padding(18);

            Label title = Ui.Title("Official bin");
            title.Font = Theme.Display(20f, FontStyle.Bold);

            Label where = Ui.Muted("Pin at " + location.ToString()
                + "  -  " + BaliAreas.NearestAreaName(location));
            where.MaximumSize = new Size(340, 0);

            areaBox = Ui.Input("Area, e.g. Sanur Beach");
            areaBox.Text = BaliAreas.NearestAreaName(location);
            areaBox.MaxLength = 60;

            descBox = Ui.Input("Landmark, e.g. beside the lifeguard post");
            descBox.MaxLength = 80;

            binsBox = Ui.Input("Categories, e.g. Plastic,Organic,Paper");
            binsBox.Text = "Plastic,Organic,Paper";
            binsBox.MaxLength = 80;

            errorLabel = Ui.Body("");
            errorLabel.ForeColor = Theme.Rust;
            errorLabel.Visible = false;
            errorLabel.MaximumSize = new Size(340, 0);

            submitButton = Ui.Primary("Add bin here");
            submitButton.Click += Submit_Click;

            Button cancel = Ui.Quiet("Cancel");
            cancel.Click += delegate { DialogResult = DialogResult.Cancel; Close(); };

            FlowLayoutPanel column = Ui.Column();
            column.Padding = new Padding(0);
            column.Controls.Add(title);
            column.Controls.Add(where);
            column.Controls.Add(Ui.Heading("Area"));
            column.Controls.Add(areaBox);
            column.Controls.Add(Ui.Heading("Landmark"));
            column.Controls.Add(descBox);
            column.Controls.Add(Ui.Heading("Accepted waste"));
            column.Controls.Add(binsBox);
            column.Controls.Add(errorLabel);
            column.Controls.Add(submitButton);
            column.Controls.Add(cancel);

            Controls.Add(column);
            Theme.Apply(this);
        }

        private void Submit_Click(object sender, EventArgs e)
        {
            string area = areaBox.Text.Trim();
            string description = descBox.Text.Trim();
            if (area.Length == 0 || description.Length == 0)
            {
                errorLabel.Text = "Area and landmark are both required.";
                errorLabel.Visible = true;
                return;
            }

            submitButton.Enabled = false;
            try
            {
                ApiResult result = new ApiResult(Api.AddBin(Session.Token, area,
                    description, binsBox.Text.Trim(), location));
                if (!result.IsOk)
                {
                    if (Session.NotifyIfSessionExpired(result)) { return; }
                    errorLabel.Text = result.ErrorMessage;
                    errorLabel.Visible = true;
                    return;
                }
                DialogResult = DialogResult.OK;
                Close();
            }
            finally
            {
                submitButton.Enabled = true;
            }
        }
    }
}
