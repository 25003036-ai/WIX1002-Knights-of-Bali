// ==================== MapHost.cs ====================
// Hosts the bundled Leaflet/OpenStreetMap page inside WebView2 and translates
// between C# and the page's small text protocol:
//   page -> C# : "ready", "offline", "tap|<lat>|<lng>", "pin|<spotId>"
//   C# -> page : kobUpdate(json), kobFocus(lat,lng), kobMe(lat,lng), kobPicked(lat,lng)
// If the WebView2 runtime is missing, a plain message is shown instead of a
// crash; reporting still works because the rest of the app never depends on it.
using System;
using System.Drawing;
using System.Globalization;
using System.Text.Json;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace KnightsOfBaliUI
{
    public class MapHost : UserControl
    {
        public event EventHandler<GeoPoint> MapClicked;
        public event EventHandler<string> PinClicked;
        public event EventHandler<string> StatusChanged;

        private readonly WebView2 web;
        private bool started;
        private bool ready;

        public bool IsReady { get { return ready; } }

        public MapHost()
        {
            Dock = DockStyle.Fill;
            BackColor = Color.FromArgb(219, 226, 222);

            web = new WebView2();
            web.Dock = DockStyle.Fill;
            Controls.Add(web);
        }

        public async System.Threading.Tasks.Task InitializeAsync(string webFolder)
        {
            if (started) { return; }
            started = true;
            try
            {
                await web.EnsureCoreWebView2Async(null);
                web.CoreWebView2.SetVirtualHostNameToFolderMapping(
                    "kob.local", webFolder, CoreWebView2HostResourceAccessKind.Allow);
                web.CoreWebView2.WebMessageReceived += Web_WebMessageReceived;
                web.CoreWebView2.Settings.AreDefaultContextMenusEnabled = false;
                web.CoreWebView2.Settings.IsStatusBarEnabled = false;
                web.Source = new Uri("https://kob.local/map.html");
            }
            catch (Exception e)
            {
                started = true;
                Controls.Clear();
                Label fallback = new Label();
                fallback.Dock = DockStyle.Fill;
                fallback.TextAlign = ContentAlignment.MiddleCenter;
                fallback.Font = Theme.Ui(10f, FontStyle.Regular);
                fallback.ForeColor = Theme.Muted;
                fallback.Text = "Map view needs the Microsoft Edge WebView2 runtime.\n"
                              + "Install it from Microsoft, then reopen the app.\n\n" + e.Message;
                Controls.Add(fallback);
                RaiseStatus("Map view unavailable - reporting still works.");
            }
        }

        private void Web_WebMessageReceived(object sender, CoreWebView2WebMessageReceivedEventArgs e)
        {
            string message;
            try
            {
                message = e.TryGetWebMessageAsString();
            }
            catch (Exception)
            {
                return;
            }
            if (string.IsNullOrEmpty(message)) { return; }

            if (message == "ready")
            {
                ready = true;
                RaiseStatus("Map ready.");
                return;
            }
            if (message == "offline")
            {
                RaiseStatus("Map tiles offline - pins are still active.");
                return;
            }

            string[] parts = message.Split('|');
            if (parts.Length == 3 && parts[0] == "tap")
            {
                double lat;
                double lng;
                if (double.TryParse(parts[1], NumberStyles.Float, CultureInfo.InvariantCulture, out lat)
                    && double.TryParse(parts[2], NumberStyles.Float, CultureInfo.InvariantCulture, out lng))
                {
                    if (MapClicked != null) { MapClicked(this, new GeoPoint(lat, lng)); }
                }
                return;
            }
            if (parts.Length == 2 && parts[0] == "pin")
            {
                if (PinClicked != null) { PinClicked(this, parts[1]); }
            }
        }

        public void Render(string json)
        {
            Run("kobUpdate(" + JsonSerializer.Serialize(json) + ");");
        }

        public void FocusOn(GeoPoint point)
        {
            if (!point.IsValid) { return; }
            Run("kobFocus(" + Num(point.Latitude) + "," + Num(point.Longitude) + ");");
        }

        public void ShowMe(GeoPoint point)
        {
            if (!point.IsValid) { return; }
            Run("kobMe(" + Num(point.Latitude) + "," + Num(point.Longitude) + ");");
        }

        public void ShowPicked(GeoPoint point)
        {
            if (!point.IsValid) { return; }
            Run("kobPicked(" + Num(point.Latitude) + "," + Num(point.Longitude) + ");");
        }

        private void Run(string script)
        {
            if (!ready) { return; }
            try
            {
                web.ExecuteScriptAsync(script);
            }
            catch (Exception)
            {
            }
        }

        private static string Num(double value)
        {
            return value.ToString("0.######", CultureInfo.InvariantCulture);
        }

        private void RaiseStatus(string text)
        {
            if (StatusChanged != null) { StatusChanged(this, text); }
        }
    }
}
