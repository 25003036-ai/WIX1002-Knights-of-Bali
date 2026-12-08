// ==================== BaliAreas.cs ====================
// A table of well-known Bali places. It exists for two reasons:
//   1. Old spots have no coordinates, so their pin is placed by area name.
//   2. When GPS is unavailable the user types an area instead of a position.
// It is presentation data, not a business rule: Java still owns the spot.
using System;

namespace KnightsOfBaliUI
{
    public static class BaliAreas
    {
        // 24 places students and visitors actually use.
        private static readonly string[] Names =
        {
            "Kuta", "Legian", "Seminyak", "Canggu", "Petitenget", "Kerobokan",
            "Jimbaran", "Nusa Dua", "Benoa", "Sanur", "Denpasar", "Ubud",
            "Tegallalang", "Tampaksiring", "Kintamani", "Lovina", "Amed",
            "Candidasa", "Padang Bai", "Uluwatu", "Tanah Lot", "Tabanan",
            "Singaraja", "Gilimanuk"
        };

        private static readonly double[] Lats =
        {
            -8.7180, -8.7010, -8.6905, -8.6478, -8.6740, -8.6640,
            -8.7906, -8.7955, -8.7480, -8.6872, -8.6500, -8.5069,
            -8.4310, -8.4270, -8.2380, -8.1570, -8.3380,
            -8.5100, -8.5330, -8.8290, -8.6210, -8.5390,
            -8.1120, -8.1630
        };

        private static readonly double[] Lngs =
        {
            115.1686, 115.1650, 115.1574, 115.1387, 115.1540, 115.1460,
            115.1650, 115.2312, 115.2110, 115.2626, 115.2167, 115.2625,
            115.2790, 115.3010, 115.3450, 115.0980, 115.6560,
            115.5650, 115.5070, 115.0840, 115.0860, 115.1230,
            115.0900, 114.4360
        };

        // Exact (case-insensitive) name match; "near kuta" is not an area.
        public static bool TryLookup(string areaName, out GeoPoint point)
        {
            point = GeoPoint.Unknown;
            if (areaName == null) { return false; }
            string wanted = areaName.Trim();
            for (int i = 0; i < Names.Length; i++)
            {
                if (string.Equals(Names[i], wanted, StringComparison.OrdinalIgnoreCase))
                {
                    point = new GeoPoint(Lats[i], Lngs[i]);
                    return true;
                }
            }
            return false;
        }

        // The closest known area to a real position - used to pre-fill the
        // area box after a GPS fix or a tap on the map.
        public static string NearestAreaName(GeoPoint point)
        {
            if (!point.IsValid) { return ""; }
            string best = "";
            double bestKm = double.MaxValue;
            for (int i = 0; i < Names.Length; i++)
            {
                double km = point.DistanceKmTo(new GeoPoint(Lats[i], Lngs[i]));
                if (km < bestKm)
                {
                    bestKm = km;
                    best = Names[i];
                }
            }
            return best;
        }

        public static string[] AllNames()
        {
            string[] copy = new string[Names.Length];
            for (int i = 0; i < Names.Length; i++) { copy[i] = Names[i]; }
            return copy;
        }

        // A deterministic offset near the island centre for an unknown name,
        // so "near the temple" still gets a visible, honest "approximate" pin.
        public static GeoPoint ApproximatePointFor(string areaName)
        {
            GeoPoint known;
            if (TryLookup(areaName, out known)) { return known; }

            int hash = 0;
            string name = areaName == null ? "" : areaName.Trim().ToLowerInvariant();
            for (int i = 0; i < name.Length; i++) { hash = (hash * 31 + name[i]) & 0x7FFFFFFF; }
            double lat = -8.65 + ((hash % 200) - 100) / 1000.0;
            double lng = 115.20 + (((hash / 200) % 200) - 100) / 1000.0;
            return new GeoPoint(lat, lng);
        }
    }
}
