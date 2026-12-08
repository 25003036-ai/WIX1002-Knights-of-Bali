// ==================== MapPage.cs ====================
// The heart of the app: a Leaflet map with every user's pins, refreshed every
// 5 seconds from /api/spots. Pins come from Java; the camera reports a spot
// with its coordinate and photo; only a Government Employee can mark one
// cleaned, and it then leaves the map for "Recently cleaned".
using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.IO;
using System.Threading.Tasks;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class MapPage : UserControl, IAppPage
    {
        private static readonly ApiClient Api = new ApiClient();

        private readonly MapHost map;
        private readonly Timer timer;
        private readonly Label subtitle;
        private readonly Label statusLabel;
        private readonly Button cleanedToggle;
        private readonly Label cleanedHeading;
        private readonly Button eventsToggle;
        private readonly Button addBinButton;
        private readonly Panel cleanedPanel;
        private readonly FlowLayoutPanel cleanedList;
        private readonly Panel overlay;
        private readonly Label detailTitle;
        private readonly Label detailNote;
        private readonly PictureBox detailPhoto;
        private readonly Button cleanButton;

        private SpotMarker[] spots = new SpotMarker[0];
        private EventModel[] events = new EventModel[0];
        private SpotMarker selected;
        private GeoPoint chosen = GeoPoint.Unknown;
        private GeoPoint me = GeoPoint.Unknown;
        private bool showEvents = true;

        public MapPage()
        {
            Dock = DockStyle.Fill;
            BackColor = Theme.Paper;

            Panel header = Ui.PageHeader("Map", "Loading your island...", out subtitle);

            map = new MapHost();
            map.MapClicked += Map_MapClicked;
            map.PinClicked += Map_PinClicked;
            map.StatusChanged += delegate(object sender, string text) { statusLabel.Text = text; };

            // Recently cleaned strip (collapsed by default).
            cleanedPanel = new Panel();
            cleanedPanel.Dock = DockStyle.Bottom;
            cleanedPanel.Height = 0;
            cleanedPanel.BackColor = Theme.Surface;
            cleanedPanel.Padding = new Padding(12, 4, 12, 6);

            cleanedHeading = Ui.Muted("Recently cleaned");
            cleanedHeading.Dock = DockStyle.Top;
            cleanedHeading.Height = 18;

            cleanedList = new FlowLayoutPanel();
            cleanedList.Dock = DockStyle.Fill;
            cleanedList.FlowDirection = FlowDirection.TopDown;
            cleanedList.WrapContents = false;
            cleanedList.AutoScroll = true;
            cleanedPanel.Controls.Add(cleanedList);
            cleanedPanel.Controls.Add(cleanedHeading);

            // A thin strip of text actions. The camera is not here: it is the
            // one bold element, floating over the map as a round rust key.
            Panel bottomBar = new Panel();
            bottomBar.Dock = DockStyle.Bottom;
            bottomBar.Height = 64;
            bottomBar.BackColor = Theme.Surface;
            bottomBar.Paint += delegate(object sender, PaintEventArgs e)
            {
                using (Pen hairline = new Pen(Theme.Rule))
                {
                    e.Graphics.DrawLine(hairline, 0, 0, bottomBar.ClientSize.Width, 0);
                }
            };

            cleanedToggle = Ui.Quiet("Cleaned");
            cleanedToggle.Height = 28;
            cleanedToggle.Width = 114;
            cleanedToggle.Location = new Point(12, 12);
            cleanedToggle.Click += delegate { ToggleCleaned(); };

            Button locate = Ui.Quiet("Locate");
            locate.Height = 28;
            locate.Width = 84;
            locate.Location = new Point(134, 12);
            locate.Click += Locate_Click;

            eventsToggle = Ui.Quiet("Events");
            eventsToggle.Height = 28;
            eventsToggle.Width = 84;
            eventsToggle.Location = new Point(226, 12);
            eventsToggle.Click += delegate
            {
                showEvents = !showEvents;
                eventsToggle.ForeColor = showEvents ? Theme.Sea : Theme.Muted;
                ReloadAll();
            };

            addBinButton = Ui.Quiet("Add bin");
            addBinButton.Height = 28;
            addBinButton.Width = 84;
            addBinButton.Location = new Point(318, 12);
            addBinButton.Visible = false;
            addBinButton.Click += AddBin_Click;

            bottomBar.Controls.Add(cleanedToggle);
            bottomBar.Controls.Add(locate);
            bottomBar.Controls.Add(eventsToggle);
            bottomBar.Controls.Add(addBinButton);

            // Live status lives as a pill on the map, the way a phone map
            // shows traffic or a route, instead of eating a whole bar.
            // A small white pill that floats on the map, with a brass dot that
            // says "this is live" and a hairline edge so it separates from
            // tiles without a drop shadow.
            Panel statusPill = new Panel();
            statusPill.BackColor = Theme.Surface;
            statusPill.Height = 32;
            statusPill.Width = 300;
            statusPill.Location = new Point(12, 90);
            statusPill.Paint += delegate(object sender, PaintEventArgs e)
            {
                Panel self = (Panel)sender;
                e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
                using (SolidBrush dot = new SolidBrush(Theme.Brass))
                {
                    e.Graphics.FillEllipse(dot, 11, 13, 6, 6);
                }
                using (Pen edge = new Pen(Theme.Rule))
                {
                    e.Graphics.DrawRectangle(edge, 0, 0,
                        self.ClientSize.Width - 1, self.ClientSize.Height - 1);
                }
            };

            statusLabel = new Label();
            statusLabel.Text = "Tap the map to place a spot.";
            statusLabel.Dock = DockStyle.Fill;
            statusLabel.TextAlign = ContentAlignment.MiddleLeft;
            statusLabel.Padding = new Padding(26, 0, 10, 0);
            statusLabel.AutoEllipsis = true;
            statusLabel.BackColor = Theme.Surface;
            statusLabel.ForeColor = Theme.Ink;
            statusLabel.Font = Theme.Ui(9.5f, FontStyle.Regular);
            statusPill.Controls.Add(statusLabel);

            // The dot is a separate child so the label's fill cannot paint
            // over it; it sits above the text and marks the status as live.
            Panel liveDot = new Panel();
            liveDot.BackColor = Theme.Brass;
            liveDot.Size = new Size(6, 6);
            liveDot.Location = new Point(12, 13);
            liveDot.Paint += delegate(object sender, PaintEventArgs e)
            {
                e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
                e.Graphics.Clear(Theme.Surface);
                using (SolidBrush dot = new SolidBrush(Theme.Brass))
                {
                    e.Graphics.FillEllipse(dot, 0, 0, 5, 5);
                }
            };
            statusPill.Controls.Add(liveDot);
            liveDot.BringToFront();

            statusPill.Resize += delegate { Theme.Round(statusPill, 16); };
            Theme.Round(statusPill, 16);

            Ui.CameraFab camera = new Ui.CameraFab();
            camera.Click += Report_Click;

            // Detail sheet floats above the map when a pin is tapped.
            overlay = new Panel();
            overlay.BackColor = Theme.Surface;
            overlay.Visible = false;
            overlay.Padding = new Padding(12);
            overlay.Paint += delegate(object sender, PaintEventArgs e)
            {
                using (Pen edge = new Pen(Theme.Rule))
                {
                    e.Graphics.DrawRectangle(edge, 0, 0, overlay.ClientSize.Width - 1, overlay.ClientSize.Height - 1);
                }
            };

            detailTitle = new Label();
            detailTitle.Font = Theme.Display(14f, FontStyle.Bold);
            detailTitle.ForeColor = Theme.Sea;
            detailTitle.AutoSize = false;

            detailNote = new Label();
            detailNote.Font = Theme.Ui(9f, FontStyle.Regular);
            detailNote.ForeColor = Theme.Muted;
            detailNote.AutoSize = false;

            detailPhoto = new PictureBox();
            detailPhoto.SizeMode = PictureBoxSizeMode.Zoom;
            detailPhoto.BackColor = Theme.Paper;
            detailPhoto.BorderStyle = BorderStyle.FixedSingle;

            cleanButton = Ui.Primary("Upload proof & mark cleaned");
            cleanButton.Height = 32;
            cleanButton.Width = 210;
            cleanButton.Visible = false;
            cleanButton.Click += Clean_Click;

            Button closeDetail = Ui.Quiet("Close");
            closeDetail.Height = 32;
            closeDetail.Width = 80;
            closeDetail.Click += delegate { overlay.Visible = false; selected = null; };

            overlay.Controls.Add(detailTitle);
            overlay.Controls.Add(detailNote);
            overlay.Controls.Add(detailPhoto);
            overlay.Controls.Add(cleanButton);
            overlay.Controls.Add(closeDetail);
            overlay.Resize += delegate { LayoutOverlay(closeDetail); };

            Controls.Add(map);
            Controls.Add(header);
            Controls.Add(cleanedPanel);
            Controls.Add(bottomBar);
            Controls.Add(overlay);
            Controls.Add(statusPill);
            Controls.Add(camera);
            overlay.BringToFront();
            statusPill.BringToFront();
            camera.BringToFront();

            timer = new Timer();
            timer.Interval = 5000;
            timer.Tick += delegate { ReloadAll(); };
            timer.Start();

            Load += async delegate
            {
                await map.InitializeAsync(Path.Combine(AppContext.BaseDirectory, "web"));
                ReloadAll();
            };

            Resize += delegate
            {
                statusPill.Width = Math.Max(180, Math.Min(320, ClientSize.Width - 24));
                statusPill.Location = new Point(12, map.Top + 12);
                camera.Location = new Point(
                    ClientSize.Width - camera.Width - 16,
                    ClientSize.Height - bottomBar.Height - camera.Height - 16);
                PositionOverlay();
            };
        }

        // ---------------- data ----------------

        public void ReloadAll()
        {
            if (!Session.IsLoggedIn) { return; }

            string raw = Api.GetSpots();
            ApiResult probe = new ApiResult(raw);
            if (probe.IsError)
            {
                statusLabel.Text = probe.ErrorMessage;
                spots = new SpotMarker[0];
            }
            else
            {
                spots = SpotLine.ParseAll(raw);
            }

            events = showEvents ? EventLine.ParseAll(Api.GetEvents()) : new EventModel[0];
            map.Render(MarkerPayload.Build(spots, events, me));
            UpdateCleaned();

            if (Session.IsGov)
            {
                ApiResult pending = new ApiResult(Api.PendingCount());
                subtitle.Text = pending.IsOk
                    ? pending.Field(1) + " pending report(s) to verify"
                    : "Government view";
            }
            else
            {
                subtitle.Text = Session.Name + "  -  " + Session.Role;
            }
        }

        public void OnPageShown()
        {
            addBinButton.Visible = Session.IsGov;
            ReloadAll();
            if (me.IsValid) { map.ShowMe(me); }
        }

        public void FocusOn(GeoPoint point)
        {
            if (!point.IsValid) { return; }
            map.FocusOn(point);
            statusLabel.Text = "Event location - " + BaliAreas.NearestAreaName(point);
        }

        private void UpdateCleaned()
        {
            int cleaned = 0;
            for (int i = 0; i < spots.Length; i++)
            {
                if (spots[i].IsCleaned) { cleaned++; }
            }

            cleanedHeading.Text = "Recently cleaned (" + cleaned + ")";
            cleanedList.Controls.Clear();

            if (cleaned == 0)
            {
                Label empty = Ui.Muted("Nothing cleaned yet - verified cleanups appear here.");
                empty.Width = 340;
                cleanedList.Controls.Add(empty);
                return;
            }

            for (int i = 0; i < spots.Length; i++)
            {
                SpotMarker spot = spots[i];
                if (!spot.IsCleaned) { continue; }

                Label row = new Label();
                row.Text = spot.Area + "  -  " + spot.Description;
                row.Font = Theme.Ui(9f, FontStyle.Regular);
                row.ForeColor = Theme.Jade;
                row.AutoSize = false;
                row.Width = 330;
                row.Height = 30;
                row.TextAlign = ContentAlignment.MiddleLeft;
                cleanedList.Controls.Add(row);
            }
        }

        private void ToggleCleaned()
        {
            cleanedPanel.Height = cleanedPanel.Height == 0 ? 180 : 0;
        }

        // ---------------- map interaction ----------------

        private void Map_MapClicked(object sender, GeoPoint point)
        {
            chosen = point;
            string area = BaliAreas.NearestAreaName(point);
            statusLabel.Text = "Spot set near " + (area.Length == 0 ? "this point" : area)
                             + " - press the camera to report it.";
            map.ShowPicked(point);
        }

        private void Map_PinClicked(object sender, string spotId)
        {
            for (int i = 0; i < spots.Length; i++)
            {
                if (spots[i].SpotId == spotId)
                {
                    ShowDetail(spots[i]);
                    return;
                }
            }
        }

        private void ShowDetail(SpotMarker spot)
        {
            if (spot == null) { return; }
            selected = spot;
            detailTitle.Text = spot.Title;
            detailNote.Text = spot.Description
                + "\nReported by " + spot.Reporter
                + (spot.HasRealCoordinates ? "" : "\nPosition approximate (area name only).");

            cleanButton.Visible = Session.IsGov && spot.IsPending;
            LoadPhoto(spot.Photo);

            overlay.Visible = true;
            overlay.BringToFront();
            PositionOverlay();
        }

        private async void LoadPhoto(string fileName)
        {
            Image old = detailPhoto.Image;
            detailPhoto.Image = null;
            if (old != null) { old.Dispose(); }
            if (string.IsNullOrEmpty(fileName)) { return; }

            byte[] bytes = await Task.Run(delegate { return Api.DownloadPhoto(fileName); });
            if (bytes == null || bytes.Length == 0) { return; }
            try
            {
                using (MemoryStream stream = new MemoryStream(bytes))
                {
                    using (Image image = Image.FromStream(stream))
                    {
                        detailPhoto.Image = new Bitmap(image);
                    }
                }
            }
            catch (Exception)
            {
            }
        }

        private void PositionOverlay()
        {
            if (overlay == null) { return; }
            int width = Math.Max(240, ClientSize.Width - 24);
            int height = 190;
            int bottom = ClientSize.Height - 64;
            overlay.Bounds = new Rectangle(12, Math.Max(84, bottom - height), width, height);
        }

        private void LayoutOverlay(Button closeDetail)
        {
            int width = overlay.ClientSize.Width;
            detailTitle.Location = new Point(12, 10);
            detailTitle.Size = new Size(width - 116, 24);

            detailNote.Location = new Point(12, 36);
            detailNote.Size = new Size(width - 116, 74);

            detailPhoto.Location = new Point(width - 96, 10);
            detailPhoto.Size = new Size(84, 84);

            cleanButton.Location = new Point(12, overlay.ClientSize.Height - 44);
            closeDetail.Location = new Point(width - 92, overlay.ClientSize.Height - 44);
        }

        // ---------------- actions ----------------

        private async void Report_Click(object sender, EventArgs e)
        {
            GeoPoint start = chosen.IsValid ? chosen : me;
            if (!start.IsValid)
            {
                statusLabel.Text = "Finding your location...";
                start = await LocationService.TryGetAsync(TimeSpan.FromSeconds(4));
                if (start.IsValid) { me = start; map.ShowMe(me); }
            }

            if (!start.IsValid)
            {
                statusLabel.Text = "Tap the map where the rubbish is, then press the camera.";
                return;
            }

            using (ReportSheet sheet = new ReportSheet(start))
            {
                if (sheet.ShowDialog(this) == DialogResult.OK)
                {
                    chosen = GeoPoint.Unknown;
                    statusLabel.Text = "Report sent - other users see it within 5 seconds.";
                    ReloadAll();
                    Session.Refresh();
                }
            }
        }

        private void AddBin_Click(object sender, EventArgs e)
        {
            if (!chosen.IsValid)
            {
                statusLabel.Text = "Tap the map where the bin should go, then press Add bin.";
                return;
            }

            using (BinSheet sheet = new BinSheet(chosen))
            {
                if (sheet.ShowDialog(this) == DialogResult.OK)
                {
                    chosen = GeoPoint.Unknown;
                    statusLabel.Text = "Bin added - everyone sees it within 5 seconds.";
                    ReloadAll();
                }
            }
        }

        private async void Locate_Click(object sender, EventArgs e)
        {
            statusLabel.Text = "Finding your location...";
            GeoPoint point = await LocationService.TryGetAsync(TimeSpan.FromSeconds(4));
            if (!point.IsValid)
            {
                statusLabel.Text = "No location available - tap the map to place the pin.";
                return;
            }
            me = point;
            string area = BaliAreas.NearestAreaName(point);
            map.ShowMe(point);
            statusLabel.Text = "You are near " + (area.Length == 0 ? "Bali" : area) + ".";
            ReloadAll();
        }

        private void Clean_Click(object sender, EventArgs e)
        {
            if (selected == null) { return; }

            string path = CameraForm.CapturePhoto(this);
            if (path == null) { return; }

            byte[] bytes;
            try
            {
                bytes = File.ReadAllBytes(path);
            }
            catch (Exception ex)
            {
                MessageBox.Show("Could not read the photo: " + ex.Message, "Knights of Bali",
                    MessageBoxButtons.OK, MessageBoxIcon.Warning);
                return;
            }

            ApiResult upload = new ApiResult(Api.UploadPhoto(Session.Token, bytes));
            if (!upload.IsOk)
            {
                if (!Session.NotifyIfSessionExpired(upload))
                {
                    MessageBox.Show(upload.ErrorMessage, "Knights of Bali",
                        MessageBoxButtons.OK, MessageBoxIcon.Warning);
                }
                return;
            }

            ApiResult result = new ApiResult(Api.CleanSpot(Session.Token, selected.SpotId, upload.Field(1)));
            if (!result.IsOk)
            {
                if (!Session.NotifyIfSessionExpired(result))
                {
                    MessageBox.Show(result.ErrorMessage, "Knights of Bali",
                        MessageBoxButtons.OK, MessageBoxIcon.Warning);
                }
                return;
            }

            overlay.Visible = false;
            selected = null;
            statusLabel.Text = "Marked cleaned - the pin is off the map.";
            ReloadAll();
            Session.Refresh();
        }
    }
}
