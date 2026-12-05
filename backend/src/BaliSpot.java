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

    // Parameterised constructor with the "this" keyword (Ch.8).
    public BaliSpot(String spotId, String areaName, String description) {
        this.spotId = spotId;
        this.areaName = areaName;
        this.description = description;
    }

    // ---- Getters for the private fields ----
    public String getSpotId() { return spotId; }
    public String getAreaName() { return areaName; }
    public String getDescription() { return description; }

    // ---- Setters: only area name and description may change ----
    public void setAreaName(String areaName) { this.areaName = areaName; }
    public void setDescription(String description) { this.description = description; }

    // Abstract methods: every subclass must state what kind of spot
    // it is, how to summarise its status on screen, and how to save
    // itself into spots.txt.
    public abstract String getSpotType();
    public abstract String getStatusSummary();
    public abstract String toFileString();
}
