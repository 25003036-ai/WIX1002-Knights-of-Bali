// ==================== CameraForm.cs ====================
// In-app webcam preview with a Capture button (AForge DirectShow). When no
// camera exists or it is busy, the caller gets the normal Windows photo picker
// instead - a demo must never die because a laptop lid is shut.
using System;
using System.Drawing;
using System.Drawing.Imaging;
using System.Windows.Forms;
using AForge.Video;
using AForge.Video.DirectShow;

namespace KnightsOfBaliUI
{
    public class CameraForm : Form
    {
        public string CapturedPath { get; private set; }

        private readonly PictureBox preview;
        private readonly string moniker;
        private VideoCaptureDevice device;
        private bool closing;

        // Returns the path of a JPEG (or an existing picture), or null.
        // Named CapturePhoto (not Capture) so it does not hide Control.Capture.
        public static string CapturePhoto(IWin32Window owner)
        {
            try
            {
                FilterInfoCollection cameras =
                    new FilterInfoCollection(FilterCategory.VideoInputDevice);

                if (cameras.Count == 0)
                {
                    return PickFile(owner, "No camera found - choose a photo instead.");
                }

                using (CameraForm form = new CameraForm(cameras[0].MonikerString))
                {
                    return form.ShowDialog(owner) == DialogResult.OK ? form.CapturedPath : null;
                }
            }
            catch (Exception)
            {
                return PickFile(owner, "Camera unavailable - choose a photo instead.");
            }
        }

        private static string PickFile(IWin32Window owner, string title)
        {
            using (OpenFileDialog dialog = new OpenFileDialog())
            {
                dialog.Title = title;
                dialog.Filter = "Photos (*.jpg;*.jpeg;*.png)|*.jpg;*.jpeg;*.png";
                return dialog.ShowDialog(owner) == DialogResult.OK ? dialog.FileName : null;
            }
        }

        private CameraForm(string moniker)
        {
            this.moniker = moniker;

            Text = "Take a photo";
            FormBorderStyle = FormBorderStyle.FixedDialog;
            StartPosition = FormStartPosition.CenterParent;
            MaximizeBox = false;
            MinimizeBox = false;
            ClientSize = new Size(400, 400);
            BackColor = Theme.Paper;
            Padding = new Padding(16);

            preview = new PictureBox();
            preview.Dock = DockStyle.Fill;
            preview.BackColor = Theme.Ink;
            preview.SizeMode = PictureBoxSizeMode.Zoom;

            Button capture = Ui.Primary("Capture");
            capture.Dock = DockStyle.Bottom;
            capture.Click += Capture_Click;

            Button cancel = Ui.Quiet("Cancel");
            cancel.Dock = DockStyle.Bottom;
            cancel.Click += delegate { DialogResult = DialogResult.Cancel; Close(); };

            Label hint = Ui.Muted("Point the camera at the spot, then press Capture.");
            hint.Dock = DockStyle.Bottom;

            Controls.Add(preview);
            Controls.Add(cancel);
            Controls.Add(capture);
            Controls.Add(hint);

            Theme.Apply(this);
        }

        protected override void OnShown(EventArgs e)
        {
            base.OnShown(e);
            try
            {
                device = new VideoCaptureDevice(moniker);
                device.NewFrame += Device_NewFrame;
                device.Start();
            }
            catch (Exception)
            {
                MessageBox.Show("The camera could not start. Close other apps using it and try again.",
                    "Knights of Bali", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                DialogResult = DialogResult.Cancel;
                Close();
            }
        }

        private void Device_NewFrame(object sender, NewFrameEventArgs eventArgs)
        {
            if (closing || preview.IsDisposed) { return; }
            Bitmap copy;
            try
            {
                copy = (Bitmap)eventArgs.Frame.Clone();
            }
            catch (Exception)
            {
                return;
            }

            try
            {
                BeginInvoke((MethodInvoker)delegate
                {
                    if (closing) { copy.Dispose(); return; }
                    Image old = preview.Image;
                    preview.Image = copy;
                    if (old != null) { old.Dispose(); }
                });
            }
            catch (Exception)
            {
                copy.Dispose();
            }
        }

        private void Capture_Click(object sender, EventArgs e)
        {
            if (preview.Image == null)
            {
                MessageBox.Show("The camera is still warming up. Try again in a second.",
                    "Knights of Bali", MessageBoxButtons.OK, MessageBoxIcon.Information);
                return;
            }

            string path = PhotoNamer.TempFileFor("capture");
            try
            {
                using (Bitmap frame = new Bitmap(preview.Image))
                {
                    frame.Save(path, ImageFormat.Jpeg);
                }
            }
            catch (Exception ex)
            {
                MessageBox.Show("Could not save the photo: " + ex.Message,
                    "Knights of Bali", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                return;
            }

            CapturedPath = path;
            DialogResult = DialogResult.OK;
            Close();
        }

        protected override void OnFormClosing(FormClosingEventArgs e)
        {
            closing = true;
            StopCamera();
            base.OnFormClosing(e);
        }

        private void StopCamera()
        {
            if (device == null) { return; }
            try
            {
                if (device.IsRunning) { device.SignalToStop(); }
                device.NewFrame -= Device_NewFrame;
            }
            catch (Exception)
            {
            }
            device = null;
        }
    }
}
