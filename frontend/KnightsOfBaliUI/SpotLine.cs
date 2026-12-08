// ==================== SpotLine.cs ====================
// Parses /api/spots rows. Splitting only - no rules are applied here.
// Old rows (6 fields BIN / 7 fields DIRTY) and new rows with |lat|lng at
// the end are both accepted, so the client works before and after the
// backend's map upgrade.
using System;
using System.Globalization;

namespace KnightsOfBaliUI
{
    public class SpotMarker
    {
        public string SpotId = "";
        public string Kind = "";        // "BIN" or "DIRTY"
        public string Area = "";
        public string Description = "";
        public string Reporter = "";
        public string Status = "";      // "PENDING", "CLEANED", "NONE"
        public string Photo = "";       // stored file name in data/photos/
        public GeoPoint Location = GeoPoint.Unknown;
        public bool HasRealCoordinates;

        public bool IsPending { get { return Kind == "DIRTY" && Status == "PENDING"; } }
        public bool IsCleaned { get { return Kind == "DIRTY" && Status == "CLEANED"; } }

        public string Title
        {
            get
            {
                if (Kind == "BIN") { return "Recycling bin - " + Area; }
                if (IsCleaned) { return "Cleaned - " + Area; }
                return "Dirty spot - " + Area;
            }
        }
    }

    public static class SpotLine
    {
        public static SpotMarker[] ParseAll(string raw)
        {
            string[] lines = ApiResult.SplitLines(raw);
            SpotMarker[] result = new SpotMarker[lines.Length];
            int count = 0;

            for (int i = 0; i < lines.Length; i++)
            {
                if (lines[i] == "EMPTY" || lines[i].StartsWith("ERROR|")) { continue; }
                string[] f = lines[i].Split('|');
                SpotMarker marker = null;

                if (f.Length >= 6 && f[0] == "BIN")
                {
                    marker = new SpotMarker();
                    marker.Kind = "BIN";
                    marker.SpotId = f[1];
                    marker.Area = f[2];
                    marker.Description = f[3];
                    marker.Status = "NONE";
                    if (f.Length >= 8)
                    {
                        marker.Location = new GeoPoint(ToDouble(f[6]), ToDouble(f[7]));
                    }
                }
                else if (f.Length >= 7 && f[0] == "DIRTY")
                {
                    marker = new SpotMarker();
                    marker.Kind = "DIRTY";
                    marker.SpotId = f[1];
                    marker.Area = f[2];
                    marker.Description = f[3];
                    marker.Reporter = f[4];
                    marker.Status = f[5];
                    marker.Photo = f[6];
                    if (f.Length >= 9)
                    {
                        marker.Location = new GeoPoint(ToDouble(f[7]), ToDouble(f[8]));
                    }
                }

                if (marker != null)
                {
                    marker.HasRealCoordinates = marker.Location.IsValid;
                    result[count] = marker;
                    count++;
                }
            }

            SpotMarker[] trimmed = new SpotMarker[count];
            for (int i = 0; i < count; i++) { trimmed[i] = result[i]; }
            return trimmed;
        }

        private static double ToDouble(string text)
        {
            double value;
            if (double.TryParse(text, NumberStyles.Float, CultureInfo.InvariantCulture, out value))
            {
                return value;
            }
            return 0.0;
        }
    }
}
