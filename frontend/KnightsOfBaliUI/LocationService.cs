// ==================== LocationService.cs ====================
// Asks Windows for the current position. Every refusal (no sensor, location
// switched off, permission denied, timeout) becomes GeoPoint.Unknown, so the
// caller can fall back to "tap the map" without an error dialog.
using System;
using System.Threading.Tasks;
using Windows.Devices.Geolocation;

namespace KnightsOfBaliUI
{
    public static class LocationService
    {
        public static async Task<GeoPoint> TryGetAsync(TimeSpan timeout)
        {
            try
            {
                GeolocationAccessStatus access = await Geolocator.RequestAccessAsync();
                if (access != GeolocationAccessStatus.Allowed)
                {
                    return GeoPoint.Unknown;
                }

                Geolocator locator = new Geolocator();
                locator.DesiredAccuracyInMeters = 100;

                Geoposition position = await locator.GetGeopositionAsync(
                    TimeSpan.FromMinutes(1), timeout);

                if (position == null || position.Coordinate == null || position.Coordinate.Point == null)
                {
                    return GeoPoint.Unknown;
                }

                BasicGeoposition basic = position.Coordinate.Point.Position;
                GeoPoint point = new GeoPoint(basic.Latitude, basic.Longitude);
                return point.IsValid ? point : GeoPoint.Unknown;
            }
            catch (Exception)
            {
                return GeoPoint.Unknown;
            }
        }
    }
}
