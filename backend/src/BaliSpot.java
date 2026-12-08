// ==================== 6. BaliSpot.java ====================
// Written by Member 1 (Data Model Architect).
// BaliSpot is the ABSTRACT parent class for every location on the map.
// Its two concrete subclasses are BinSpot (a recycling bin) and
// DirtySpot (a place that was reported as dirty).
public abstract class BaliSpot {
    // Encapsulated fields shared by every spot.
    private String spotId;      // unique ID, e.g. "S001"
    private String areaName;    // e.g. "Kuta Beach"
    private String description; // free text about this place
    private double latitude;    // decimal degrees, 0.0 = unknown
    private double longitude;   // decimal degrees, 0.0 = unknown

    // Parameterised constructor with the "this" keyword (Ch.8).
    // An out-of-range coordinate pair is stored as (0,0) = "unknown
    // location" so it can never be mistaken for a real place on the map.
    public BaliSpot(String spotId, String areaName, String description,
                    double latitude, double longitude) {
        this.spotId = spotId;
        this.areaName = areaName;
        this.description = description;
        if (isValidCoordinate(latitude, longitude)) {
            this.latitude = latitude;
            this.longitude = longitude;
        } else {
            this.latitude = 0.0;
            this.longitude = 0.0;
        }
    }

    // ---- Getters for the private fields ----
    public String getSpotId() { return spotId; }
    public String getAreaName() { return areaName; }
    public String getDescription() { return description; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }

    // ---- Setters: only area name, description and location may change ----
    public void setAreaName(String areaName) { this.areaName = areaName; }
    public void setDescription(String description) { this.description = description; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }

    // True when this spot has a real map position (a (0,0) pair or an
    // out-of-range pair both count as "unknown" and must never be pinned).
    public boolean hasLocation() {
        return isValidCoordinate(latitude, longitude);
    }

    // A coordinate is valid when latitude is within -90..90, longitude
    // within -180..180, and the pair is not exactly (0,0) (which is the
    // reserved "unknown location" marker, not a real place).
    public static boolean isValidCoordinate(double lat, double lng) {
        if (lat < -90.0 || lat > 90.0) {
            return false;
        }
        if (lng < -180.0 || lng > 180.0) {
            return false;
        }
        if (lat == 0.0 && lng == 0.0) {
            return false;
        }
        return true;
    }

    // Abstract methods: every subclass must state what kind of spot
    // it is, how to summarise its status on screen, and how to save
    // itself into spots.txt.
    public abstract String getSpotType();
    public abstract String getStatusSummary();
    public abstract String toFileString();
}
