// ==================== ReportSheet.cs ====================
// The "report this spot" sheet: photo first, then area + description.
// It uploads the picture to Java (/api/photo) and files the report with the
// returned file name and the chosen coordinate. Java decides everything else.
using System;
using System.Drawing;
using System.IO;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class ReportSheet : Form
    {
        private static readonly ApiClient Api = new ApiClient();

        private readonly GeoPoint location;
        private readonly TextBox areaBox;
        private readonly TextBox descBox;
        private readonly PictureBox photoBox;
        private readonly Label photoHint;
        private readonly Label errorLabel;
        private readonly Button submitButton;
        private string photoPath;

        public ReportSheet(GeoPoint location)
        {
            this.location = location;

            Text = "Report a dirty spot";
            FormBorderStyle = FormBorderStyle.FixedDialog;
            StartPosition = FormStartPosition.CenterParent;
            MaximizeBox = false;
            MinimizeBox = false;
            ClientSize = new Size(400, 610);
            BackColor = Theme.Paper;
            Padding = new Padding(18);

            Label title = Ui.Title("Dirty spot");
            title.Font = Theme.Display(20f, FontStyle.Bold);

            Label where = Ui.Muted(location.IsValid
                ? "Pin at " + location.ToString() + " - " + BaliAreas.NearestAreaName(location)
                : "No position picked - tap the map first.");
            where.MaximumSize = new Size(340, 0);

            photoBox = new PictureBox();
            photoBox.Width = 340;
            photoBox.Height = 190;
            photoBox.BackColor = Theme.Ink;
            photoBox.SizeMode = PictureBoxSizeMode.Zoom;
            photoBox.BorderStyle = BorderStyle.FixedSingle;

            photoHint = Ui.Muted("A photo helps the government team verify the cleanup.");
            photoHint.MaximumSize = new Size(340, 0);

            Button takePhoto = Ui.Quiet("Use camera");
            takePhoto.Click += delegate { TakePhoto(); };

            Label areaHeading = Ui.Heading("Area");
            areaBox = Ui.Input("e.g. Kuta Beach");
            areaBox.Text = BaliAreas.NearestAreaName(location);
            areaBox.MaxLength = 60;

            Label descHeading = Ui.Heading("What you saw");
            descBox = new TextBox();
            descBox.Multiline = true;
            descBox.Height = 70;
            descBox.Width = 340;
            descBox.Font = Theme.Ui(10f, FontStyle.Regular);
            descBox.PlaceholderText = "e.g. plastic bottles near the lifeguard post";
            descBox.BorderStyle = BorderStyle.FixedSingle;

            errorLabel = Ui.Body("");
            errorLabel.ForeColor = Theme.Rust;
            errorLabel.Visible = false;
            errorLabel.MaximumSize = new Size(340, 0);

            submitButton = Ui.Primary("Send report");
            submitButton.Click += Submit_Click;

            Button cancel = Ui.Quiet("Cancel");
            cancel.Click += delegate { DialogResult = DialogResult.Cancel; Close(); };

            FlowLayoutPanel column = Ui.Column();
            column.Padding = new Padding(0);
            column.Controls.Add(title);
            column.Controls.Add(where);
            column.Controls.Add(photoBox);
            column.Controls.Add(photoHint);
            column.Controls.Add(takePhoto);
            column.Controls.Add(areaHeading);
            column.Controls.Add(areaBox);
            column.Controls.Add(descHeading);
            column.Controls.Add(descBox);
            column.Controls.Add(errorLabel);
            column.Controls.Add(submitButton);
            column.Controls.Add(cancel);

            Controls.Add(column);
            Theme.Apply(this);
        }

        private void TakePhoto()
        {
            string path = CameraForm.CapturePhoto(this);
            if (path == null) { return; }

            photoPath = path;
            try
            {
                Image old = photoBox.Image;
                using (Image loaded = Image.FromFile(path))
                {
                    photoBox.Image = new Bitmap(loaded);
                }
                if (old != null) { old.Dispose(); }
                photoHint.Text = "Photo ready - it will be stored with the report.";
            }
            catch (Exception)
            {
                photoHint.Text = "Photo captured, but this preview could not load it.";
            }
        }

        private void Submit_Click(object sender, EventArgs e)
        {
            string area = areaBox.Text.Trim();
            string description = descBox.Text.Trim();
            if (area.Length == 0 || description.Length == 0)
            {
                ShowError("Area and description are both required.");
                return;
            }

            submitButton.Enabled = false;
            try
            {
                string photoName = "";
                if (!string.IsNullOrEmpty(photoPath))
                {
                    byte[] bytes;
                    try
                    {
                        bytes = File.ReadAllBytes(photoPath);
                    }
                    catch (Exception ex)
                    {
                        ShowError("Could not read the photo: " + ex.Message);
                        return;
                    }

                    ApiResult upload = new ApiResult(Api.UploadPhoto(Session.Token, bytes));
                    if (!upload.IsOk)
                    {
                        if (Session.NotifyIfSessionExpired(upload)) { return; }
                        ShowError(upload.ErrorMessage);
                        return;
                    }
                    photoName = upload.Field(1);

                    // Ask the vision model whether this picture really shows
                    // rubbish. Java stores the verdict and will refuse the
                    // report itself if it says clean, so this call is also the
                    // enforcement step. Offline -> FALLBACK -> report allowed.
                    if (!CheckPhoto(photoName)) { return; }
                }

                ApiResult result = new ApiResult(Api.ReportDirty(
                    Session.Token, area, description, photoName, location));
                if (!result.IsOk)
                {
                    if (Session.NotifyIfSessionExpired(result)) { return; }
                    ShowError(result.ErrorMessage);
                    return;
                }

                DialogResult = DialogResult.OK;
                Close();
            }
            finally
            {
                submitButton.Enabled = true;
                submitButton.Text = "Send report";
                Cursor = Cursors.Default;
            }
        }

        // Returns false when the report must not be sent (the AI saw no
        // rubbish). An unavailable AI never blocks a volunteer.
        private bool CheckPhoto(string photoName)
        {
            submitButton.Text = "Checking the photo…";
            submitButton.Refresh();
            Cursor = Cursors.WaitCursor;
            Application.DoEvents();

            ApiResult verdict = new ApiResult(Api.VerifyPhoto(Session.Token, photoName));
            Cursor = Cursors.Default;
            submitButton.Text = "Send report";

            if (verdict.IsFallback)
            {
                photoHint.Text = "AI check unavailable - the report will be sent anyway.";
                return true;
            }
            if (!verdict.IsOk || verdict.Fields.Length < 2)
            {
                if (Session.NotifyIfSessionExpired(verdict))
                {
                    return false;
                }
                photoHint.Text = "AI check skipped - the report will be sent anyway.";
                return true;
            }

            string kind = verdict.Field(1).Trim().ToLowerInvariant();
            string detail = verdict.Fields.Length > 2 ? verdict.Field(2).Trim() : "";
            if (kind == "clean")
            {
                ShowError("The AI looked at this photo and saw no rubbish"
                    + (detail.Length > 0 ? " (" + detail + ")" : "")
                    + ". Point the camera at the litter and take another photo.");
                return false;
            }
            if (kind == "rubbish")
            {
                photoHint.Text = detail.Length > 0
                    ? "AI confirms: " + detail
                    : "AI confirms rubbish in this photo.";
                return true;
            }
            photoHint.Text = "The AI could not tell - the report will be sent for a human check.";
            return true;
        }

        private void ShowError(string message)
        {
            errorLabel.Text = message;
            errorLabel.Visible = true;
        }
    }
}
