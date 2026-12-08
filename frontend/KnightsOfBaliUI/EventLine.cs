// ==================== EventLine.cs ====================
// Parses /api/events rows. Seats come from field 4 (max) and 5 (joined);
// the optional |lat|lng is appended at the end so it can never shift them.
using System;
using System.Globalization;

namespace KnightsOfBaliUI
{
    public class EventModel
    {
        public string EventId = "";
        public string Title = "";
        public string Category = "";
        public string Date = "";
        public int MaxCapacity;
        public int Joined;
        public string Participants = "";
        public GeoPoint Location = GeoPoint.Unknown;

        public bool HasLocation { get { return Location.IsValid; } }
        public bool IsFull { get { return MaxCapacity > 0 && Joined >= MaxCapacity; } }
        public string SeatsText { get { return Joined + " / " + MaxCapacity; } }
    }

    public static class EventLine
    {
        public static EventModel[] ParseAll(string raw)
        {
            string[] lines = ApiResult.SplitLines(raw);
            EventModel[] result = new EventModel[lines.Length];
            int count = 0;

            for (int i = 0; i < lines.Length; i++)
            {
                if (lines[i] == "EMPTY" || lines[i].StartsWith("ERROR|")) { continue; }
                string[] f = lines[i].Split('|');
                if (f.Length < 7) { continue; }

                EventModel item = new EventModel();
                item.EventId = f[0];
                item.Title = f[1];
                item.Category = f[2];
                item.Date = f[3];
                item.MaxCapacity = ToInt(f[4]);
                item.Joined = ToInt(f[5]);
                item.Participants = f[6];
                if (f.Length >= 9)
                {
                    item.Location = new GeoPoint(ToDouble(f[7]), ToDouble(f[8]));
                }
                result[count] = item;
                count++;
            }

            EventModel[] trimmed = new EventModel[count];
            for (int i = 0; i < count; i++) { trimmed[i] = result[i]; }
            return trimmed;
        }

        private static int ToInt(string text)
        {
            int value;
            int.TryParse(text, NumberStyles.Integer, CultureInfo.InvariantCulture, out value);
            return value;
        }

        private static double ToDouble(string text)
        {
            double value;
            double.TryParse(text, NumberStyles.Float, CultureInfo.InvariantCulture, out value);
            return value;
        }
    }
}
