// ==================== MarkerPayload.cs ====================
// Turns parsed spots/events into the small JSON document the Leaflet page
// understands. Building JSON is allowed in C# (the no-JSON rule is Java-only);
// System.Text.Json is part of .NET, so no extra package is needed.
using System.Text.Json;

namespace KnightsOfBaliUI
{
    public class MapMarkerDto
    {
        public string Id { get; set; }
        public string Kind { get; set; }      // dirty | bin | event | me
        public double Lat { get; set; }
        public double Lng { get; set; }
        public string Title { get; set; }
        public string Note { get; set; }
        public string Photo { get; set; }
    }

    public static class MarkerPayload
    {
        private static readonly JsonSerializerOptions Options =
            new JsonSerializerOptions { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

        public static string Build(SpotMarker[] spots, EventModel[] events, GeoPoint me)
        {
            MapMarkerDto[] buffer = new MapMarkerDto[spots.Length + events.Length + 1];
            int count = 0;

            for (int i = 0; i < spots.Length; i++)
            {
                SpotMarker spot = spots[i];
                if (spot.IsCleaned) { continue; }        // cleaned spots leave the map
                if (!spot.IsPending && spot.Kind != "BIN") { continue; }

                buffer[count] = new MapMarkerDto();
                buffer[count].Id = spot.SpotId;
                buffer[count].Kind = spot.Kind == "BIN" ? "bin" : "dirty";
                buffer[count].Lat = spot.Location.Latitude;
                buffer[count].Lng = spot.Location.Longitude;
                buffer[count].Title = spot.Title;
                buffer[count].Note = spot.Description;
                buffer[count].Photo = spot.Photo;
                count++;
            }

            for (int i = 0; i < events.Length; i++)
            {
                EventModel item = events[i];
                if (!item.HasLocation) { continue; }
                buffer[count] = new MapMarkerDto();
                buffer[count].Id = item.EventId;
                buffer[count].Kind = "event";
                buffer[count].Lat = item.Location.Latitude;
                buffer[count].Lng = item.Location.Longitude;
                buffer[count].Title = item.Title;
                buffer[count].Note = item.Category + " - " + item.Date + " - " + item.SeatsText + " joined";
                buffer[count].Photo = "";
                count++;
            }

            if (me.IsValid)
            {
                buffer[count] = new MapMarkerDto();
                buffer[count].Id = "me";
                buffer[count].Kind = "me";
                buffer[count].Lat = me.Latitude;
                buffer[count].Lng = me.Longitude;
                buffer[count].Title = "You are here";
                buffer[count].Note = "";
                buffer[count].Photo = "";
                count++;
            }

            MapMarkerDto[] trimmed = new MapMarkerDto[count];
            for (int i = 0; i < count; i++) { trimmed[i] = buffer[i]; }
            return JsonSerializer.Serialize(trimmed, Options);
        }
    }
}
