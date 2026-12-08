// ==================== GeoPoint.cs ====================
// A latitude/longitude pair. Geometry only - no business rules.
// 0,0 means "unknown", matching the Java model, so an old data file or a
// denied GPS prompt never puts a pin in the Gulf of Guinea.
using System;

namespace KnightsOfBaliUI
{
    public readonly struct GeoPoint
    {
        public double Latitude { get; }
        public double Longitude { get; }

        public GeoPoint(double latitude, double longitude)
        {
            Latitude = latitude;
            Longitude = longitude;
        }

        public static GeoPoint Unknown
        {
            get { return new GeoPoint(0.0, 0.0); }
        }

        // Same rule as BaliSpot.isValidCoordinate on the Java side.
        public bool IsValid
        {
            get
            {
                if (double.IsNaN(Latitude) || double.IsNaN(Longitude)) { return false; }
                if (double.IsInfinity(Latitude) || double.IsInfinity(Longitude)) { return false; }
                if (Latitude < -90.0 || Latitude > 90.0) { return false; }
                if (Longitude < -180.0 || Longitude > 180.0) { return false; }
                return !(Latitude == 0.0 && Longitude == 0.0);
            }
        }

        // Great-circle distance in kilometres (haversine, R = 6371).
        public double DistanceKmTo(GeoPoint other)
        {
            double lat1 = Latitude * Math.PI / 180.0;
            double lat2 = other.Latitude * Math.PI / 180.0;
            double dLat = (other.Latitude - Latitude) * Math.PI / 180.0;
            double dLng = (other.Longitude - Longitude) * Math.PI / 180.0;
            double a = Math.Sin(dLat / 2.0) * Math.Sin(dLat / 2.0)
                     + Math.Cos(lat1) * Math.Cos(lat2)
                     * Math.Sin(dLng / 2.0) * Math.Sin(dLng / 2.0);
            return 6371.0 * 2.0 * Math.Atan2(Math.Sqrt(a), Math.Sqrt(1.0 - a));
        }

        public override string ToString()
        {
            return Latitude.ToString("0.######") + "," + Longitude.ToString("0.######");
        }
    }
}
